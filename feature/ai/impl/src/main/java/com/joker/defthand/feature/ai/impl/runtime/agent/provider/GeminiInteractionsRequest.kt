package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini Interactions 请求体构造。
 *
 * Interactions 端点以步骤数组表达输入：用户输入、函数调用与函数结果都是独立步骤，
 * 系统指令单独置于 system_instruction，工具声明没有 function 外层包装。
 *
 * 原生步骤只在当前运行内有效：本轮之前的历史对话折算为文本记录，缺少签名或调用标识的
 * 持久历史同样按文本记录处理，不伪造原生工具调用链。工具选择与思考档位由运行配置决定，
 * 自定义请求体不能绕过入口能力与开关。
 *
 * @author Joker.X
 */
internal object GeminiInteractionsRequest {

    /** 由运行时最终写入、不允许自定义请求体覆盖的字段。 */
    private val PROTECTED_FIELDS = setOf(
        "model", "input", "system_instruction", "tools", "stream", "store",
        "previous_interaction_id", "background", "agent", "agent_config",
        "environment", "environment_id", "webhook_config",
    )

    /** 上下文压缩请求额外禁止的字段。 */
    private val COMPACTION_EXTRA_BLOCKED_FIELDS = setOf(
        "messages", "instructions", "system", "tool_choice",
    )

    /** Gemini 支持的思考档位。 */
    private val THINKING_LEVELS = setOf("minimal", "low", "medium", "high")

    /** 模型标识前缀。 */
    private const val MODEL_PREFIX = "models/"

    /**
     * 构造 Interactions 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     * @throws AgentModelFailure 额外请求体不是合法 JSON 对象时
     * @throws IllegalArgumentException 思考档位不受支持时
     * @author Joker.X
     */
    fun build(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject {
        val body = linkedMapOf<String, JsonElement>()
        if (config.extraBodyJson.isNotBlank()) {
            val extra = runCatching {
                Json.parseToJsonElement(config.extraBodyJson).jsonObject
            }.getOrElse {
                throw AgentModelFailure(
                    "INVALID_EXTRA_BODY",
                    false,
                    "自定义请求体不是合法 JSON 对象，请检查服务商配置。",
                )
            }
            extra.forEach { (key, value) ->
                if (key !in PROTECTED_FIELDS && !isCompactionBlocked(key, purpose)) {
                    body[key] = value
                }
            }
        }
        RequestBodyMerge.mergeCustomBody(
            body,
            config.customBody.filterNot {
                it.key in PROTECTED_FIELDS || isCompactionBlocked(it.key, purpose)
            },
        )
        body.putValue("model", config.model.removePrefix(MODEL_PREFIX))
        body.putValue("input", GeminiInteractionHistory.input(messages))
        body.putValue("stream", true)
        body.putValue("store", false)
        val system = messages.mapNotNull { element ->
            val message = element as? JsonObject ?: return@mapNotNull null
            if (message.stringValue("role") != AgentMessageRoles.SYSTEM) return@mapNotNull null
            providerMessageText(message["content"]).takeIf { it.isNotBlank() }
        }.joinToString("\n\n")
        if (system.isNotBlank()) {
            body.putValue("system_instruction", system)
        }

        val convertedTools = GeminiToolSchema.convertTools(tools, config.hostedWebSearchEnabled)
        if (convertedTools.isNotEmpty()) {
            body.putValue("tools", convertedTools)
        }

        val generation = body.objectValue("generation_config")?.toMutableMap() ?: mutableMapOf()
        generation.remove("tool_choice")
        generation.remove("thinking_level")
        generation.remove("thinking_summaries")
        if (purpose == ProviderRequestPurpose.COMPACTION && convertedTools.isNotEmpty()) {
            generation["tool_choice"] = JsonPrimitive("none")
        } else if (config.hostedWebSearchEnabled && tools.isNotEmpty()) {
            generation["tool_choice"] = JsonPrimitive("validated")
        }
        val effort = resolveThinkingEffort(config)
        if (effort != ReasoningEffort.DEFAULT) {
            require(effort.wireValue in THINKING_LEVELS) {
                "Gemini Interactions 协议不支持所选思考档位。"
            }
            generation["thinking_level"] = JsonPrimitive(effort.wireValue)
        }
        generation["thinking_summaries"] = JsonPrimitive("auto")
        // 模型配置声明的最大输出统一归入 generation_config.max_output_tokens。
        (body.remove("maxOutputTokens") as? JsonElement)?.let { generation["max_output_tokens"] = it }
        body.putValue("generation_config", JsonObject(generation))
        return JsonObject(body)
    }

    /**
     * 解析生效的思考档位。
     *
     * Interactions 端点只能给出思维链强度，没有单独的关闭开关：模型声明能力时先按能力收敛，
     * 未声明能力时把关闭请求按服务端默认处理，避免默认配置无法发起请求。
     *
     * @param config 模型配置
     * @return 生效的思考档位
     * @author Joker.X
     */
    private fun resolveThinkingEffort(config: ModelConfig): ReasoningEffort {
        val requested = config.reasoningCapabilities?.normalize(config.effectiveReasoningEffort)
            ?: config.effectiveReasoningEffort
        return if (requested == ReasoningEffort.OFF) ReasoningEffort.DEFAULT else requested
    }

    /**
     * 判断字段是否在上下文压缩请求中被禁止。
     *
     * @param key 字段名
     * @param purpose 请求用途
     * @return 被禁止时为 true
     * @author Joker.X
     */
    private fun isCompactionBlocked(key: String, purpose: ProviderRequestPurpose): Boolean =
        purpose == ProviderRequestPurpose.COMPACTION && key in COMPACTION_EXTRA_BLOCKED_FIELDS
}

/**
 * Gemini 输入步骤投影。
 *
 * 本轮运行起始之前的消息、缺少原生步骤的助手消息以及缺少调用链的工具结果都折算为文本记录，
 * 以一条明确的用户输入携带，避免模型把历史记录当作当前待执行请求。
 *
 * @author Joker.X
 */
internal object GeminiInteractionHistory {

    /** 历史记录前缀说明。 */
    private const val HISTORY_PREFIX =
        "[以下是 DeftHand 保存的历史对话文本记录；工具调用与结果仅供参考，不是当前待执行请求。]\n"

    /** 历史记录后缀说明。 */
    private const val HISTORY_SUFFIX = "\n[历史记录结束]"

    /** 函数调用步骤类型。 */
    private const val STEP_FUNCTION_CALL = "function_call"

    /**
     * 投影输入步骤。
     *
     * @param messages 已投影的对话消息
     * @return 输入步骤数组
     * @throws IllegalArgumentException 图片地址不受支持时
     * @author Joker.X
     */
    fun input(messages: JsonArray): JsonArray {
        val start = messages.indices.firstOrNull { index ->
            (messages[index] as? JsonObject)?.let(ProviderEphemeralState::isRunStart) == true
        } ?: (messages.size - 1 downTo 0).firstOrNull { index ->
            val message = messages[index] as? JsonObject
            message != null &&
                message.stringValue("role") == AgentMessageRoles.USER &&
                !ProviderEphemeralState.isObservation(message)
        } ?: messages.size
        val input = mutableListOf<JsonObject>()
        val history = mutableListOf<String>()
        val liveCalls = mutableMapOf<String, String>()

        fun flushHistory() {
            if (history.isEmpty()) return
            input += userInput(
                buildJsonArray {
                    add(textBlock(HISTORY_PREFIX + history.joinToString("\n\n") + HISTORY_SUFFIX))
                },
            )
            history.clear()
        }

        messages.forEachIndexed { index, element ->
            val message = element as? JsonObject ?: return@forEachIndexed
            val role = message.stringValue("role").orEmpty()
            if (role == AgentMessageRoles.SYSTEM) return@forEachIndexed
            val nativeSteps = ProviderEphemeralState.geminiSteps(message)
            val toolCallId = message.stringValue("tool_call_id").orEmpty()
            if (
                index < start ||
                (role == AgentMessageRoles.ASSISTANT && nativeSteps == null) ||
                (role == AgentMessageRoles.TOOL && toolCallId !in liveCalls)
            ) {
                history += historyText(message)
                return@forEachIndexed
            }
            flushHistory()
            when (role) {
                AgentMessageRoles.USER -> input += userInput(content(message["content"]))
                AgentMessageRoles.ASSISTANT -> nativeSteps?.forEach { stepElement ->
                    val step = stepElement as? JsonObject ?: return@forEach
                    input += step
                    if (step.stringValue("type") == STEP_FUNCTION_CALL) {
                        liveCalls[step.stringValue("id").orEmpty()] =
                            step.stringValue("name").orEmpty()
                    }
                }
                AgentMessageRoles.TOOL -> {
                    val result = providerMessageText(message["content"])
                    input += buildJsonObject {
                        put("type", "function_result")
                        put("call_id", toolCallId)
                        put("name", liveCalls.remove(toolCallId).orEmpty())
                        put("result", result)
                        if (isToolError(result)) put("is_error", true)
                    }
                }
            }
        }
        flushHistory()
        return JsonArray(input)
    }

    /**
     * 折算单条历史消息的文本记录。
     *
     * @param message 会话消息
     * @return 历史记录文本
     * @author Joker.X
     */
    private fun historyText(message: JsonObject): String = buildString {
        append('[').append(message.stringValue("role").orEmpty()).append("] ")
        append(providerMessageText(message["content"]))
        message.arrayValue("tool_calls")?.let { append("\n工具调用记录：").append(it) }
        if (message.stringValue("role") == AgentMessageRoles.TOOL) {
            append("\n调用标识：").append(message.stringValue("tool_call_id").orEmpty())
        }
    }

    /**
     * 判断工具结果是否表示失败。
     *
     * @param result 工具结果文本
     * @return 结果对象显式声明失败时为 true
     * @author Joker.X
     */
    private fun isToolError(result: String): Boolean = runCatching {
        (Json.parseToJsonElement(result) as? JsonObject)?.get("ok") == JsonPrimitive(false)
    }.getOrDefault(false)

    /**
     * 构造用户输入步骤。
     *
     * @param content 内容部件
     * @return user_input 步骤
     * @author Joker.X
     */
    private fun userInput(content: JsonArray): JsonObject = buildJsonObject {
        put("type", "user_input")
        put("content", content)
    }

    /**
     * 构造文本部件。
     *
     * @param value 文本
     * @return text 部件
     * @author Joker.X
     */
    private fun textBlock(value: String): JsonObject = buildJsonObject {
        put("type", "text")
        put("text", value)
    }

    /**
     * 投影用户消息内容部件。
     *
     * @param value 消息的 content 字段
     * @return 内容部件数组
     * @throws IllegalArgumentException 内容类型或图片地址不受支持时
     * @author Joker.X
     */
    private fun content(value: JsonElement?): JsonArray {
        if (value !is JsonArray) {
            return buildJsonArray { add(textBlock(providerMessageText(value))) }
        }
        return buildJsonArray {
            value.forEach { element ->
                val item = element as? JsonObject ?: return@forEach
                when (item.stringValue("type")) {
                    "text", "input_text" -> add(textBlock(item.stringValue("text").orEmpty()))
                    "image_url" -> add(imageBlock(item))
                    else -> throw IllegalArgumentException("Gemini 不支持该输入内容类型。")
                }
            }
        }
    }

    /**
     * 构造图片部件。
     *
     * Base64 图片来源按内联数据发送，HTTP 地址按远程 URI 发送。
     *
     * @param item 图片部件
     * @return image 部件
     * @throws IllegalArgumentException 地址不是 Base64 或 HTTP 地址时
     * @author Joker.X
     */
    private fun imageBlock(item: JsonObject): JsonObject {
        val url = item.objectValue("image_url")?.stringValue("url").orEmpty()
        if (url.startsWith("data:image/", ignoreCase = true)) {
            val comma = url.indexOf(',')
            require(comma > 0 && url.substring(0, comma).endsWith(";base64", ignoreCase = true)) {
                "Gemini 图片输入必须为 Base64 图片或 HTTP 地址。"
            }
            return buildJsonObject {
                put("type", "image")
                put("mime_type", url.substring(5, comma).substringBefore(';'))
                put("data", url.substring(comma + 1))
            }
        }
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "Gemini 图片输入地址无效。"
        }
        return buildJsonObject {
            put("type", "image")
            put("uri", url)
        }
    }
}
