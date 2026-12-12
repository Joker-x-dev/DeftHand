package com.joker.defthand.feature.rule.api.snapshot

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.core.accessibility.compatChecked
import com.joker.defthand.core.accessibility.getVid

/** 快照采集的最大层级。 */
private const val SNAPSHOT_CAPTURE_MAX_DEPTH = SNAPSHOT_MAX_DEPTH

/** 单次采集的最大节点数。 */
private const val SNAPSHOT_CAPTURE_MAX_NODES = 400

/**
 * 把当前页面节点树采集为可离线查询的快照。
 *
 * 与快照审查页展示的文本快照不同，这里保留选择器可寻址的全部属性，并保存**完整**的资源 ID
 * （形如 `包名:id/名称`）：`vid` 需要从完整 ID 中截出短名，截断后无法再还原。
 *
 * 采集有层级与数量上限，避免超大页面递归过深；结构化属性（子节点数量、下标、层级）由树结构推导，
 * 不写入快照，避免与推导结果不一致。
 *
 * @param root 起始节点
 * @param maxDepth 最大展开层级
 * @param maxNodes 最大节点数量
 * @return 快照根节点
 * @author Joker.X
 */
fun expandNodeSnapshot(
    root: AccessibilityNodeInfo,
    maxDepth: Int = SNAPSHOT_CAPTURE_MAX_DEPTH,
    maxNodes: Int = SNAPSHOT_CAPTURE_MAX_NODES,
): NodeSnapshot {
    val counter = NodeCounter()
    val bounds = Rect()
    // 根节点一定会被采集（层级与数量都从 0 开始），因此这里可以直接断言非空
    return checkNotNull(collectNodeSnapshot(root, 0, maxDepth, maxNodes, counter, bounds)) {
        "快照采集必须包含根节点，请传入正的节点上限"
    }
}

/**
 * 递归采集节点及其子节点。
 *
 * @param node 当前节点
 * @param depth 当前层级
 * @param maxDepth 最大层级
 * @param maxNodes 最大数量
 * @param counter 已采集数量计数
 * @param bounds 复用的范围矩形
 * @return 采集出的节点，超出上限时返回 null
 * @author Joker.X
 */
private fun collectNodeSnapshot(
    node: AccessibilityNodeInfo,
    depth: Int,
    maxDepth: Int,
    maxNodes: Int,
    counter: NodeCounter,
    bounds: Rect,
): NodeSnapshot? {
    if (depth > maxDepth || counter.value >= maxNodes) return null
    counter.value++
    val children = if (depth == maxDepth) {
        emptyList()
    } else {
        buildList {
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                val snapshot = collectNodeSnapshot(child, depth + 1, maxDepth, maxNodes, counter, bounds) ?: break
                add(snapshot)
            }
        }
    }
    return NodeSnapshot(
        name = node.className?.toString(),
        attributes = node.readSnapshotAttributes(bounds),
        children = children,
    )
}

/**
 * 采集数量计数。
 *
 * 递归过程中需要共享同一个计数，用可变容器承载而不是返回计数，避免每个分支各自计数。
 *
 * @author Joker.X
 */
private class NodeCounter {
    /** 已采集节点数量。 */
    var value: Int = 0
}

/**
 * 读取节点的可寻址属性。
 *
 * 属性名与无障碍匹配使用的一套保持一致；布尔与数值统一转成字符串保存，读取时再还原类型。
 *
 * @param bounds 复用的范围矩形
 * @return 属性映射
 * @author Joker.X
 */
private fun AccessibilityNodeInfo.readSnapshotAttributes(bounds: Rect): Map<String, String> = buildMap {
    viewIdResourceName?.let { id -> put("id", id) }
    // vid 只在资源 ID 形如 `包名:id/名称` 时存在，与运行时匹配的判定一致
    getVid()?.toString()?.let { vid -> put("vid", vid) }
    text?.toString()?.takeIf { it.isNotEmpty() }?.let { value -> put("text", value) }
    contentDescription?.toString()?.takeIf { it.isNotEmpty() }?.let { value -> put("desc", value) }
    put("clickable", isClickable.toString())
    put("focusable", isFocusable.toString())
    put("checkable", isCheckable.toString())
    // checked 在 Android 16 起是三态，必须走与运行时匹配同一个兼容入口；
    // 未确定状态不写入属性，使 [checked=null] 的判定与真实运行一致。
    compatChecked?.let { checked -> put("checked", checked.toString()) }
    put("editable", isEditable.toString())
    put("longClickable", isLongClickable.toString())
    put("visibleToUser", isVisibleToUser.toString())
    getBoundsInScreen(bounds)
    put("left", bounds.left.toString())
    put("top", bounds.top.toString())
    put("right", bounds.right.toString())
    put("bottom", bounds.bottom.toString())
    put("width", bounds.width().toString())
    put("height", bounds.height().toString())
}
