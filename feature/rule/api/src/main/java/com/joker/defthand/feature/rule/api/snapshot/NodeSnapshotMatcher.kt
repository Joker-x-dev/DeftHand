package com.joker.defthand.feature.rule.api.snapshot

import com.joker.defthand.feature.rule.api.selector.MatchOptions
import com.joker.defthand.feature.rule.api.selector.Selector
import com.joker.defthand.feature.rule.api.selector.SelectorParseResult
import com.joker.defthand.feature.rule.api.selector.SourceRange

/**
 * 快照试匹配结果。
 *
 * @param nodeCount 快照节点总数
 * @param matchedNodes 命中的目标节点，页面据此在节点树上高亮
 * @param matchedRanges 命中单元在选择器文本中的字符区间，页面据此高亮选择器片段
 * @param selectorInvalid 选择器是否非法；为 true 时命中必然为空
 * @author Joker.X
 */
data class SnapshotMatchResult(
    val nodeCount: Int,
    val matchedNodes: List<NodeSnapshot>,
    val matchedRanges: List<SourceRange>,
    val selectorInvalid: Boolean = false,
) {
    /** 是否命中。 */
    val hasMatch: Boolean
        get() = matchedNodes.isNotEmpty()
}

/**
 * 快照试匹配。
 *
 * 编辑选择器时最需要的是「这条选择器到底能不能选中我想要的节点」。快照保存了选择器可寻址的全部属性，
 * 因此可以在没有无障碍服务的情况下用同一套引擎重新匹配，判定结果与真实运行时一致。
 *
 * 匹配范围包含根节点自身：`querySelectorAllWithTrace` 只搜索后代，而选择器同样可能命中根节点。
 *
 * @author Joker.X
 */
object NodeSnapshotMatcher {

    /**
     * 用选择器在快照中试匹配。
     *
     * @param root 快照根节点
     * @param selectorText 选择器文本
     * @return 试匹配结果
     * @author Joker.X
     */
    fun match(root: NodeSnapshot, selectorText: String): SnapshotMatchResult {
        val nodeCount = root.flatten().size
        if (selectorText.isBlank()) {
            return SnapshotMatchResult(nodeCount = nodeCount, matchedNodes = emptyList(), matchedRanges = emptyList())
        }
        val selector = when (val result = Selector.parse(selectorText)) {
            is SelectorParseResult.Success -> result.value

            is SelectorParseResult.Failure -> return SnapshotMatchResult(
                nodeCount = nodeCount,
                matchedNodes = emptyList(),
                matchedRanges = emptyList(),
                selectorInvalid = true,
            )
        }
        // 离线场景没有无障碍服务，快速查询不可用，必须关闭
        val options = MatchOptions(fastQuery = false)
        val matches = buildList {
            selector.matchWithTrace(root, NodeSnapshotAdapter, options)?.let { add(it) }
            addAll(NodeSnapshotAdapter.querySelectorAllWithTrace(root, selector, options))
        }
        // 根节点可能同时被自身匹配与后代查询命中，按节点身份去重
        val matchedNodes = matches.map { it.target }.distinctBy { System.identityHashCode(it) }
        val matchedRanges = matches
            .flatMap { match -> match.units.mapNotNull { unit -> unit.range } }
            .distinct()
        return SnapshotMatchResult(
            nodeCount = nodeCount,
            matchedNodes = matchedNodes,
            matchedRanges = matchedRanges,
        )
    }
}
