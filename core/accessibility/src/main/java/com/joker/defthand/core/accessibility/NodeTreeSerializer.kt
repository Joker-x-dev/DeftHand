package com.joker.defthand.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 节点树中的单个节点。
 *
 * 节点检查页与快照审查共用同一份展开结果，保证两处看到的节点属性完全一致。
 *
 * @param depth 节点层级，从 0 开始
 * @param className 节点类名
 * @param text 节点文本
 * @param contentDescription 节点内容描述
 * @param viewId 节点资源 ID 名称
 * @param bounds 节点屏幕范围
 * @param clickable 节点是否可点击
 * @author Joker.X
 */
data class NodeTreeEntry(
    val depth: Int,
    val className: String,
    val text: String?,
    val contentDescription: String?,
    val viewId: String?,
    val bounds: String,
    val clickable: Boolean,
)

/**
 * 展开节点树。
 *
 * 采集有层级与数量上限，避免超大页面在 UI 线程递归过深。
 *
 * @param root 起始节点
 * @param maxDepth 最大展开层级
 * @param maxNodes 最大节点数量
 * @return 按前序遍历展开的节点列表
 * @author Joker.X
 */
fun expandNodeTree(
    root: AccessibilityNodeInfo,
    maxDepth: Int = NODE_TREE_MAX_DEPTH,
    maxNodes: Int = NODE_TREE_MAX_NODES,
): List<NodeTreeEntry> {
    val result = ArrayList<NodeTreeEntry>()
    val bounds = android.graphics.Rect()
    collectNodeTree(root, 0, maxDepth, maxNodes, bounds, result)
    return result
}

/**
 * 读取指定无障碍服务当前活动窗口的节点树。
 *
 * @param service 无障碍服务实例，为空时返回空列表
 * @return 节点列表
 * @author Joker.X
 */
fun AccessibilityService.expandActiveWindowTree(): List<NodeTreeEntry> {
    val root = rootInActiveWindow ?: return emptyList()
    return expandNodeTree(root)
}

/**
 * 把节点树序列化为带缩进的文本，用于快照存档与展示。
 *
 * @return 每行一个节点，层级以两个空格表示
 * @author Joker.X
 */
fun List<NodeTreeEntry>.toNodeTreeText(): String = joinToString("\n") { entry ->
    buildString {
        repeat(entry.depth) { append("  ") }
        append(entry.className.ifBlank { "-" })
        entry.viewId?.let { append(" #").append(it) }
        entry.text?.let { append(" text=\"").append(it).append('"') }
        entry.contentDescription?.let { append(" desc=\"").append(it).append('"') }
        if (entry.clickable) append(" [clickable]")
        append(" ").append(entry.bounds)
    }
}

/**
 * 递归采集节点。
 *
 * @param node 当前节点
 * @param depth 当前层级
 * @param maxDepth 最大层级
 * @param maxNodes 最大数量
 * @param bounds 复用的范围矩形
 * @param out 结果集合
 * @author Joker.X
 */
private fun collectNodeTree(
    node: AccessibilityNodeInfo,
    depth: Int,
    maxDepth: Int,
    maxNodes: Int,
    bounds: android.graphics.Rect,
    out: MutableList<NodeTreeEntry>,
) {
    if (depth > maxDepth || out.size >= maxNodes) return
    node.getBoundsInScreen(bounds)
    out.add(
        NodeTreeEntry(
            depth = depth,
            className = node.className?.toString().orEmpty(),
            text = node.text?.toString()?.takeIf { it.isNotBlank() },
            contentDescription = node.contentDescription?.toString()?.takeIf { it.isNotBlank() },
            viewId = node.viewIdResourceName?.substringAfterLast('/')?.takeIf { it.isNotBlank() },
            bounds = bounds.toShortString(),
            clickable = node.isClickable,
        ),
    )
    for (index in 0 until node.childCount) {
        collectNodeTree(node.getChild(index) ?: continue, depth + 1, maxDepth, maxNodes, bounds, out)
    }
}

/** 节点树最大展开层级。 */
private const val NODE_TREE_MAX_DEPTH = 24

/** 单次采集的最大节点数量。 */
private const val NODE_TREE_MAX_NODES = 400
