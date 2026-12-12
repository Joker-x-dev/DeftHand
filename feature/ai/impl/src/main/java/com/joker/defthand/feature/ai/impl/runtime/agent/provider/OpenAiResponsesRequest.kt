package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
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
 * OpenAI Responses 请求体构造。
 *
 * Responses 端点与 Chat Completions 的差异集中在消息投影：系统指令收敛为顶层 instructions，
 * 消息以无外层包装的条目数组表达，工具结果表达为 function_call_output 条目，
 * 工具调用表达为 function_call 条目。工具声明也不再包裹 function 字段。
 *
 * 请求体允许用户声明的额外字段覆盖协议字段；本轮运行所需的模型、指令、输入、
 * 流式开关与工具选择始终由运行时最终写入。
 *
 * @author Joker.X
 */
internal object OpenAiResponsesRequest {

    /** 上下文压缩请求必须剔除的会话字段。 */
    private val COMPACTION_FORBIDDEN_FIELDS = setOf("messages", "system", "system_instruction")

    /** 托管联网开启时需要从工具声明中移除的自建搜索工具名。 */
    private const val HOSTED_WEB_SEARCH_TOOL_NAME = "web_search"

    /** 托管联网工具声明类型。 */
    private const val HOSTED_WEB_SEARCH_TOOL_TYPE = "web_search"

    /**
     * 构造 Responses 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     * @throws AgentModelFailure 额外请求体不是合法 JSON 对象时
     * @author Joker.X
     */
    fun build(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject {
        val request = linkedMapOf<String, JsonElement>()
        mergeExtraBody(request, config.extraBodyJson)
        RequestBodyMerge.mergeCustomBody(request, config.customBody)
        if (purpose == ProviderRequestPurpose.COMPACTION) {
            COMPACTION_FORBIDDEN_FIELDS.forEach(request::remove)
        }
        request.putValue("model", config.model)
        request.putValue(
            "instructions",
            OpenAiRequestMessages.responsesInstructions(messages).ifBlank { config.systemPrompt },
        )
        request.putValue("input", buildInput(messages))
        request.putValue("stream", true)
        request.putValue("store", false)
        val responseTools = buildTools(tools, config.hostedWebSearchEnabled)
        if (responseTools.isNotEmpty()) {
            request.putValue("tools", responseTools)
            request.putValue(
                "tool_choice",
                if (purpose == ProviderRequestPurpose.COMPACTION) "none" else "auto",
            )
        } else {
            request.remove("tools")
            request.remove("tool_choice")
        }
        request.remove("previous_response_id")
        request.remove("reasoning")
        ProviderReasoning.applyResponsesRequest(request, config)
        return JsonObject(request)
    }

    /**
     * 投影请求输入条目。
     *
     * 携带原生输出条目的助手消息整体回放，保证工具调用链与前一轮上下文一致；
     * 其余消息按角色展开为消息条目、工具结果条目或工具调用条目。
     *
     * @param messages 已投影的对话消息
     * @return 输入条目数组
     * @author Joker.X
     */
    private fun buildInput(messages: JsonArray): JsonArray = buildJsonArray {
        messages.forEach { element ->
            val message = element as? JsonObject ?: return@forEach
            val outputItems = ProviderEphemeralState.responsesOutputItems(message)
            if (outputItems != null) {
                addAll(outputItems)
                return@forEach
            }
            when (message.stringValue("role")) {
                AgentMessageRoles.TOOL -> add(toolOutputInput(message))
                AgentMessageRoles.ASSISTANT -> appendAssistantInput(this, message)
                AgentMessageRoles.SYSTEM, DEVELOPER_ROLE -> Unit
                else -> add(userInput(message))
            }
        }
    }

    /**
     * 构造工具结果条目。
     *
     * @param message 工具结果消息
     * @return function_call_output 条目
     * @author Joker.X
     */
    private fun toolOutputInput(message: JsonObject): JsonObject = buildJsonObject {
        put("type", "function_call_output")
        put("call_id", message.stringValue("tool_call_id").orEmpty())
        put("output", providerMessageText(message["content"]))
    }

    /**
     * 构造用户消息条目。
     *
     * @param message 用户消息
     * @return message 条目
     * @author Joker.X
     */
    private fun userInput(message: JsonObject): JsonObject = buildJsonObject {
        put("type", "message")
        put("role", AgentMessageRoles.USER)
        put("content", convertUserContent(message["content"]))
    }

    /**
     * 追加助手消息条目。
     *
     * 正文档位为一条助手消息，其后的每个工具调用各占一个 function_call 条目，
     * 与 Responses 的输出结构一一对应。
     *
     * @param input 输入条目构建器
     * @param message 助手消息
     * @author Joker.X
     */
    private fun appendAssistantInput(input: JsonArrayBuilder, message: JsonObject) {
        val content = providerMessageText(message["content"])
        if (content.isNotBlank()) {
            input.add(
                buildJsonObject {
                    put("type", "message")
                    put("role", AgentMessageRoles.ASSISTANT)
                    put("content", content)
                },
            )
        }
        val calls = message.arrayValue("tool_calls") ?: return
        calls.forEachIndexed { position, element ->
            val call = element as? JsonObject ?: return@forEachIndexed
            val function = call.objectValue("function") ?: return@forEachIndexed
            input.add(
                buildJsonObject {
                    put("type", "function_call")
                    put(
                        "call_id",
                        call.stringValue("id").orEmpty().ifBlank { "tool_call_$position" },
                    )
                    put("name", function.stringValue("name").orEmpty())
                    put(
                        "arguments",
                        function.stringValue("arguments").orEmpty().ifBlank { "{}" },
                    )
                },
            )
        }
    }

    /**
     * 投影用户消息正文。
     *
     * 纯文本正文保持字符串形态；多模态正文折算为 input_text 与 input_image 部件，
     * 其余部件类型不进入请求。
     *
     * @param content 消息的 content 字段
     * @return 字符串或部件数组
     * @author Joker.X
     */
    private fun convertUserContent(content: JsonElement?): JsonElement {
        if (content !is JsonArray) return JsonPrimitive(providerMessageText(content))
        return buildJsonArray {
            content.forEach { element ->
                val part = element as? JsonObject ?: return@forEach
                when (part.stringValue("type")) {
                    "text", "input_text" -> add(
                        buildJsonObject {
                            put("type", "input_text")
                            put("text", part.stringValue("text").orEmpty())
                        },
                    )
                    "image_url", "input_image" -> {
                        val url = part.objectValue("image_url")?.stringValue("url")
                            ?: part.stringValue("image_url")
                        if (!url.isNullOrBlank()) {
                            add(
                                buildJsonObject {
                                    put("type", "input_image")
                                    put("image_url", url)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * 投影工具声明。
     *
     * Responses 的工具声明不带 function 外层包装；启用托管联网时移除自建搜索工具并追加
     * 服务端托管搜索工具，避免同名工具冲突。
     *
     * @param tools 已投影的工具声明
     * @param hostedWebSearchEnabled 是否启用托管联网
     * @return 工具声明数组
     * @author Joker.X
     */
    private fun buildTools(tools: JsonArray, hostedWebSearchEnabled: Boolean): JsonArray =
        buildJsonArray {
            tools.forEach { element ->
                val function = (element as? JsonObject)?.objectValue("function") ?: return@forEach
                val name = function.stringValue("name").orEmpty()
                if (hostedWebSearchEnabled && name == HOSTED_WEB_SEARCH_TOOL_NAME) return@forEach
                add(
                    buildJsonObject {
                        put("type", "function")
                        put("name", name)
                        put("description", function.stringValue("description").orEmpty())
                        put(
                            "parameters",
                            function["parameters"] as? JsonObject ?: JsonObject(emptyMap()),
                        )
                        put("strict", false)
                    },
                )
            }
            if (hostedWebSearchEnabled) {
                add(buildJsonObject { put("type", HOSTED_WEB_SEARCH_TOOL_TYPE) })
            }
        }

    /**
     * 合并服务商额外请求体。
     *
     * @param request 请求构建器
     * @param extraBodyJson 额外请求体 JSON 文本
     * @throws AgentModelFailure 文本不是合法 JSON 对象时
     * @author Joker.X
     */
    private fun mergeExtraBody(request: MutableMap<String, JsonElement>, extraBodyJson: String) {
        if (extraBodyJson.isBlank()) return
        val extraBody = runCatching {
            Json.parseToJsonElement(extraBodyJson).jsonObject
        }.getOrElse {
            throw AgentModelFailure(
                "INVALID_EXTRA_BODY",
                false,
                "自定义请求体不是合法 JSON 对象，请检查服务商配置。",
            )
        }
        extraBody.forEach { (key, value) -> request[key] = value }
    }

    /** 开发者角色，与系统指令一同收敛到 instructions。 */
    private const val DEVELOPER_ROLE = "developer"
}
