package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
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
 * Anthropic Messages 请求体构造。
 *
 * 与 OpenAI 协议的差异集中在消息结构：系统指令单独置于 system 字段，工具结果以 user 消息中的
 * tool_result 块表达，工具调用以 tool_use 块表达，工具声明使用 input_schema 而不是 parameters。
 *
 * 同一批工具结果、随后的观察图片与用户补充必须落在同一条 user 消息内且 tool_result 在前，
 * 官方接口会合并连续同角色消息，兼容端点不一定合并，因此由本构造器显式合并。
 *
 * 提示缓存只缓存显式标记的前缀：系统提示、工具声明与最后一条消息各设一个断点，
 * 工具循环的下一轮按最长匹配前缀命中。
 *
 * @author Joker.X
 */
internal object AnthropicMessagesRequest {

    /** 默认输出上限。 */
    private const val DEFAULT_MAX_TOKENS = 4_096

    /** 自适应思考模型的默认输出上限。 */
    private const val ADAPTIVE_MODEL_DEFAULT_MAX_TOKENS = 16_384

    /** 使用自适应思考输出上限的模型标识。 */
    private val ADAPTIVE_MAX_TOKENS_MODELS = setOf("claude-fable-5-1", "claude-opus-5-5")

    /** input_schema 顶层不接受的组合关键字。 */
    private val TOP_LEVEL_COMBINATORS = listOf("oneOf", "anyOf", "allOf")

    /** 上下文压缩请求不允许被自定义请求体覆盖的字段。 */
    private val COMPACTION_PROTECTED_FIELDS = setOf(
        "model", "stream", "messages", "input", "instructions", "system",
        "system_instruction", "tools", "tool_choice",
    )

    /** 只服务于断点选择的一次性块标记。 */
    private const val TRANSIENT_BLOCK = "_transient"

    /** 缓存断点有效期类型。 */
    private const val CACHE_TYPE_EPHEMERAL = "ephemeral"

    /**
     * 构造 Messages 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     * @author Joker.X
     */
    fun build(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject {
        val systemParts = mutableListOf<String>()
        val anthropicMessages = mutableListOf<JsonObject>()
        // 当前轮（最后一条真实用户消息之后）的助手消息原样带回签名块：工具循环中逐轮保持同一前缀，
        // 缓存才能在每一轮续用；压缩指令消息不推进当前轮起点。
        val currentTurnStart = (messages.size - 1 downTo 0).firstOrNull { index ->
            val message = messages[index] as? JsonObject
            message != null &&
                message.stringValue("role") == AgentMessageRoles.USER &&
                !ProviderEphemeralState.isObservation(message) &&
                !ProviderEphemeralState.isCompactionPrompt(message)
        } ?: -1
        messages.forEachIndexed { index, element ->
            val message = element as? JsonObject ?: return@forEachIndexed
            when (message.stringValue("role")) {
                AgentMessageRoles.SYSTEM -> providerMessageText(message["content"])
                    .takeIf { it.isNotBlank() }
                    ?.let(systemParts::add)
                AgentMessageRoles.USER ->
                    appendTurn(anthropicMessages, AgentMessageRoles.USER, convertUserContent(message))
                AgentMessageRoles.ASSISTANT -> appendTurn(
                    anthropicMessages,
                    AgentMessageRoles.ASSISTANT,
                    convertAssistantContent(message, index > currentTurnStart),
                )
                AgentMessageRoles.TOOL -> appendTurn(
                    anthropicMessages,
                    AgentMessageRoles.USER,
                    buildJsonArray { add(toolResultBlock(message)) },
                )
            }
        }

        // Anthropic 修改 tool_choice 会使整个消息缓存失效；压缩请求保持与对话一致的 tool_choice，
        // 依靠指令禁止调用工具并在流中拦截。
        val customBody = if (purpose == ProviderRequestPurpose.COMPACTION) {
            config.customBody.filterNot { it.key in COMPACTION_PROTECTED_FIELDS }
        } else {
            config.customBody
        }
        val request = linkedMapOf<String, JsonElement>()
        request.putValue("model", config.model)
        request.putValue("max_tokens", defaultMaxTokens(config.model))
        request.putValue("stream", true)
        val system = systemParts.joinToString("\n\n").trim()
        if (system.isNotBlank()) {
            request.putValue(
                "system",
                buildJsonArray {
                    add(
                        cacheBreakpoint(
                            buildJsonObject {
                                put("type", "text")
                                put("text", system)
                            },
                        ),
                    )
                },
            )
        }
        convertTools(tools)?.let { request.putValue("tools", it) }
        markConversationBreakpoint(anthropicMessages)
        request.putValue("messages", JsonArray(anthropicMessages))
        RequestBodyMerge.mergeCustomBody(request, customBody)
        // 显式声明的输出上限优先于思考强度带来的上限提升。
        val explicitMaxTokens = request["max_tokens"]
            ?.takeIf { customBody.any { body -> body.key == "max_tokens" } }
        ProviderReasoning.applyAnthropicRequest(request, config)
        explicitMaxTokens?.let { request["max_tokens"] = it }
        return JsonObject(request)
    }

    /**
     * 构造工具结果块。
     *
     * @param message 工具结果消息
     * @return tool_result 块
     * @author Joker.X
     */
    private fun toolResultBlock(message: JsonObject): JsonObject = buildJsonObject {
        put("type", "tool_result")
        put("tool_use_id", message.stringValue("tool_call_id").orEmpty())
        put("content", providerMessageText(message["content"]))
    }

    /**
     * 追加同角色消息。
     *
     * @param target 已投影的消息列表
     * @param role 消息角色
     * @param content 消息内容块
     * @author Joker.X
     */
    private fun appendTurn(
        target: MutableList<JsonObject>,
        role: String,
        content: JsonArray,
    ) {
        val previous = target.lastOrNull()
        if (previous == null || previous.stringValue("role") != role) {
            target += buildJsonObject {
                put("role", role)
                put("content", content)
            }
            return
        }
        val merged = JsonArray((previous.arrayValue("content") ?: JsonArray(emptyList())) + content)
        target[target.lastIndex] = JsonObject(previous + ("content" to merged))
    }

    /**
     * 解析默认输出上限。
     *
     * @param model 模型标识
     * @return 输出上限
     * @author Joker.X
     */
    private fun defaultMaxTokens(model: String): Int =
        if (model.trim().lowercase() in ADAPTIVE_MAX_TOKENS_MODELS) {
            ADAPTIVE_MODEL_DEFAULT_MAX_TOKENS
        } else {
            DEFAULT_MAX_TOKENS
        }

    /**
     * 投影用户消息内容块。
     *
     * 观察截图消息的内容块带一次性标记，断点选择时跳过它们，发送前清除标记。
     *
     * @param message 用户消息
     * @return 内容块数组
     * @author Joker.X
     */
    private fun convertUserContent(message: JsonObject): JsonArray {
        val raw = message["content"]
        val blocks = if (raw !is JsonArray) {
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", providerMessageText(raw))
                    },
                )
            }
        } else {
            buildJsonArray {
                var added = false
                raw.forEach { element ->
                    val item = element as? JsonObject ?: return@forEach
                    when (item.stringValue("type")) {
                        "text" -> item.stringValue("text").orEmpty()
                            .takeIf { it.isNotBlank() }
                            ?.let { text ->
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", text)
                                    },
                                )
                                added = true
                            }
                        "image_url" -> convertImageBlock(item)?.let {
                            add(it)
                            added = true
                        }
                    }
                }
                if (!added) {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", "")
                        },
                    )
                }
            }
        }
        if (!ProviderEphemeralState.isObservation(message)) return blocks
        return JsonArray(
            blocks.map { element ->
                val block = element as? JsonObject ?: return@map element
                JsonObject(block + (TRANSIENT_BLOCK to JsonPrimitive(true)))
            },
        )
    }

    /**
     * 投影助手消息内容块。
     *
     * @param message 助手消息
     * @param preserveOpaque 是否原样回放签名块
     * @return 内容块数组
     * @author Joker.X
     */
    private fun convertAssistantContent(message: JsonObject, preserveOpaque: Boolean): JsonArray {
        if (preserveOpaque) {
            ProviderEphemeralState.anthropicContentBlocks(message)?.let { return it }
        }
        return buildJsonArray {
            var added = false
            providerMessageText(message["content"])
                .takeIf { it.isNotBlank() }
                ?.let { text ->
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", text)
                        },
                    )
                    added = true
                }
            message.arrayValue("tool_calls")?.forEachIndexed { position, element ->
                val call = element as? JsonObject ?: return@forEachIndexed
                val function = call.objectValue("function") ?: return@forEachIndexed
                add(
                    buildJsonObject {
                        put("type", "tool_use")
                        put("id", call.stringValue("id").orEmpty().ifBlank { "tool_call_$position" })
                        put("name", function.stringValue("name").orEmpty())
                        put(
                            "input",
                            parseJsonObject(function.stringValue("arguments").orEmpty()),
                        )
                    },
                )
                added = true
            }
            if (!added) {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", "")
                    },
                )
            }
        }
    }

    /**
     * 投影工具声明。
     *
     * @param tools 已投影的工具声明
     * @return 工具声明数组，无有效工具时为 null
     * @author Joker.X
     */
    private fun convertTools(tools: JsonArray): JsonArray? {
        if (tools.isEmpty()) return null
        val converted = tools.mapNotNull { element ->
            val function = (element as? JsonObject)?.objectValue("function")
                ?: return@mapNotNull null
            val name = function.stringValue("name").orEmpty()
            if (name.isBlank()) return@mapNotNull null
            buildJsonObject {
                put("name", name)
                put("description", function.stringValue("description").orEmpty())
                put("input_schema", inputSchema(function.objectValue("parameters")))
            }
        }
        if (converted.isEmpty()) return null
        return JsonArray(
            converted.mapIndexed { index, tool ->
                if (index == converted.lastIndex) cacheBreakpoint(tool) else tool
            },
        )
    }

    /**
     * 收敛参数 Schema。
     *
     * input_schema 顶层不接受组合关键字，出现时整请求会被拒绝；只在发送副本上移除，
     * 原始工具契约保持不变。
     *
     * @param parameters 参数 Schema
     * @return 可发送的参数 Schema
     * @author Joker.X
     */
    private fun inputSchema(parameters: JsonObject?): JsonObject {
        parameters ?: return buildJsonObject { put("type", "object") }
        if (TOP_LEVEL_COMBINATORS.none { it in parameters }) return parameters
        return JsonObject(parameters.filterKeys { it !in TOP_LEVEL_COMBINATORS })
    }

    /**
     * 投影图片内容块。
     *
     * Anthropic 只接受 Base64 图片来源，远程地址不进入请求。
     *
     * @param item 图片部件
     * @return image 内容块，地址不可用时为 null
     * @author Joker.X
     */
    private fun convertImageBlock(item: JsonObject): JsonObject? {
        val url = item.objectValue("image_url")?.stringValue("url").orEmpty()
        if (!url.startsWith("data:", ignoreCase = true)) return null
        val comma = url.indexOf(',')
        if (comma <= 5) return null
        val mediaType = url.substring(5, comma).substringBefore(';').ifBlank { "image/png" }
        val data = url.substring(comma + 1)
        return buildJsonObject {
            put("type", "image")
            put(
                "source",
                buildJsonObject {
                    put("type", "base64")
                    put("media_type", mediaType)
                    put("data", data)
                },
            )
        }
    }

    /**
     * 为块添加缓存断点。
     *
     * @param block 内容块
     * @return 带缓存断点的块
     * @author Joker.X
     */
    private fun cacheBreakpoint(block: JsonObject): JsonObject =
        JsonObject(
            block + (
                "cache_control" to buildJsonObject { put("type", CACHE_TYPE_EPHEMERAL) }
                ),
        )

    /**
     * 在最后一条消息上标记缓存断点。
     *
     * 断点随轮次前移，下一轮按最长匹配前缀读取；一次性标记只服务于断点选择，发送前从所有消息清除。
     *
     * @param messages 已投影的消息列表
     * @author Joker.X
     */
    private fun markConversationBreakpoint(messages: MutableList<JsonObject>) {
        val lastIndex = messages.lastIndex
        val lastContent = messages.getOrNull(lastIndex)?.arrayValue("content")
        val targetPosition = lastContent?.indices?.lastOrNull { position ->
            (lastContent[position] as? JsonObject)?.let(::isBreakpointEligible) == true
        } ?: -1
        messages.forEachIndexed { messageIndex, message ->
            val content = message.arrayValue("content") ?: return@forEachIndexed
            val updated = content.mapIndexed { position, element ->
                val block = element as? JsonObject ?: return@mapIndexed element
                val marked = if (messageIndex == lastIndex && position == targetPosition) {
                    cacheBreakpoint(block)
                } else {
                    block
                }
                if (TRANSIENT_BLOCK !in marked) {
                    marked
                } else {
                    JsonObject(marked.filterKeys { it != TRANSIENT_BLOCK })
                }
            }
            messages[messageIndex] = JsonObject(message + ("content" to JsonArray(updated)))
        }
    }

    /**
     * 判断块是否可承载缓存断点。
     *
     * 思考块不可标记，空文本标记会被接口拒绝，一次性块只在本轮展示。
     *
     * @param block 内容块
     * @return 可作为断点时为 true
     * @author Joker.X
     */
    private fun isBreakpointEligible(block: JsonObject): Boolean {
        if (block.booleanValue(TRANSIENT_BLOCK) == true) return false
        return when (block.stringValue("type")) {
            "text" -> block.stringValue("text").orEmpty().isNotEmpty()
            "image", "tool_result", "tool_use", "document" -> true
            else -> false
        }
    }

    /**
     * 解析工具参数 JSON。
     *
     * @param raw 参数 JSON 文本
     * @return 参数对象，无法解析时为空对象
     * @author Joker.X
     */
    private fun parseJsonObject(raw: String): JsonObject =
        runCatching {
            Json.parseToJsonElement(raw.ifBlank { "{}" }).jsonObject
        }.getOrDefault(JsonObject(emptyMap()))
}
