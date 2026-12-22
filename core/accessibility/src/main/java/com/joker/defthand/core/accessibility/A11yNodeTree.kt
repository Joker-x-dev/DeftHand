package com.joker.defthand.core.accessibility

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 无障碍节点树遍历扩展。
 *
 * 提供节点自身及祖先链、广度优先遍历能力，供系统设置页面识别与配对码读取复用。
 *
 * @author Joker.X
 */

/**
 * 从当前节点向上收集自身与祖先节点。
 *
 * @param maxUp 最多向上查找的祖先层数
 * @return 自身与祖先节点序列
 * @author Joker.X
 */
fun AccessibilityNodeInfo.selfAndAncestors(maxUp: Int = 32): Sequence<AccessibilityNodeInfo> =
    generateSequence(this) { it.parent }.take(maxUp.coerceAtLeast(0) + 1)

/**
 * 从当前节点向上收集祖先节点，不包含自身。
 *
 * @param maxUp 最多向上查找的祖先层数
 * @return 祖先节点序列
 * @author Joker.X
 */
fun AccessibilityNodeInfo.ancestors(maxUp: Int = 32): Sequence<AccessibilityNodeInfo> =
    generateSequence(parent) { it.parent }.take(maxUp.coerceAtLeast(0))

/**
 * 从当前节点开始广度优先遍历子树。
 *
 * @param maxNodes 最多访问的节点数
 * @return 节点序列
 * @author Joker.X
 */
fun AccessibilityNodeInfo.breadthFirst(maxNodes: Int = 400): Sequence<AccessibilityNodeInfo> = sequence {
    if (maxNodes <= 0) return@sequence
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.addLast(this@breadthFirst)
    var visited = 0
    while (queue.isNotEmpty() && visited < maxNodes) {
        val node = queue.removeFirst()
        visited++
        yield(node)
        val childCount = runCatching { node.childCount }.getOrDefault(0)
        for (index in 0 until childCount) {
            val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
            queue.addLast(child)
        }
    }
}