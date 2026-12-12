package com.joker.defthand.feature.rule.impl.editor.state

/**
 * 试匹配可选快照。
 *
 * @param id 快照主键
 * @param label 展示名称，通常为应用名 + 采集时间
 * @author Joker.X
 */
data class RuleEditorSnapshotOption(
    val id: Long,
    val label: String,
)

/**
 * 试匹配结果中的节点行。
 *
 * @param text 节点摘要
 * @param depth 层级，用于缩进展示
 * @param matched 该节点是否为命中目标
 * @author Joker.X
 */
data class RuleEditorMatchRow(
    /** 节点在快照前序遍历里的下标：试匹配列表与 AI 写选择器都用它定位同一个节点 */
    val index: Int,
    val text: String,
    val depth: Int,
    val matched: Boolean,
)

/**
 * 选择器试匹配状态。
 *
 * @param snapshots 可选快照
 * @param selectedSnapshotId 当前选中的快照，为空表示尚未选择
 * @param running 是否正在匹配
 * @param matchedCount 命中节点数量
 * @param hasResult 是否已产出结果
 * @param oldFormatSnapshot 选中的快照是否为旧格式（没有全保真节点数据）
 * @param fragments 命中的选择器片段文本
 * @param rows 节点树行，命中节点带标记
 * @param truncated 节点树是否因为长度被截断
 * @author Joker.X
 */
data class RuleEditorMatchUiState(
    val snapshots: List<RuleEditorSnapshotOption> = emptyList(),
    val selectedSnapshotId: Long? = null,
    val running: Boolean = false,
    val matchedCount: Int = 0,
    val hasResult: Boolean = false,
    val oldFormatSnapshot: Boolean = false,
    val fragments: List<String> = emptyList(),
    val rows: List<RuleEditorMatchRow> = emptyList(),
    val truncated: Boolean = false,
) {
    /** 是否命中。 */
    val hasMatch: Boolean
        get() = matchedCount > 0

    /** 选中的快照下标，未选择时返回 0。 */
    val selectedIndex: Int
        get() = snapshots.indexOfFirst { it.id == selectedSnapshotId }.coerceAtLeast(0)
}
