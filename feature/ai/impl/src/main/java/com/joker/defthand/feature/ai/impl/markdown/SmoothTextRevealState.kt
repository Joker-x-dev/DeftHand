package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.TextLayoutResult

/**
 * 文本块的显现标识，与源码偏移一致。
 *
 * @param sourceOffset 源码起始偏移
 * @author Joker.X
 */
@JvmInline
internal value class RevealBlockKey(val sourceOffset: Int) : Comparable<RevealBlockKey> {

    /**
     * 按源码顺序比较。
     *
     * @param other 另一个标识
     * @return 比较结果
     * @author Joker.X
     */
    override fun compareTo(other: RevealBlockKey): Int = sourceOffset.compareTo(other.sourceOffset)
}

/**
 * 单个文本块的显现状态。
 *
 * @param key 块标识
 * @param coordinator 所属协调器
 * @author Joker.X
 */
@Stable
internal class SmoothTextRevealState(
    val key: RevealBlockKey,
    private val coordinator: SmoothTextRevealCoordinator,
) {

    /** 绑定的绘制节点。 */
    private var node: SmoothTextRevealNode? = null

    /** 最近一次已排版文本。 */
    private var text: String? = null

    /** 最近一次排版结果。 */
    private var layoutResult: TextLayoutResult? = null

    /**
     * 记录一次文本排版。
     *
     * @param text 已排版文本
     * @param layoutResult 排版结果
     * @author Joker.X
     */
    fun onTextLayout(text: String, layoutResult: TextLayoutResult) {
        this.text = text
        this.layoutResult = layoutResult
        coordinator.updateLayout(key, node, text, layoutResult)
    }

    /**
     * 绑定绘制节点。
     *
     * @param node 绘制节点
     * @author Joker.X
     */
    internal fun attach(node: SmoothTextRevealNode) {
        this.node = node
        coordinator.attach(key, node, text, layoutResult)
    }

    /**
     * 解绑绘制节点。
     *
     * @param node 绘制节点
     * @author Joker.X
     */
    internal fun detach(node: SmoothTextRevealNode) {
        if (this.node === node) this.node = null
        coordinator.detach(key, node)
    }

    /**
     * 读取绘制快照。
     *
     * @return 绘制快照，未排版时为 null
     * @author Joker.X
     */
    internal fun drawSnapshot(): RevealDrawSnapshot? = coordinator.drawSnapshot(key)
}

/**
 * 记住一个文本块的显现状态。
 *
 * @param key 块标识
 * @param coordinator 所属协调器
 * @return 显现状态
 * @author Joker.X
 */
@Composable
internal fun rememberSmoothTextRevealState(
    key: RevealBlockKey,
    coordinator: SmoothTextRevealCoordinator,
): SmoothTextRevealState = remember(key, coordinator) {
    SmoothTextRevealState(key, coordinator)
}

/**
 * 让文本接入逐字显现。
 *
 * @param state 显现状态
 * @return 附加显现节点的修饰符
 * @author Joker.X
 */
internal fun Modifier.smoothTextReveal(state: SmoothTextRevealState): Modifier =
    this then SmoothTextRevealElement(state)

/**
 * 显现修饰符的节点元素。
 *
 * @param state 显现状态
 * @author Joker.X
 */
private data class SmoothTextRevealElement(
    val state: SmoothTextRevealState,
) : androidx.compose.ui.node.ModifierNodeElement<SmoothTextRevealNode>() {

    /**
     * 创建绘制节点。
     *
     * @return 绘制节点
     * @author Joker.X
     */
    override fun create(): SmoothTextRevealNode = SmoothTextRevealNode(state)

    /**
     * 更新绘制节点状态。
     *
     * @param node 绘制节点
     * @author Joker.X
     */
    override fun update(node: SmoothTextRevealNode) {
        node.updateState(state)
    }

    /**
     * 调试信息中的属性名。
     *
     * @author Joker.X
     */
    override fun androidx.compose.ui.platform.InspectorInfo.inspectableProperties() {
        name = "smoothTextReveal"
    }
}
