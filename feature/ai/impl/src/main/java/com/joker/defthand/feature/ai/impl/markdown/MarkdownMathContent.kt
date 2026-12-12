package com.joker.defthand.feature.ai.impl.markdown

import android.graphics.Canvas
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import io.ratex.DisplayList
import io.ratex.RaTeXRenderer

/**
 * 渲染块级数学公式。
 *
 * 使用 RaTeX 原生渲染器通过 Compose Canvas 绘制矢量公式；
 * 解析失败或引擎不可用时退回显示原始 LaTeX 源码，确保公式内容不丢失且始终可复制。
 *
 * 来源：参考 Eta 仓库 aaec952 feat(markdown) 提交。
 *
 * @author Joker.X
 */
@Composable
internal fun MarkdownDisplayMathBlock(
    block: MarkdownMath,
    style: MarkdownStyle,
    inQuote: Boolean,
    reveal: SmoothTextRevealCoordinator?,
    modifier: Modifier = Modifier,
) {
    val displayList = block.displayList
    if (displayList == null) {
        // 解析失败保留完整 LaTeX 原文，不丢字符，支持划词复制。
        val fallbackText = remember(block.rawSource) { AnnotatedString(block.rawSource) }
        AppText(text = fallbackText, style = style.code.copy(color = style.secondaryColor), softWrap = false)
        return
    }

    val fontsReady = RaTeXFontRegistry.rememberFontsReady()
    val density = LocalDensity.current
    val fontSizeSp = if (inQuote) 16.25f else 17f
    val fontSizePx = with(density) { fontSizeSp.dp.toPx() }
    val inkColor = style.body.color

    val renderer = remember(displayList, fontSizePx, inkColor) {
        RaTeXRenderer(
            displayList.bindDefaultColor(inkColor),
            fontSizePx,
            RaTeXFontRegistry::resolveTypeface,
        )
    }

    val formulaWidthPx = remember(renderer) { (renderer.widthPx + 16f).toInt() }
    val formulaHeightPx = remember(renderer) { (renderer.totalHeightPx + 8f).toInt() }

    if (!fontsReady || renderer.widthPx <= 0f) {
        // 字体未就绪或公式无法渲染时显示原文
        AppText(
            text = remember(block.rawSource) { AnnotatedString(block.rawSource) },
            style = style.code.copy(color = style.secondaryColor),
            softWrap = false,
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            ComposeCanvas(
                modifier = Modifier
                    .width(with(density) { formulaWidthPx.toDp() })
                    .height(with(density) { formulaHeightPx.toDp() }),
            ) {
                val nativeCanvas = drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.save()
                    // 偏移到公式绘制原点（左上角有 padding）
                    native.translate(8f, 4f)
                    renderer.draw(native)
                    native.restore()
                }
            }
        }
    }
}

/**
 * 计算行内公式在宿主文本行中的占位宽度（px）。
 *
 * @param displayListWidthEm 公式宽度（Em）
 * @param textFontSizePx 文本字体大小（px）
 * @param maxAvailableWidthPx 可用最大宽度（px）
 * @return 占位宽度（px），超过可用宽度时截断
 * @author Joker.X
 */
internal fun calcInlineMathWidthPx(
    displayListWidthEm: Double,
    textFontSizePx: Float,
    maxAvailableWidthPx: Int,
): Int {
    val formulaWidthPx = (displayListWidthEm * textFontSizePx).toFloat()
    return formulaWidthPx.coerceAtMost(maxAvailableWidthPx.toFloat()).toInt().coerceAtLeast(1)
}
