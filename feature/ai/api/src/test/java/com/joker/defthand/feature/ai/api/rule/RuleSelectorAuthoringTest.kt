package com.joker.defthand.feature.ai.api.rule

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot

/**
 * AI 写选择器的验证逻辑测试。
 *
 * 最关键的不变量：**模型给出的选择器必须命中用户指定的那个节点**，否则一律丢弃并给出原因。
 * 这里用一棵手工构造的节点树做判定依据，不依赖模型与设备。
 *
 * @author Joker.X
 */
class RuleSelectorAuthoringTest {

    private val skipButton = node("android.widget.Button", "vid" to "skip", "text" to "跳过")
    private val adClose = node("android.widget.ImageView", "vid" to "ad_close", "desc" to "关闭广告")
    private val otherClose = node("android.widget.ImageView", "vid" to "other_close", "desc" to "关闭广告")
    private val adContainer = node(
        "android.widget.FrameLayout",
        "vid" to "ad_container",
        children = listOf(skipButton, adClose),
    )
    private val root = node(
        "android.widget.FrameLayout",
        "vid" to "root",
        children = listOf(adContainer, otherClose),
    )

    private fun node(
        name: String,
        vararg attributes: Pair<String, String>,
        children: List<NodeSnapshot> = emptyList(),
    ) = NodeSnapshot(name = name, attributes = attributes.toMap(), children = children)

    @Test
    fun keepsCandidateThatHitsTargetNode() {
        val outcome = RuleSelectorAuthoring.verify(root, skipButton, listOf("[vid=\"skip\"]"))
        assertEquals(1, outcome.suggestions.size, "命中目标的选择器应被保留")
        assertEquals("[vid=\"skip\"]", outcome.suggestions.first().selector)
        assertEquals(1, outcome.suggestions.first().matchCount)
        assertTrue(outcome.rejected.isEmpty())
    }

    @Test
    fun rejectsCandidateThatMissesTargetNode() {
        // 语法合法、也能命中节点，但命中的是「另一个关闭按钮」，目标节点是跳过按钮
        val outcome = RuleSelectorAuthoring.verify(root, skipButton, listOf("[vid=\"other_close\"]"))
        assertTrue(outcome.suggestions.isEmpty(), "没命中目标节点就不能返回给页面")
        assertEquals(1, outcome.rejected.size)
        assertTrue(
            outcome.rejected.first().contains("未命中目标节点"),
            "拒绝原因要能说清为什么：${outcome.rejected.first()}",
        )
    }

    @Test
    fun keepsOverWideCandidateButReportsMatchCount() {
        // 命中了目标、但同时也命中另一个同文案的节点：按设计保留，但把命中数报给用户判断
        val outcome = RuleSelectorAuthoring.verify(root, adClose, listOf("[desc=\"关闭广告\"]"))
        assertEquals(1, outcome.suggestions.size)
        assertEquals(2, outcome.suggestions.first().matchCount)
    }

    @Test
    fun rejectsInvalidSelector() {
        val outcome = RuleSelectorAuthoring.verify(root, skipButton, listOf("[vid=\"skip\""))
        assertTrue(outcome.suggestions.isEmpty())
        assertTrue(outcome.rejected.first().contains("语法非法"))
    }

    @Test
    fun ordersSuggestionsByPrecision() {
        val outcome = RuleSelectorAuthoring.verify(
            root,
            skipButton,
            listOf("[text=\"跳过\"]", "[vid=\"ad_container\"] [vid=\"skip\"]"),
        )
        assertEquals(2, outcome.suggestions.size)
        assertTrue(outcome.suggestions.first().matchCount <= outcome.suggestions.last().matchCount)
    }

    @Test
    fun parsesSelectorsFromObjectArrayAndProse() {
        assertEquals(
            listOf("[vid=\"skip\"]"),
            RuleSelectorAuthoring.parseSelectors("""{"selectors":["[vid=\"skip\"]"]}"""),
        )
        assertEquals(
            listOf("[vid=\"a\"]", "[vid=\"b\"]"),
            RuleSelectorAuthoring.parseSelectors("""["[vid=\"a\"]","[vid=\"b\"]"]"""),
        )
        assertTrue(RuleSelectorAuthoring.parseSelectors("我不知道").isEmpty())
    }

    @Test
    fun nodeTableMarksTargetAndStaysBounded() {
        val table = RuleSelectorAuthoring.buildNodeTable(root, skipButton)
        val targets = table.filter { it.isTarget }
        assertEquals(1, targets.size, "节点表必须标出唯一的目标节点")
        assertTrue(table.size <= 60, "节点表要裁剪，不能把整棵树塞进提示词")
        assertEquals(0, table.first().index, "下标要与前序遍历一致，页面才能用它定位节点")
        // 目标节点的祖先链要在表里，模型才能写结构关系
        assertTrue(table.any { it.index < targets.first().index }, "祖先节点应出现在目标之前")
    }

    /** 节点预算用尽时仍保留末尾目标和父节点，并隐藏输入内容。 */
    @Test
    fun keepsLateTargetWithinBudget() {
        val secret = node("EditText", "editable" to "true", "text" to "private-value")
        val longText = node("TextView", "text" to "长".repeat(9000))
        val container = node("List", children = listOf(secret, longText, skipButton))
        val page = node("Page", children = List(500) { node("TextView", "text" to "行$it") } + container)
        val rows = RuleSelectorAuthoring.buildNodeTable(page, skipButton)
        assertTrue(rows.size <= 12)
        assertEquals(504, rows.single { it.isTarget }.index)
        assertTrue(rows.any { it.name == "List" })
        assertTrue(rows.none { "private-value" in it.attributes || "长" in it.attributes })
        assertTrue(rows.sumOf { it.name.length + it.attributes.length } < 1200)
    }

    /** 同名项需要消歧，唯一精确标题优先于包含该标题的其他项。 */
    @Test
    fun avoidsAmbiguousTargets() {
        assertEquals(null, RuleSelectorAuthoring.resolveTargetByKeyword(root, "关闭广告"))
        val page = node("Page", children = listOf(node("TextView", "text" to "跳过动画"), skipButton))
        assertEquals(skipButton, RuleSelectorAuthoring.resolveTargetByKeyword(page, "跳过"))
    }

    /** 根据目标属性与编辑场景选取单章。 */
    @Test
    fun selectsOnlyRelevantGuide() {
        assertEquals(RuleKnowledge.NODES, RuleKnowledge.select(root, skipButton, false))
        assertEquals(RuleKnowledge.REPAIR, RuleKnowledge.select(root, skipButton, true))
        assertEquals(RuleKnowledge.REPEATED, RuleKnowledge.select(root, adClose, false))
        val timer = node("Button", "text" to "跳过 3 秒")
        assertEquals(RuleKnowledge.DYNAMIC, RuleKnowledge.select(timer, timer, false))
    }

    /** 复用资源标识时通过真实标题消歧，完全相同的节点不能自动选择。 */
    @Test
    fun verifiesLocalFallbackAgainstFullSnapshot() {
        val target = node("Button", "vid" to "title", "text" to "每日签到")
        val other = node("Button", "vid" to "title", "text" to "签到记录")
        val page = node("List", children = listOf(other, target))
        val result = RuleSelectorAuthoring.exactSuggestions(page, target, emptyList())
        assertTrue(result.suggestions.isNotEmpty() && result.suggestions.all { it.matchCount == 1 })
        val duplicate = node("Button", "vid" to "title", "text" to "每日签到")
        val ambiguous = node("List", children = listOf(duplicate, target))
        assertTrue(RuleSelectorAuthoring.exactSuggestions(ambiguous, target, emptyList()).suggestions.isEmpty())
    }
}
