package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionPolicy
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import kotlinx.serialization.json.*

/**
 * 转存表单中的独立步骤，重复点击按执行顺序保留。
 * @param observation 产生节点的观察
 * @param tool 原始动作
 * @param title 用户可读的操作摘要
 * @param text 可编辑的输入内容
 * @param available 目标格式是否支持
 * @param selected 是否保留
 */
internal data class TraceSelection(
    val observation: AiToolActivity?,
    val tool: AiToolActivity,
    val title: String,
    val text: String?,
    val available: Boolean,
    val selected: Boolean = available,
) {
    /** @return 仅在确认后重建所选步骤，保留原始观察关联 */
    fun materialize(): List<AiToolActivity> {
        if (!available || !selected) return emptyList()
        val action = if (text == null) tool else {
            val args = Json.parseToJsonElement(tool.argsPreview).jsonObject
            tool.copy(argsPreview = JsonObject(args + ("text" to JsonPrimitive(text))).toString())
        }
        return listOfNotNull(observation, action)
    }

    /** 轨迹拆分与格式适配。 */
    companion object {
        /**
         * @param tools 本轮工具记录
         * @param macro 是否转存录制
         * @return 表单步骤
         */
        fun prepare(tools: List<AiToolActivity>, macro: Boolean): List<TraceSelection> = buildList {
            var observation: AiToolActivity? = null
            for (tool in tools) {
                if (tool.toolName in setOf("observe_screen", "ask_explorer")) {
                    observation = tool.takeIf { it.success == true }
                }
                if (tool.toolName in setOf("launch_app", "open_uri", "open_system_panel")) observation = null
                if (tool.toolName !in AiReplySuggestionPolicy.SCREEN_ACTION_TOOLS) continue
                val output = decode(tool.rawResult)
                val points = output?.get("points") as? JsonArray
                val sequence = tool.toolName == "click_sequence"
                val split = sequence && points != null && points.isNotEmpty() &&
                    points.size == output["count"]?.toString()?.toIntOrNull() && points.all { it is JsonObject }
                val actions = if (split) points.map { point ->
                    val fields = point.jsonObject + output.filterKeys { it in setOf("screen", "interval_ms") }
                    tool.copy(toolName = "tap_element", rawResult = JsonObject(fields).toString())
                } else listOf(tool)
                val snapshot = observation?.let { decode(it.rawResult) }
                for (original in actions) {
                    val result = decode(original.rawResult)
                    val coordinate = original.toolName in setOf("tap", "tap_area", "long_press")
                    // 无标题的可点击列表行仅从同一次观察提取内部标题。
                    val indexed = original.toolName in setOf("tap_element", "long_press_element") &&
                        result?.get("index") is JsonPrimitive && result["index"] != JsonNull &&
                        snapshot?.get("observation_id") == decode(original.argsPreview)?.get("observation_id")
                    val located = if ((coordinate || indexed) && snapshot != null && result != null) {
                        TraceNodeLocator.locate(snapshot, result)
                    } else null
                    val action = if (!macro && located != null && snapshot != null && result != null) {
                        original.copy(
                            toolName = if (original.toolName.startsWith("long_press")) "long_press_element" else "tap_element",
                            argsPreview = buildJsonObject { put("observation_id", snapshot["observation_id"] ?: JsonNull) }.toString(),
                            rawResult = JsonObject(result + ("index" to (located["index"] ?: JsonNull))).toString(),
                        )
                    } else original
                    val label = listOf(located?.get("text"), located?.get("desc"), result?.get("label"))
                        .firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                    val name = BuiltinTool.entries.firstOrNull { it.id == action.toolName }?.title ?: "屏幕操作"
                    val input = action.toolName == "type_text"
                    val text = if (input && !action.sensitive) {
                        (decode(action.argsPreview)?.get("text") as? JsonPrimitive)?.contentOrNull
                    } else null
                    val reason = when {
                        action.success != true -> "执行失败"
                        action.sensitive -> "敏感操作"
                        result == null || (sequence && !split) -> "缺少操作记录"
                        !macro && result["healed"] == JsonPrimitive(true) -> "实际点击偏离原节点"
                        !macro && coordinate && located == null -> "快照无法确认点击位置"
                        !macro && action.toolName !in setOf("tap_element", "long_press_element") -> "仅支持录制"
                        input && text == null -> "缺少输入内容"
                        action.toolName == "press_key" && result["button"] != JsonPrimitive("BACK") -> "不支持此按键"
                        else -> null
                    }
                    val detail = reason ?: label?.take(50) ?: when {
                        input -> "输入框"
                        action.toolName == "press_key" -> "返回"
                        result?.get("x") != null -> "位置 " + result["x"] + "，" + result["y"]
                        result?.get("from_x") != null -> "从 " + result["from_x"] + "，" + result["from_y"] +
                            " 到 " + result["to_x"] + "，" + result["to_y"]
                        else -> "屏幕操作"
                    }
                    val row = TraceSelection(observation, action, "$name · $detail", text, reason == null)
                    // 逐项预检，缺少快照的旧步骤不阻止保留其他有效动作。
                    val error = when {
                        reason != null -> null
                        macro -> AiToolTraceConverter.toMacro("", row.materialize()).skipped.firstOrNull()
                        else -> AiToolTraceConverter.toRule("", row.materialize()).skipped.firstOrNull()
                    }
                    add(if (error == null) row else row.copy(title = "$name · $error", available = false, selected = false))
                }
                // 界面可能随动作发生变化，坐标推断仅接受紧邻操作的观察。
                observation = null
            }
        }

        /**
         * @param raw 原始记录
         * @return 可读取的工具数据
         */
        private fun decode(raw: String): JsonObject? = try {
            Json.parseToJsonElement(raw) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
