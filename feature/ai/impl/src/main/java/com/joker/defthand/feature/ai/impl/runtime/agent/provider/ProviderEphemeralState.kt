package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message

/**
 * Provider 协议层的运行期状态字段。
 *
 * 部分协议要求把服务端返回的不透明块原样带回下一轮请求：Responses 需要完整的输出条目，
 * Anthropic 需要思考签名块，Gemini 需要原生步骤签名。这些数据只在本轮运行内有效，
 * 不属于稳定会话结构，因此统一以内部标记字段附加在助手消息上。
 *
 * 字段名统一使用下划线前缀，Chat Completions 请求投影会剔除全部此类字段，
 * 协议实现只读取自身声明的前缀，互不干扰。
 *
 * 另外定义一轮内有效的消息标记：观察截图消息与上下文压缩指令消息不推进当前轮起点，
 * 运行起始标记界定本轮原生步骤的起点。
 *
 * @author Joker.X
 */
internal object ProviderEphemeralState {

    /** 观察截图消息标记，只在一轮内有效。 */
    const val OBSERVATION = "_observation"

    /** 上下文压缩指令消息标记。 */
    const val COMPACTION_PROMPT = "_compaction_prompt"

    /** 本轮运行起始消息标记。 */
    const val RUN_START = "_run_start"

    /** Responses 输出条目的内部字段名。 */
    private const val RESPONSES_OUTPUT_ITEMS = "_responses_output_items"

    /** Anthropic 内容块的内部字段名。 */
    private const val ANTHROPIC_CONTENT_BLOCKS = "_anthropic_content_blocks"

    /** Gemini 原生步骤的内部字段名。 */
    private const val GEMINI_STEPS = "_gemini_steps"

    /** Gemini 待展示搜索建议的内部字段名。 */
    private const val GEMINI_PENDING_SUGGESTIONS = "_gemini_pending_suggestions"

    /** Gemini GenerateContent 与 Vertex AI 原生响应部件的内部字段名。 */
    private const val GEMINI_GENERATE_PARTS = "_gemini_generate_parts"

    /**
     * 读取 GenerateContent 原生响应部件。
     *
     * @param message 会话消息
     * @return 原生部件数组，未携带时为 null
     */
    fun geminiGenerateParts(message: JsonObject): JsonArray? = message.arrayValue(GEMINI_GENERATE_PARTS)

    /**
     * 附加 GenerateContent 原生响应部件。
     *
     * @param message 会话消息
     * @param parts 原生部件
     * @return 附加后的消息
     */
    fun attachGeminiGenerateParts(message: JsonObject, parts: JsonArray): JsonObject =
        message.with(GEMINI_GENERATE_PARTS, parts)

    /**
     * 读取 Responses 输出条目。
     *
     * @param message 会话消息
     * @return 输出条目数组，消息未携带时为 null
     * @author Joker.X
     */
    fun responsesOutputItems(message: JsonObject): JsonArray? =
        message.arrayValue(RESPONSES_OUTPUT_ITEMS)

    /**
     * 附加 Responses 输出条目。
     *
     * @param message 会话消息
     * @param items 输出条目数组
     * @return 附加后的消息
     * @author Joker.X
     */
    fun attachResponsesOutputItems(message: JsonObject, items: JsonArray): JsonObject =
        message.with(RESPONSES_OUTPUT_ITEMS, items)

    /**
     * 读取 Anthropic 内容块。
     *
     * @param message 会话消息
     * @return 内容块数组，消息未携带时为 null
     * @author Joker.X
     */
    fun anthropicContentBlocks(message: JsonObject): JsonArray? =
        message.arrayValue(ANTHROPIC_CONTENT_BLOCKS)

    /**
     * 附加 Anthropic 内容块。
     *
     * @param message 会话消息
     * @param blocks 内容块数组
     * @return 附加后的消息
     * @author Joker.X
     */
    fun attachAnthropicContentBlocks(message: JsonObject, blocks: JsonArray): JsonObject =
        message.with(ANTHROPIC_CONTENT_BLOCKS, blocks)

    /**
     * 读取 Gemini 原生步骤。
     *
     * @param message 会话消息
     * @return 原生步骤数组，消息未携带时为 null
     * @author Joker.X
     */
    fun geminiSteps(message: JsonObject): JsonArray? = message.arrayValue(GEMINI_STEPS)

    /**
     * 附加 Gemini 原生步骤。
     *
     * @param message 会话消息
     * @param steps 原生步骤数组
     * @return 附加后的消息
     * @author Joker.X
     */
    fun attachGeminiSteps(message: JsonObject, steps: JsonArray): JsonObject =
        message.with(GEMINI_STEPS, steps)

    /**
     * 读取 Gemini 待展示搜索建议。
     *
     * @param message 会话消息，可为 null
     * @return 搜索建议数组，无待展示建议时为空数组
     * @author Joker.X
     */
    fun geminiPendingSuggestions(message: JsonObject?): JsonArray =
        message?.arrayValue(GEMINI_PENDING_SUGGESTIONS) ?: JsonArray(emptyList())

    /**
     * 附加 Gemini 待展示搜索建议。
     *
     * @param message 会话消息
     * @param suggestions 搜索建议数组，空数组表示清除
     * @return 附加后的消息
     * @author Joker.X
     */
    fun attachGeminiPendingSuggestions(message: JsonObject, suggestions: JsonArray): JsonObject =
        if (suggestions.isEmpty()) {
            withoutGeminiPendingSuggestions(message)
        } else {
            message.with(GEMINI_PENDING_SUGGESTIONS, suggestions)
        }

    /**
     * 清除 Gemini 待展示搜索建议。
     *
     * @param message 会话消息
     * @return 清除后的消息
     * @author Joker.X
     */
    fun withoutGeminiPendingSuggestions(message: JsonObject): JsonObject =
        if (GEMINI_PENDING_SUGGESTIONS !in message) {
            message
        } else {
            JsonObject(message.filterKeys { it != GEMINI_PENDING_SUGGESTIONS })
        }

    /**
     * 判断消息是否为观察截图消息。
     *
     * @param message 会话消息
     * @return 观察截图消息时为 true
     * @author Joker.X
     */
    fun isObservation(message: JsonObject): Boolean = message.booleanValue(OBSERVATION) == true

    /**
     * 判断消息是否为上下文压缩指令消息。
     *
     * @param message 会话消息
     * @return 压缩指令消息时为 true
     * @author Joker.X
     */
    fun isCompactionPrompt(message: JsonObject): Boolean =
        message.booleanValue(COMPACTION_PROMPT) == true

    /**
     * 判断消息是否为本轮运行起始消息。
     *
     * @param message 会话消息
     * @return 运行起始消息时为 true
     * @author Joker.X
     */
    fun isRunStart(message: JsonObject): Boolean = message.booleanValue(RUN_START) == true

    /**
     * 以指定字段名附加内部状态。
     *
     * @param key 内部字段名
     * @param value 字段值
     * @return 附加后的消息
     * @author Joker.X
     */
    private fun JsonObject.with(key: String, value: JsonElement): JsonObject =
        JsonObject(this + (key to value))
}
