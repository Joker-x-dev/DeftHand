package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AutomationSnapshotEditor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AutomationSteps
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.ManageAutomationArguments
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** 选择、编辑与两种原生文件的往返校验。 */
class TraceConversionTest {
    /** 计算器观察包含重复操作、独立按键和输入框。 */
    private val screen = AiToolActivity("s", "observe_screen", "", AiToolState.SUCCEEDED, rawResult = """
        {"observation_id":"a","package_name":"test.calc","screen":{"width":100,"height":200},"ui_nodes":[
        {"index":1,"text":"1","view_id":"digit_1"},{"index":0,"text":"0"},{"index":8,"desc":"八"},
        {"index":6,"text":"6"},{"index":9,"secret":false,"editable":true,"center":{"x":20,"y":30}}]}
    """.trimIndent())

    /** 真实点击序列包含两次零。 */
    private val clicks = AiToolActivity("c", "click_sequence", "", AiToolState.SUCCEEDED,
        argsPreview = """{"observation_id":"a"}""", rawResult = """
        {"count":5,"interval_ms":125,"points":[{"index":1,"x":10,"y":20},{"index":0,"x":20,"y":40},
        {"index":0,"x":20,"y":40},{"index":8,"x":80,"y":160},{"index":6,"x":60,"y":120}]}
    """.trimIndent())

    /** 点击 10086 仅保留 1008，文件读回后仍按原顺序执行。 */
    @Test
    fun selectDigits() {
        val selected = TraceSelection.prepare(listOf(screen, clicks), true).dropLast(1).flatMap { it.materialize() }
        val macro = requireNotNull(AiToolTraceConverter.toMacro("计算", selected).value)
        val restored = Json.decodeFromString<List<RecordMacro>>(Json.encodeToString(listOf(macro))).single()
        assertEquals(listOf(.1f, .2f, .2f, .8f), restored.steps.map { it.startX })
        assertEquals(125L, restored.steps.last().delayMs)
        val draft = requireNotNull(AiToolTraceConverter.toRule("计算", selected).value)
        val parsed = SubscriptionJson5.decode(SubscriptionJson5.encode(draft))
        val rules = parsed.apps.single().groups.single().rules
        assertEquals(4, rules.size)
        assertEquals(listOf("[vid=\"digit_1\"]"), rules.first().matches)
        assertEquals(listOf("[desc=\"八\"]"), rules.last().matches)
        assertEquals(listOf(2), rules.last().preKeys)
        val edit = ManageAutomationArguments("rule.keepRules", group = "计算", keep = listOf(2, 4))
        val kept = requireNotNull(AutomationSnapshotEditor.keepRules(parsed, edit))
        val remaining = kept.apps.single().groups.single().rules
        assertNull(remaining.first().preKeys)
        assertEquals(listOf(1), remaining.last().preKeys)
        assertNull(AutomationSnapshotEditor.keepRules(parsed, edit.copy(keep = listOf(8))))
    }

    /** 一次输入只改草稿，原始轨迹保持原文。 */
    @Test
    fun editText() {
        val input = clicks.copy(toolName = "type_text", argsPreview = """{"index":9,"observation_id":"a","text":"10086"}""",
            rawResult = """{"mode":"replace","submitted":false}""")
        val row = TraceSelection.prepare(listOf(screen, input), true).single()
        val edited = row.copy(text = "1008").materialize()
        assertEquals("1008", AiToolTraceConverter.toMacro("输入", edited).value?.steps?.single()?.text)
        assertEquals("10086", row.text)
        assertNull(AiToolTraceConverter.toRule("输入", edited).value)
        assertTrue(row.copy(selected = false).materialize().isEmpty())
    }

    /** 错误快照、重复文本和无效坐标不得产生部分结果。 */
    @Test
    fun rejectInvalidEvidence() {
        val tap = clicks.copy(toolName = "tap_element", rawResult = """{"index":1,"x":100,"y":60}""")
        assertNull(AiToolTraceConverter.toMacro("越界", listOf(screen, tap)).value)
        assertNull(AiToolTraceConverter.toRule("失效", listOf(screen, tap.copy(argsPreview = "{}"))).value)
        val nodes = List(2) { NodeSnapshot(attributes = mapOf("text" to "签到")) }
        val root = NodeSnapshot(children = nodes)
        assertNull(SnapshotTarget.find(root, "签到"))
        assertNull(SnapshotTarget.selector(root, nodes.first()))
    }

    /** 仅保留十步中间五步，同名规则组按包名隔离，重定位不覆盖其他条件。 */
    @Test
    fun selectMiddleAndRepair() {
        val tools = listOf(screen, clicks, screen, clicks)
        val rows = TraceSelection.prepare(tools, false)
        val retained = rows.mapIndexed { i, row -> row.copy(selected = i in 2..6) }.flatMap { it.materialize() }
        val original = requireNotNull(AiToolTraceConverter.toRule("签到", retained).value)
        val app = original.apps.single()
        val before = app.groups.single().rules
        assertEquals(5, before.size)
        assertNull(before.first().preKeys)
        val sibling = app.copy(id = "other.app")
        val draft = original.copy(apps = listOf(app, sibling))
        val args = ManageAutomationArguments("rule.retarget", packageName = app.id, group = "签到", step = 3)
        val node = NodeSnapshot(attributes = mapOf("text" to "立即签到", "left" to "20", "top" to "30",
            "right" to "40", "bottom" to "70"))
        val root = NodeSnapshot(children = listOf(node))
        val selector = requireNotNull(SnapshotTarget.selector(root, node))
        val changed = requireNotNull(AutomationSnapshotEditor.replaceRule(draft, args, selector))
        val parsed = SubscriptionJson5.decode(SubscriptionJson5.encode(changed))
        assertEquals(sibling, parsed.apps.last())
        assertEquals(before[2].copy(matches = listOf(selector)), parsed.apps.first().groups.single().rules[2])
        assertNull(AutomationSnapshotEditor.replaceRule(draft, args.copy(packageName = "wrong"), selector))
        val macro = requireNotNull(AiToolTraceConverter.toMacro("签到", retained).value)
        val step = macro.steps[2]
        assertEquals(step.copy(startX = .3f, startY = .25f), AutomationSnapshotEditor.relocate(step, node, 100, 200))
        assertNull(AutomationSnapshotEditor.relocate(step, node, 10, 20))
    }

    /** 坐标落在列表行留白时选择该行唯一标题，屏幕变化时拒绝推断。 */
    @Test
    fun coordinateRow() {
        val observation = screen.copy(rawResult = """
            {"observation_id":"a","package_name":"test.calc","screen":{"width":100,"height":200},
            "ui_tree_truncated":false,"ui_nodes":[{"index":1,"clickable":true,"bounds":[0,40,100,60]},
            {"index":2,"text":"显示和触控","view_id":"title","bounds":[0,40,35,50]},
            {"index":3,"text":"应用","view_id":"title","bounds":[0,70,35,80]}]}
        """.trimIndent())
        val tap = clicks.copy(toolName = "tap_area", rawResult = """{"x":80,"y":50}""")
        val row = TraceSelection.prepare(listOf(observation, tap), false).single()
        val rule = requireNotNull(AiToolTraceConverter.toRule("设置", row.materialize()).value)
        assertEquals(listOf("""[text="显示和触控"]"""), rule.apps.single().groups.single().rules.single().matches)
        val indexed = tap.copy(toolName = "tap_element", rawResult = """{"index":1,"x":80,"y":50}""")
        val target = TraceSelection.prepare(listOf(observation, indexed), false).single()
        assertTrue(target.available && "显示和触控" in target.title)
        val stale = indexed.copy(argsPreview = """{"observation_id":"b"}""")
        assertFalse(TraceSelection.prepare(listOf(observation, stale), false).single().available)
        assertFalse(TraceSelection.prepare(listOf(tap), false).single().available)
    }

    /** 规则插入、重排与定点按压经原生 JSON5 往返后仍有正确的依赖。 */
    @Test
    fun insertReorderAndTimeRules() {
        val selected = TraceSelection.prepare(listOf(screen, clicks), false).take(2).flatMap { it.materialize() }
        val draft = requireNotNull(AiToolTraceConverter.toRule("测试", selected).value)
        val app = draft.apps.single()
        val group = app.groups.single()
        val insert = ManageAutomationArguments("rule.insert", step = 2, delayMs = 450, durationMs = 650)
        val steps = requireNotNull(AutomationSteps.rules(group, insert, """[text="确认"]"""))
        assertEquals(listOf(0, 2, 1), steps.map { it.key })
        val move = ManageAutomationArguments("rule.reorder", order = listOf(2, 3, 1))
        val changed = group.copy(rules = steps)
        assertNull(AutomationSteps.rules(changed, move.copy(order = listOf(1, 1, 3)), null))
        val sorted = requireNotNull(AutomationSteps.rules(changed, move, null))
        val timing = ManageAutomationArguments("rule.timing", step = 1, durationMs = 900)
        val timed = requireNotNull(AutomationSteps.rules(group.copy(rules = sorted), timing, null))
        val result = draft.copy(apps = listOf(app.copy(groups = listOf(group.copy(rules = timed)))))
        assertEquals(result, SubscriptionJson5.decode(SubscriptionJson5.encode(result)))
        assertEquals(listOf(null, listOf(2), listOf(1)), timed.map { it.preKeys })
        assertEquals(450L, timed.first().actionDelay)
        assertEquals(900L, timed.first().swipeArg?.duration)
        assertTrue(result.apps.single().groups.single().valid)
    }

    /** 验证录制按原生格式创建和变更，越界和重复序号拒绝保存。 */
    @Test
    fun createInsertAndReorderMacro() {
        val selected = TraceSelection.prepare(listOf(screen, clicks), true).take(2).flatMap { it.materialize() }
        val draft = requireNotNull(AiToolTraceConverter.toMacro("测试", selected).value)
        val create = ManageAutomationArguments("macro.create", delayMs = 300)
        val first = requireNotNull(AutomationSteps.macro(emptyList(), create, draft.steps.first()))
        val add = ManageAutomationArguments("macro.insert", step = 1)
        val both = requireNotNull(AutomationSteps.macro(first, add, draft.steps.last()))
        val move = ManageAutomationArguments("macro.reorder", order = listOf(2, 1))
        val sorted = requireNotNull(AutomationSteps.macro(both, move, null))
        val timing = ManageAutomationArguments("macro.timing", step = 2, delayMs = 500, durationMs = 80)
        val timed = requireNotNull(AutomationSteps.macro(sorted, timing, null))
        assertEquals(300L, timed.first().delayMs)
        assertEquals(draft.steps.last().copy(delayMs = 500, durationMs = 80), timed.last())
        assertEquals(timed, Json.decodeFromString<RecordMacro>(Json.encodeToString(draft.copy(steps = timed))).steps)
        assertNull(AutomationSteps.macro(sorted, timing.copy(delayMs = 10001), null))
        assertNull(AutomationSteps.macro(sorted, move.copy(order = listOf(2, 2)), null))
        assertNull(TraceOffer.from(listOf(screen)))
        assertEquals(2, TraceOffer.from(listOf(screen, clicks))?.actions?.size)
        assertTrue(TraceOffer.from(listOf(clicks.copy(rawResult = "{}")))!!.actions.isEmpty())
    }
}
