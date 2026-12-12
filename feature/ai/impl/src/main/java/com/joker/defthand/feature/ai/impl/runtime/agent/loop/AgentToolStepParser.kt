
package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentExecutedAction
import com.joker.defthand.feature.ai.api.model.agent.AgentExecutedStep
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 从工具调用与结果提取归一化屏幕步骤。
 *
 * @author Joker.X
 */
internal object AgentToolStepParser {

    /**
     * 解析一次工具调用。
     *
     * @param call 工具调用
     * @param result 工具结果
     * @return 屏幕步骤，非屏幕工具返回 null
     * @author Joker.X
     */
    fun parse(call: ToolCall, result: ToolResult): AgentExecutedStep? {
        val args = runCatching { Json.parseToJsonElement(call.argumentsJson).jsonObject }
            .getOrNull() ?: JsonObject(emptyMap())
        val success = runCatching {
            (Json.parseToJsonElement(result.content).jsonObject["ok"] as? JsonPrimitive)?.contentOrNull
                ?.toBooleanStrictOrNull()
        }.getOrNull() ?: true
        return when (call.name) {
            "tap", "tap_area" -> step(
                call, AgentExecutedAction.CLICK,
                x = args.float("x"), y = args.float("y"), success = success,
            )

            "tap_element" -> step(
                call, AgentExecutedAction.TAP_ELEMENT, success = success,
                source = "NODE",
            )

            "type_text" -> step(
                call, AgentExecutedAction.INPUT, success = success,
                text = args.string("text").orEmpty(),
            )

            "swipe" -> step(
                call, AgentExecutedAction.SWIPE, success = success,
                x = args.float("x1"), y = args.float("y1"),
                endX = args.float("x2"), endY = args.float("y2"),
            )

            "press_key" -> if (args.string("key")?.uppercase() == "BACK") {
                step(call, AgentExecutedAction.BACK, success = success)
            } else {
                null
            }

            else -> null
        }
    }

    private fun step(
        call: ToolCall,
        action: AgentExecutedAction,
        x: Float? = null,
        y: Float? = null,
        endX: Float? = null,
        endY: Float? = null,
        text: String = "",
        success: Boolean = true,
        source: String = "COORDINATE",
    ): AgentExecutedStep = AgentExecutedStep(
        toolCallId = call.id,
        toolName = call.name,
        action = action,
        startX = x ?: 0f,
        startY = y ?: 0f,
        endX = endX ?: 0f,
        endY = endY ?: 0f,
        inputText = text,
        success = success,
        source = source,
    )

    private fun JsonObject.float(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
