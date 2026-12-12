package com.joker.defthand.feature.rule.api.snapshot

import com.joker.defthand.feature.rule.api.selector.Selector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 快照节点适配器测试。
 *
 * 适配器决定离线试匹配的判定是否与真实运行一致，因此需要逐项验证：
 * 字符串属性原样返回、布尔与数值按名称还原类型、结构化属性从树推导。
 *
 * @author Joker.X
 */
class NodeSnapshotAdapterTest {

    /** 测试节点查找表，键为构造时给出的标识。 */
    private val nodes = mutableMapOf<String, NodeSnapshot>()

    /** 测试用节点树，结构对齐选择器测试中的示例树。 */
    private val tree: NodeSnapshot = buildTree()

    @Test
    fun stringAttributesAreReturnedAsIs() {
        val title = find("title")

        assertEquals("Title", NodeSnapshotAdapter.getAttr(title, "text"))
        assertEquals("android.widget.TextView", NodeSnapshotAdapter.getName(title))
        assertEquals("android:id/title", NodeSnapshotAdapter.getAttr(title, "id"))
    }

    @Test
    fun booleanAndIntAttributesAreRestoredToTheirTypes() {
        val confirm = find("confirm")

        assertEquals(true, NodeSnapshotAdapter.getAttr(confirm, "clickable"))
        assertEquals(false, NodeSnapshotAdapter.getAttr(confirm, "visibleToUser"))
        // 数值必须还原成 Int，否则 [width<300] 这类比较会按字符串处理
        assertEquals(120, NodeSnapshotAdapter.getAttr(confirm, "width"))
        assertEquals(48, NodeSnapshotAdapter.getAttr(confirm, "height"))
    }

    @Test
    fun structuralAttributesComeFromTheTree() {
        val header = find("header")
        val title = find("title")

        assertEquals(3, NodeSnapshotAdapter.getAttr(header, "childCount"))
        assertEquals(0, NodeSnapshotAdapter.getAttr(title, "index"))
        assertEquals(1, NodeSnapshotAdapter.getAttr(find("confirm"), "index"))
        assertEquals(2, NodeSnapshotAdapter.getAttr(find("cancel"), "depth"))
        assertEquals(header, NodeSnapshotAdapter.getAttr(title, "parent"))
        assertEquals(tree, NodeSnapshotAdapter.getAttr(header, "parent"))
        assertEquals(null, NodeSnapshotAdapter.getAttr(tree, "parent"))
    }

    @Test
    fun missingAttributeIsNull() {
        assertNull(NodeSnapshotAdapter.getAttr(find("title"), "vid"))
        assertNull(NodeSnapshotAdapter.getAttr(find("title"), "unknownAttribute"))
    }

    @Test
    fun siblingNodesWithSameShapeStayDistinct() {
        // 两个同构兄弟节点必须能被区分，否则 index 与兄弟遍历都会指向第一个
        val first = NodeSnapshot("Button", mapOf("text" to "same", "width" to "10"))
        val second = NodeSnapshot("Button", mapOf("text" to "same", "width" to "10"))
        val parent = NodeSnapshot("FrameLayout", emptyMap(), listOf(first, second))
        assertNotNull(parent)

        assertEquals(0, NodeSnapshotAdapter.getAttr(first, "index"))
        assertEquals(1, NodeSnapshotAdapter.getAttr(second, "index"))
    }

    @Test
    fun selectorMatchesBehaveLikeLiveMatching() {
        // 期望值与既有选择器测试保持一致（同一棵树结构），确保适配器没有把树结构接反
        val cases = listOf(
            Triple("TextView[text='Title'] + Button[text='Confirm']", "confirm", "confirm"),
            Triple("@TextView[text='Title'] + Button[text='Confirm']", "confirm", "title"),
            Triple("Button[text='Confirm'] - TextView[text='Title']", "title", "title"),
            Triple("@Button[text='Confirm'] - TextView[text='Title']", "title", "confirm"),
            Triple("LinearLayout[vid='header'] > TextView[text='Title']", "title", "title"),
            Triple("TextView[text='Title'] < LinearLayout[vid='header']", "header", "header"),
            Triple("@ImageView[desc='logo'] <<n FrameLayout[vid='content']", "content", "logo"),
            Triple("FrameLayout[id='root'] >n ImageView[desc='logo']", "logo", "logo"),
            Triple("[width<110]", "title", "title"),
            Triple("[clickable=true][text='Confirm']", "confirm", "confirm"),
        )

        cases.forEach { (source, startKey, expectedKey) ->
            val actual = Selector.compile(source).value.match(find(startKey), NodeSnapshotAdapter)
            assertEquals(
                find(expectedKey),
                actual,
                "选择器 $source 从 $startKey 出发应命中 $expectedKey",
            )
        }
    }

    @Test
    fun treeWideMatchFindsTargetsOfWholeSelectors() {
        // 试匹配面向整棵树：逐个候选节点尝试整条选择器，而不是只判断根节点
        val result = NodeSnapshotMatcher.match(tree, "Button[text='Confirm'] - TextView[text='Title']")

        assertEquals(true, result.hasMatch)
        assertEquals(true, result.matchedNodes.any { it === find("title") })
        assertEquals(8, result.nodeCount)
        // 命中的选择器片段带有字符区间，页面据此高亮选择器文本
        assertEquals(true, result.matchedRanges.isNotEmpty())
        assertEquals(false, result.selectorInvalid)

        // 带 @ 目标标记时返回的是标记节点，而不是候选节点
        val targeted = NodeSnapshotMatcher.match(tree, "@Button[text='Confirm'] - TextView[text='Title']")
        assertEquals(true, targeted.matchedNodes.any { it === find("confirm") })
    }

    @Test
    fun invalidSelectorIsReportedInsteadOfMatching() {
        val result = NodeSnapshotMatcher.match(tree, "[text=\"未闭合\"")

        assertEquals(false, result.hasMatch)
        assertEquals(true, result.selectorInvalid)
    }

    @Test
    fun blankSelectorMatchesNothing() {
        val result = NodeSnapshotMatcher.match(tree, "   ")

        assertEquals(false, result.hasMatch)
        assertEquals(false, result.selectorInvalid)
    }

    @Test
    fun flattenKeepsDepthAndOrder() {
        val rows = tree.flatten()

        assertEquals(8, rows.size)
        assertEquals(0, rows.first().second)
        assertEquals(tree, rows.first().first)
        // 末项是最深的后代，层级与树的实际深度一致
        assertEquals(find("logo"), rows.last().first)
        assertEquals(3, rows.last().second)
    }

    @Test
    fun depthOfCountsAncestors() {
        assertEquals(0, tree.depthOf())
        assertEquals(3, find("logo").depthOf())
    }

    /**
     * 断言选择器命中了指定节点。
     *
     * @param selector 选择器文本
     * @param expectedId 期望命中的节点标识
     * @author Joker.X
     */
    private fun assertMatches(selector: String, expectedId: String) {
        val result = NodeSnapshotMatcher.match(tree, selector)
        val matchedKeys = nodes.filterValues { node -> result.matchedNodes.any { it === node } }.keys
        assertEquals(true, result.hasMatch, "选择器 $selector 应至少命中一个节点，实际 $matchedKeys")
        assertEquals(
            true,
            result.matchedNodes.any { node -> node === find(expectedId) },
            "选择器 $selector 应命中 $expectedId，实际 $matchedKeys",
        )
    }

    /**
     * 按标识查找节点。
     *
     * 节点允许同构（属性完全相同），因此测试用显式标识建立查找表，不靠属性反查。
     *
     * @param key 构造时给出的节点标识
     * @return 节点
     * @author Joker.X
     */
    private fun find(key: String): NodeSnapshot = nodes.getValue(key)

    /**
     * 构造测试用节点树。
     *
     * 结构与选择器测试中的示例树保持一致，便于复用既有的关系方向预期。
     *
     * @return 根节点
     * @author Joker.X
     */
    private fun buildTree(): NodeSnapshot = node(
        key = "root",
        name = "android.widget.FrameLayout",
        attributes = mapOf("id" to "root", "width" to "1080", "height" to "1920"),
        children = listOf(
            node(
                key = "header",
                name = "android.widget.LinearLayout",
                attributes = mapOf("id" to "header", "vid" to "header"),
                children = listOf(
                    node(
                        key = "title",
                        name = "android.widget.TextView",
                        attributes = mapOf("id" to "android:id/title", "text" to "Title", "width" to "100"),
                    ),
                    node(
                        key = "confirm",
                        name = "android.widget.Button",
                        attributes = mapOf(
                            "text" to "Confirm",
                            "clickable" to "true",
                            "visibleToUser" to "false",
                            "width" to "120",
                            "height" to "48",
                        ),
                    ),
                    node(
                        key = "cancel",
                        name = "android.widget.Button",
                        attributes = mapOf("text" to "Cancel", "width" to "80"),
                    ),
                ),
            ),
            node(
                key = "content",
                name = "android.widget.FrameLayout",
                attributes = mapOf("id" to "content", "vid" to "content"),
                children = listOf(
                    node(
                        key = "card",
                        name = "Card",
                        attributes = mapOf("id" to "card", "vid" to "card"),
                        children = listOf(
                            node(
                                key = "logo",
                                name = "android.widget.ImageView",
                                attributes = mapOf("desc" to "logo"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    /**
     * 构造单个节点。
     *
     * @param name 类名
     * @param attributes 属性
     * @param children 子节点
     * @return 节点
     * @author Joker.X
     */
    private fun node(
        key: String,
        name: String,
        attributes: Map<String, String> = emptyMap(),
        children: List<NodeSnapshot> = emptyList(),
    ): NodeSnapshot = NodeSnapshot(name = name, attributes = attributes, children = children)
        .also { created -> nodes[key] = created }
}
