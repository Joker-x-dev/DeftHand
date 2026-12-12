package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.Immutable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 行内公式在宿主文本行中的占位几何。
 *
 * 所有尺寸都是像素，直接来自宿主字体度量与公式显示列表，因此在组合之外也可以精确复现与断言。
 *
 * @param boxWidthPx 占位框宽度
 * @param boxHeightPx 占位框高度
 * @param contentWidthPx 公式实际内容宽度（可大于占位框宽度，仅在 [scrollable] 时成立）
 * @param contentHeightPx 公式实际内容高度（基线上高度 + 基线下深度）
 * @param mathFontSizePx 绘制公式使用的字号
 * @param drawLeftPx 内容相对占位框左边的绘制偏移
 * @param drawTopPx 内容相对占位框顶部的绘制偏移
 * @param scrollable 内容是否超出占位框并需要在框内横向滚动
 * @author Joker.X
 */
@Immutable
internal data class InlineMathBoxMetrics(
    val boxWidthPx: Int,
    val boxHeightPx: Int,
    val contentWidthPx: Int,
    val contentHeightPx: Float,
    val mathFontSizePx: Float,
    val drawLeftPx: Float,
    val drawTopPx: Float,
    val scrollable: Boolean,
) {

    /**
     * 内容在占位框内是否完整可见。
     *
     * 只有完整可见时才允许直接绘制，否则必须裁剪或滚动，避免内容压到相邻行。
     *
     * @return 内容落在占位框内时为 true
     * @author Joker.X
     */
    val fitsInBox: Boolean
        get() = !scrollable &&
            drawLeftPx >= 0f &&
            drawTopPx >= 0f &&
            drawLeftPx + contentWidthPx <= boxWidthPx + 0.5f &&
            drawTopPx + contentHeightPx <= boxHeightPx + 0.5f
}

/** 行内公式相对正文字号的缩放比例。 */
internal const val INLINE_MATH_FONT_SCALE = 1.06f

/** 行内公式左右各留出的呼吸间距，单位为 em。 */
internal const val INLINE_MATH_PADDING_EM = 0.04f

/** 允许缩放到的最小比例；低于该比例改用框内横向滚动。 */
internal const val MIN_INLINE_FIT_SCALE = 0.78f

/** 超出可用宽度且无法缩放时的绘制比例。 */
internal const val OVERFLOW_INLINE_FONT_SCALE = 0.92f

/**
 * 计算行内公式的占位框与绘制偏移。
 *
 * 占位框围绕宿主字体的文本中线 `(ascent + descent) / 2` 对称包裹公式的基线上高度与基线下深度；
 * 反推出的 [InlineMathBoxMetrics.drawTopPx] 保证公式数学基线与正文基线重合，且内容整体落在框内。
 * 宽度不足以容纳公式时先等比缩小字号；缩到 [MIN_INLINE_FIT_SCALE] 以下才改为框内横向滚动，
 * 避免公式把整行挤断、或只留一部分在正文里。
 *
 * @param displayListWidthEm 公式宽度，单位为 em
 * @param displayListHeightEm 公式基线以上高度，单位为 em
 * @param displayListDepthEm 公式基线以下深度，单位为 em
 * @param textFontSizePx 宿主正文字号
 * @param fontAscentPx 宿主字体 ascent（负数）
 * @param fontDescentPx 宿主字体 descent（正数）
 * @param maxAvailableWidthPx 当前行可用的最大宽度
 * @return 占位几何
 * @author Joker.X
 */
internal fun computeInlineMathBoxMetrics(
    displayListWidthEm: Double,
    displayListHeightEm: Double,
    displayListDepthEm: Double,
    textFontSizePx: Float,
    fontAscentPx: Int,
    fontDescentPx: Int,
    maxAvailableWidthPx: Int,
): InlineMathBoxMetrics {
    val safeTextFontPx = textFontSizePx.coerceAtLeast(1f)
    val paddingPx = INLINE_MATH_PADDING_EM * safeTextFontPx
    val horizontalPadPx = 2f * paddingPx
    val baseMathFontSizePx = safeTextFontPx * INLINE_MATH_FONT_SCALE
    val naturalWidthPx = (displayListWidthEm * baseMathFontSizePx).toFloat().coerceAtLeast(0f)
    val safeMaxWidthPx = maxAvailableWidthPx.coerceAtLeast(ceil(horizontalPadPx + 8f).toInt())

    val mathFontSizePx: Float
    val scrollable: Boolean
    val contentWidthPx: Int
    val boxWidthPx: Int
    if (naturalWidthPx + horizontalPadPx <= safeMaxWidthPx) {
        mathFontSizePx = baseMathFontSizePx
        scrollable = false
        contentWidthPx = ceil(naturalWidthPx).toInt().coerceAtLeast(1)
        boxWidthPx = ceil(naturalWidthPx + horizontalPadPx).toInt().coerceAtLeast(1)
    } else {
        val fitScale = ((safeMaxWidthPx - horizontalPadPx).coerceAtLeast(1f) / naturalWidthPx)
            .coerceAtLeast(0f)
        if (fitScale >= MIN_INLINE_FIT_SCALE) {
            // 略微超宽：等比缩小到正好放进一行，不开启内部滚动。
            mathFontSizePx = baseMathFontSizePx * fitScale
            scrollable = false
            contentWidthPx = ceil(displayListWidthEm * mathFontSizePx).toInt().coerceAtLeast(1)
            boxWidthPx = ceil(contentWidthPx + horizontalPadPx).toInt()
                .coerceIn(1, safeMaxWidthPx)
        } else {
            // 远超一行：锁定最大占位宽度并在框内横向滚动，避免把整行挤断。
            mathFontSizePx = baseMathFontSizePx * OVERFLOW_INLINE_FONT_SCALE
            scrollable = true
            contentWidthPx = ceil(displayListWidthEm * mathFontSizePx).toInt()
                .coerceAtLeast(safeMaxWidthPx)
            boxWidthPx = safeMaxWidthPx
        }
    }

    val bleedPx = 1f
    val heightAbovePx = (displayListHeightEm * mathFontSizePx).toFloat() + bleedPx
    val depthBelowPx = (displayListDepthEm * mathFontSizePx).toFloat() + bleedPx
    val textCenterPx = (fontAscentPx + fontDescentPx) / 2f
    val halfSpanPx = max(heightAbovePx + textCenterPx, depthBelowPx - textCenterPx)
        .coerceAtLeast(1f)
    val boxHeightPx = ceil(2f * halfSpanPx).toInt() + 2
    val topFromBaselinePx = (fontAscentPx + fontDescentPx - boxHeightPx) / 2
    val rawDrawTopPx = -topFromBaselinePx.toFloat() - heightAbovePx
    // 兜底：任何极端度量下都让内容完整落在框内，绝不画到相邻行。
    val contentHeightPx = heightAbovePx + depthBelowPx
    val maxDrawTopPx = (boxHeightPx - contentHeightPx).coerceAtLeast(0f)
    val drawTopPx = min(max(rawDrawTopPx, 0f), maxDrawTopPx)

    return InlineMathBoxMetrics(
        boxWidthPx = boxWidthPx,
        boxHeightPx = boxHeightPx,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        mathFontSizePx = mathFontSizePx,
        drawLeftPx = paddingPx,
        drawTopPx = drawTopPx,
        scrollable = scrollable,
    )
}
