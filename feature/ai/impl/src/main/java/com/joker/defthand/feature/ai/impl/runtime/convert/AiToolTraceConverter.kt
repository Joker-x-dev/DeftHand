package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionPolicy
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import kotlinx.serialization.json.*

/** 从单轮执行结果生成完整的屏幕操作序列。 */
internal object AiToolTraceConverter {
    /** 转存结果及阻止保存的原因。 */
    data class Result<T>(val value: T?, val skipped: List<String>)

    /** 与操作绑定的观察及实测结果。 */
    private class Action(val tool: AiToolActivity, val snapshot: JsonObject, val output: JsonObject) {
        /** 工具请求参数。 */
        val args = parse(tool.argsPreview)

        /**
         * @param key 像素字段
         * @param axis 屏幕维度
         * @return 回放相对坐标
         */
        fun coordinate(key: String, axis: String): Float {
            val size = (output["screen"] ?: snapshot["screen"]) as? JsonObject
            val extent = size?.number(axis) ?: error("缺少屏幕尺寸，请重新观察后操作")
            val pixel = output.number(key) ?: error("缺少实际操作坐标")
            check(extent.isFinite() && extent > 0 && pixel >= 0 && pixel < extent) { "坐标超出屏幕" }
            return pixel / extent
        }

        /** @return 与操作同源的节点列表 */
        fun nodes(): List<JsonObject> {
            val id = snapshot.str("observation_id")
            check(!id.isNullOrBlank() && args.str("observation_id") == id) { "操作与快照不匹配" }
            return (snapshot["ui_nodes"] as? JsonArray)?.map { it.jsonObject } ?: error("缺少界面节点")
        }

        /** @return 经唯一性校验的节点选择器 */
        fun selector(): String {
            check(snapshot.str("ui_tree_truncated") != "true") { "快照不完整，无法确认目标唯一" }
            val rows = nodes()
            val index = output.str("index") ?: error("缺少操作节点")
            val row = rows.singleOrNull { it.str("index") == index } ?: error("找不到对应节点")
            check(row.str("secret") != "true" && output.str("healed") != "true") { "无法确认实际点击的节点" }
            val children = rows.map { item ->
                NodeSnapshot(name = item.str("class"), attributes = buildMap {
                    item.str("view_id")?.let { put(if (":id/" in it) "id" else "vid", it) }
                    if (item.str("editable") != "true") item.str("text")?.let { put("text", it) }
                    item.str("desc")?.let { put("desc", it) }
                })
            }
            return SnapshotTarget.selector(NodeSnapshot(children = children), children[rows.indexOf(row)])
                ?: error("无法唯一定位操作节点，请重新采集快照")
        }
    }

    /**
     * @param tools 本轮轨迹
     * @param convert 完整动作序列转换
     * @return 任一步失败时不返回部分结果
     */
    private fun <T> convert(tools: List<AiToolActivity>, convert: (List<Action>) -> T): Result<T> {
        return try {
            var snapshot = parse("")
            val actions = mutableListOf<Action>()
            for (tool in tools) {
                if (tool.toolName in setOf("observe_screen", "ask_explorer")) {
                    snapshot = if (tool.success == true) parse(tool.rawResult) else parse("")
                } else if (tool.toolName in AiReplySuggestionPolicy.SCREEN_ACTION_TOOLS) {
                    check(tool.success == true && !tool.sensitive) { "含失败或敏感步骤，未保存" }
                    val output = parse(tool.rawResult)
                    check(output.isNotEmpty() && output.str("ok") != "false") { "操作结果不完整" }
                    actions += Action(tool, snapshot, output)
                } else if (tool.toolName in setOf("open_app", "launch_app", "open_uri")) {
                    check(actions.isEmpty()) { "无法转存中途切换应用的操作" }
                    snapshot = parse("")
                }
            }
            check(actions.isNotEmpty()) { "没有可转换的屏幕操作" }
            Result(convert(actions), emptyList())
        } catch (failure: IllegalStateException) {
            Result(null, listOf(failure.message ?: "轨迹无法转换"))
        } catch (_: IllegalArgumentException) {
            Result(null, listOf("快照格式异常，未保存"))
        }
    }

    /**
     * @param task 任务名称
     * @param tools 本轮轨迹
     * @return 录制草稿
     */
    fun toMacro(task: String, tools: List<AiToolActivity>): Result<RecordMacro> = convert(tools) { actions ->
        val steps = mutableListOf<RecordStep>()
        for (action in actions) with(action) {
            val delay = if (steps.isEmpty()) 0L else output.str("interval_ms")?.toLongOrNull()?.coerceIn(0L, 60000L) ?: 300L
            val duration = output.str("duration_ms")?.toLongOrNull() ?: 0L
            check(duration in 0L..60000L) { "手势时长异常" }
            steps += when (tool.toolName) {
                "tap", "tap_area", "tap_element", "long_press", "long_press_element" -> RecordStep(
                    if (tool.toolName.startsWith("long_press")) RecordStepType.LONG_PRESS else RecordStepType.CLICK,
                    coordinate("x", "width"), coordinate("y", "height"), durationMs = duration, delayMs = delay,
                )
                "swipe", "scroll", "scroll_element" -> RecordStep(
                    RecordStepType.SWIPE, coordinate("from_x", "width"), coordinate("from_y", "height"),
                    coordinate("to_x", "width"), coordinate("to_y", "height"), durationMs = duration, delayMs = delay,
                )
                "press_key" -> {
                    check(output.str("button") == "BACK") { "仅支持转存返回键" }
                    RecordStep(RecordStepType.BACK, 0f, 0f, delayMs = delay)
                }
                "type_text" -> {
                    check(output.str("submitted") == "false" && output.str("mode") == "replace") {
                        "无法安全回放追加输入或提交"
                    }
                    val text = args.str("text")?.takeIf { it.length in 1..4000 } ?: error("输入内容为空或过长")
                    val point = if (output["screen"] != null && output["x"] != null) this else {
                        val node = nodes().singleOrNull { it.str("index") == args.str("index") }
                        check(node?.str("secret") == "false" && node.str("editable") == "true") { "无法确认输入框" }
                        Action(tool, snapshot, node["center"] as? JsonObject ?: error("输入框没有坐标"))
                    }
                    RecordStep(RecordStepType.INPUT, point.coordinate("x", "width"),
                        point.coordinate("y", "height"), delayMs = delay, text = text)
                }
                else -> error("不支持转存该操作")
            }
        }
        RecordMacro(id = "", name = task.take(20).ifBlank { "AI 录制" }, categoryId = "all", steps = steps)
    }

    /**
     * @param task 任务名称
     * @param tools 本轮轨迹
     * @return 同应用的顺序规则草稿
     */
    fun toRule(task: String, tools: List<AiToolActivity>): Result<RawSubscription> = convert(tools) { actions ->
        val app = actions.first().snapshot.str("package_name")
        check(!app.isNullOrBlank()) { "缺少应用包名" }
        val name = task.take(30).ifBlank { "屏幕操作" }
        val rules = actions.mapIndexed { index, action ->
            check(action.snapshot.str("package_name") == app) { "跨应用操作无法合并为同一规则组" }
            val gesture = when (action.tool.toolName) {
                "tap_element" -> "click"
                "long_press_element" -> "longClick"
                else -> error("该操作仅支持转存为录制")
            }
            RawSubscription.RawAppRule(key = index, matches = listOf(action.selector()), action = gesture,
                preKeys = if (index == 0) null else listOf(index - 1), actionMaximum = 1)
        }
        val group = RawSubscription.RawAppGroup(key = 1, name = name, rules = rules)
        check(group.valid) { "规则组校验失败" }
        RawSubscription(id = -1L, name = "AI：$name", version = 1,
            apps = listOf(RawSubscription.RawApp(id = app, name = null, groups = listOf(group))))
    }

    /**
     * @param text 工具数据
     * @return 结构化对象
     */
    private fun parse(text: String): JsonObject =
        if (text.isBlank()) JsonObject(emptyMap()) else Json.parseToJsonElement(text).jsonObject

    /**
     * @param key 字段名称
     * @return 字段文本
     */
    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    /**
     * @param key 数值字段
     * @return 坐标或尺寸
     */
    private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.floatOrNull
}
