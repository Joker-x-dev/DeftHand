package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_FUNCTION_CALL
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_MODEL_OUTPUT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_SEARCH_CALL
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_SEARCH_RESULT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_THOUGHT
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini Interactions 的步骤状态。
 *
 * 一个步骤按开始事件建立，增量按类型累积到文本部件、参数或搜索结果，结束事件只标记终止；
 * 回放时需要把累积后的内容重新投影为步骤对象。
 *
 * @param index 步骤序号
 * @param type 步骤类型
 * @param initial 步骤开始时的原始对象
 * @author Joker.X
 */

internal class StepState(
    val index: Int,
    val type: String,
    val initial: JsonObject,
) {

    /** 正文或思考的文本部件。 */
    val parts = mutableListOf<TextPart>()

    /** 思考签名。 */
    var signature: String? = null

    /** 函数调用标识或搜索结果关联的调用标识。 */
    var callId: String = ""

    /** 函数名。 */
    var name: String = ""

    /** 函数调用的完整参数。 */
    var initialArguments: JsonObject? = null

    /** 流式累积的参数文本。 */
    val argumentDelta = StringBuilder()

    /** 是否收到参数增量。 */
    var hasArgumentDelta: Boolean = false

    /** 托管搜索调用的参数。 */
    var searchArguments: JsonObject? = null

    /** 托管搜索结果条目。 */
    val results = mutableListOf<JsonElement>()

    /** 托管搜索是否失败。 */
    var isError: Boolean = false

    /** 步骤是否已结束。 */
    var stopped: Boolean = false

    /** 步骤对应的可见输出块类型。 */
    val kind: AgentEvent.AssistantBlockKind?
        get() = when (type) {
            STEP_MODEL_OUTPUT -> AgentEvent.AssistantBlockKind.TEXT
            STEP_THOUGHT -> AgentEvent.AssistantBlockKind.THINKING
            STEP_FUNCTION_CALL -> AgentEvent.AssistantBlockKind.TOOL_CALL
            else -> null
        }

    /**
     * 投影为可回放的步骤对象。
     *
     * @return 步骤对象
     * @author Joker.X
     */
    fun toJson(): JsonObject = when (type) {
        STEP_MODEL_OUTPUT -> initial.withEntry(
            "content",
            JsonArray(parts.map { it.toJson() }),
        )
        STEP_THOUGHT -> {
            var result = initial.withEntry("summary", JsonArray(parts.map { it.toJson() }))
            signature?.let { result = result.withEntry("signature", JsonPrimitive(it)) }
            result
        }
        STEP_FUNCTION_CALL -> initial.withEntry(
            "arguments",
            initialArguments ?: JsonObject(emptyMap()),
        )
        STEP_SEARCH_CALL -> {
            var result = initial
            searchArguments?.let { result = result.withEntry("arguments", it) }
            signature?.let { result = result.withEntry("signature", JsonPrimitive(it)) }
            result
        }
        STEP_SEARCH_RESULT -> {
            var result = initial.withEntry("result", JsonArray(results))
            if (isError) result = result.withEntry("is_error", JsonPrimitive(true))
            signature?.let { result = result.withEntry("signature", JsonPrimitive(it)) }
            result
        }
        else -> initial
    }

    /**
     * 附加单个字段。
     *
     * @param key 字段名
     * @param value 字段值
     * @return 附加后的对象
     * @author Joker.X
     */
    private fun JsonObject.withEntry(key: String, value: JsonElement): JsonObject =
        JsonObject(this + (key to value))

    /**
     * 投影为统一工具调用结构。
     *
     * @return 工具调用对象
     * @author Joker.X
     */
    fun toToolCallJson(): JsonObject = buildJsonObject {
        put("id", callId)
        put("type", "function")
        put(
            "function",
            buildJsonObject {
                put("name", name)
                put(
                    "arguments",
                    (initialArguments ?: JsonObject(emptyMap())).toString(),
                )
            },
        )
    }
}

internal class TextPart {

    /** 部件文本。 */
    val text = StringBuilder()

    /** 引用标注。 */
    val annotations = mutableListOf<JsonObject>()

    /**
     * 投影为 Gemini 文本部件。
     *
     * @return 文本部件对象
     * @author Joker.X
     */
    fun toJson(): JsonObject = buildJsonObject {
        put("type", "text")
        put("text", text.toString())
        if (annotations.isNotEmpty()) put("annotations", JsonArray(annotations))
    }
}
