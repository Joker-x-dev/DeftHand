package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 逐字显现的绘制节点。
 *
 * 绘制时按字素剪辑已显现的文字，最后一个字素以透明度过渡；只有可见高度跨入新行时才重新测量。
 *
 * @param state 显现状态
 * @author Joker.X
 */
internal class SmoothTextRevealNode(
    private var state: SmoothTextRevealState,
) : Modifier.Node(), DrawModifierNode, LayoutModifierNode {

    /** 半透明字素使用的图层画笔。 */
    private val alphaPaint = Paint()

    /** 路径缓存对应的排版结果。 */
    private var cachedLayoutResult: TextLayoutResult? = null

    /** 路径缓存对应的已显现字素数。 */
    private var cachedFullCount = -1

    /** 已显现文字的累计路径。 */
    private var cachedFullPath: Path? = null

    /** 下一个字素的路径。 */
    private var cachedNextPath: Path? = null

    /** 上一次测量得到的可见高度。 */
    private var cachedVisibleHeight = -1

    /**
     * 挂载时绑定状态。
     *
     * @author Joker.X
     */
    override fun onAttach() {
        state.attach(this)
        onRevealDataChanged()
    }

    /**
     * 解绑时清理缓存。
     *
     * @author Joker.X
     */
    override fun onDetach() {
        state.detach(this)
        clearPathCache()
        cachedVisibleHeight = -1
    }

    /**
     * 切换显现状态。
     *
     * @param next 新状态
     * @author Joker.X
     */
    fun updateState(next: SmoothTextRevealState) {
        if (state === next) return
        if (isAttached) state.detach(this)
        state = next
        clearPathCache()
        cachedVisibleHeight = -1
        if (isAttached) state.attach(this)
    }

    /**
     * 显现数据变化时刷新绘制与测量。
     *
     * @author Joker.X
     */
    fun onRevealDataChanged() {
        val visibleHeight = state.visibleHeightPx()
        if (visibleHeight != cachedVisibleHeight) {
            cachedVisibleHeight = visibleHeight
            if (isAttached) invalidateMeasurement()
        }
        if (isAttached) invalidateDraw()
    }

    /**
     * 按可见高度测量，未显现的行不占高度。
     *
     * @param measurable 子节点
     * @param constraints 约束
     * @return 测量结果
     * @author Joker.X
     */
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val visibleHeight = state.visibleHeightPx().coerceAtMost(placeable.height)
        cachedVisibleHeight = visibleHeight
        val measuredHeight = visibleHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(placeable.width, measuredHeight) {
            placeable.place(0, 0)
        }
    }

    /**
     * 按字素剪辑绘制内容。
     *
     * @author Joker.X
     */
    override fun ContentDrawScope.draw() {
        val snapshot = state.drawSnapshot() ?: return
        val contentScope = this
        val targetCount = snapshot.boundaries.lastIndex
        if (targetCount <= 0 || snapshot.progress >= targetCount) {
            drawContent()
            return
        }

        val fullCount = floor(snapshot.progress).toInt().coerceIn(0, targetCount)
        ensurePaths(snapshot, fullCount)
        cachedFullPath?.let { path ->
            clipPath(path) { contentScope.drawContent() }
        }

        val partialAlpha = (snapshot.progress - fullCount).coerceIn(0f, 1f)
        if (partialAlpha > 0f) {
            cachedNextPath?.let { path ->
                clipPath(path) {
                    alphaPaint.alpha = partialAlpha
                    drawContext.canvas.saveLayer(
                        Rect(Offset.Zero, size),
                        alphaPaint,
                    )
                    try {
                        contentScope.drawContent()
                    } finally {
                        drawContext.canvas.restore()
                    }
                }
            }
        }
    }

    /**
     * 维护已显现路径与前一个字素路径。
     *
     * @param snapshot 绘制快照
     * @param fullCount 已完整显现的字素数
     * @author Joker.X
     */
    private fun ensurePaths(snapshot: RevealDrawSnapshot, fullCount: Int) {
        val sameLayout = cachedLayoutResult === snapshot.layoutResult
        if (sameLayout && cachedFullCount == fullCount) return

        if (sameLayout && fullCount == cachedFullCount + 1) {
            val completedPath = cachedNextPath
            if (completedPath != null) {
                val accumulatedPath = cachedFullPath ?: Path()
                accumulatedPath.addPath(completedPath)
                cachedFullPath = accumulatedPath
            }
            cachedFullCount = fullCount
            cachedNextPath = nextGraphemePath(snapshot, fullCount)
            return
        }

        cachedLayoutResult = snapshot.layoutResult
        cachedFullCount = fullCount
        val textLength = snapshot.layoutResult.layoutInput.text.length
        val fullEnd = snapshot.boundaries[fullCount].coerceIn(0, textLength)
        cachedFullPath = if (fullEnd > 0) {
            snapshot.layoutResult.getPathForRange(0, fullEnd)
        } else {
            null
        }
        cachedNextPath = nextGraphemePath(snapshot, fullCount)
    }

    /**
     * 读取下一个待显现字素的路径。
     *
     * @param snapshot 绘制快照
     * @param fullCount 已完整显现的字素数
     * @return 字素路径，无内容时为 null
     * @author Joker.X
     */
    private fun nextGraphemePath(
        snapshot: RevealDrawSnapshot,
        fullCount: Int,
    ): Path? {
        val textLength = snapshot.layoutResult.layoutInput.text.length
        val start = snapshot.boundaries.getOrNull(fullCount)?.coerceIn(0, textLength)
            ?: return null
        val end = snapshot.boundaries.getOrNull(fullCount + 1)?.coerceIn(start, textLength)
            ?: return null
        return if (end > start) {
            snapshot.layoutResult.getPathForRange(start, end)
        } else {
            null
        }
    }

    /**
     * 清空路径缓存。
     *
     * @author Joker.X
     */
    private fun clearPathCache() {
        cachedLayoutResult = null
        cachedFullCount = -1
        cachedFullPath = null
        cachedNextPath = null
    }
}

/**
 * 单块的可绘制显现快照。
 *
 * @param record 显现记录
 * @author Joker.X
 */
internal class RevealDrawSnapshot(
    private val record: RevealRecord,
) {

    /** 排版结果。 */
    val layoutResult: TextLayoutResult
        get() = checkNotNull(record.layoutResult)

    /** 字素边界数组。 */
    val boundaries: IntArray
        get() = record.boundaries

    /** 已显现的字素数，含小数部分。 */
    val progress: Float
        get() = record.progress
}

/**
 * 单个文本块的显现记录。
 *
 * @param key 块标识
 * @author Joker.X
 */
internal class RevealRecord(
    val key: RevealBlockKey,
) {

    /** 供绘制节点读取的快照。 */
    val drawSnapshot = RevealDrawSnapshot(this)

    /** 绑定的绘制节点。 */
    var node: SmoothTextRevealNode? = null

    /** 已排版文本。 */
    var text: String = ""

    /** 排版结果。 */
    var layoutResult: TextLayoutResult? = null

    /** 字素边界。 */
    var boundaries: IntArray = intArrayOf(0)

    /** 已显现的字素数。 */
    var progress: Float = 0f

    /** 目标字素数。 */
    var targetCount: Float = 0f
}

/**
 * 计算当前已显现内容占用的像素高度。
 *
 * @return 可见高度，未排版时为 0
 * @author Joker.X
 */
private fun SmoothTextRevealState.visibleHeightPx(): Int {
    val snapshot = drawSnapshot() ?: return 0
    val layoutResult = snapshot.layoutResult
    val targetCount = snapshot.boundaries.lastIndex
    if (targetCount <= 0 || snapshot.progress >= targetCount) {
        return layoutResult.size.height
    }

    val visibleCount = ceil(snapshot.progress).toInt().coerceIn(0, targetCount)
    if (visibleCount == 0) return 0
    val textLength = layoutResult.layoutInput.text.length
    val visibleEnd = snapshot.boundaries[visibleCount].coerceIn(0, textLength)
    if (visibleEnd == 0 || layoutResult.lineCount == 0) return 0
    val line = layoutResult.getLineForOffset((visibleEnd - 1).coerceAtMost(textLength - 1))
    return ceil(layoutResult.getLineBottom(line)).toInt()
        .coerceIn(0, layoutResult.size.height)
}
