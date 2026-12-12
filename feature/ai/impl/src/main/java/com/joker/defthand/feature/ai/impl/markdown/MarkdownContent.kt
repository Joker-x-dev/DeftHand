package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import io.ratex.RaTeXRenderer
import kotlin.math.ceil
import kotlin.math.max
import io.github.suqi8.coui.kmp.basic.Text

/**
 * 绘制一份已解析的 Markdown 文档。
 *
 * @param document 已解析文档
 * @param style 渲染样式
 * @param modifier 修饰符
 * @param reveal 显现协调器，静态内容为 null
 * @param spokenText 正在朗读的句子，用于正文高亮
 * @author Joker.X
 */
@Composable
internal fun MarkdownContent(
    document: MarkdownDocument,
    style: MarkdownStyle,
    modifier: Modifier = Modifier,
    reveal: SmoothTextRevealCoordinator? = null,
    spokenText: String? = null,
) {
    val scope = remember(style, reveal, spokenText) { MarkdownRenderScope(style, reveal, spokenText) }
    MarkdownBlockColumn(blocks = document.blocks, scope = scope, compact = false, modifier = modifier)
}

/**
 * 一次渲染所需的上下文。
 *
 * @param style 渲染样式
 * @param reveal 显现协调器
 * @param spokenText 正在朗读的句子
 * @param inQuote 是否位于引用块内
 * @author Joker.X
 */
@Immutable
internal class MarkdownRenderScope(
    val style: MarkdownStyle,
    val reveal: SmoothTextRevealCoordinator?,
    val spokenText: String?,
    val inQuote: Boolean = false,
) {
    fun quoted() = MarkdownRenderScope(style.quoted(), reveal, spokenText, inQuote = true)
}

/** 嵌套列表的层级只影响标记字形，用组合本地值传递。 */
internal val LocalListDepth = compositionLocalOf { 0 }

/**
 * 按顺序绘制一组块。
 *
 * @param blocks 块列表
 * @param scope 渲染上下文
 * @param compact 是否使用紧凑间距
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun MarkdownBlockColumn(
    blocks: List<MarkdownBlock>,
    scope: MarkdownRenderScope,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Column(modifier) {
        blocks.forEachIndexed { index, block ->
            key(block.offset) {
                val previous = blocks.getOrNull(index - 1)
                val gap = if (compact) {
                    markdownCompactGap(previous, block, scope.style.tone)
                } else {
                    markdownBlockGap(previous, block, scope.style.tone)
                }
                if (gap.value > 0f) Spacer(Modifier.height(with(density) { gap.toDp() }))
                MarkdownBlockView(block, scope)
            }
        }
    }
}

/**
 * 按类型绘制单个块。
 *
 * @param block 块
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
internal fun MarkdownBlockView(block: MarkdownBlock, scope: MarkdownRenderScope) {
    when (block) {
        is MarkdownParagraph -> MarkdownText(block, scope.style.body, scope)
        is MarkdownHeading -> MarkdownText(
            block = block,
            style = scope.style.heading(block.level),
            scope = scope,
            modifier = Modifier.semanticsHeading(),
        )
        is MarkdownCode -> MarkdownCodeBlock(block, scope)
        is MarkdownMath -> MarkdownDisplayMathBlock(
            block = block,
            style = scope.style,
            inQuote = scope.inQuote,
            reveal = scope.reveal,
        )
        is MarkdownQuote -> MarkdownQuoteBlock(block, scope)
        is MarkdownAlert -> MarkdownAlertBlock(block, scope)
        is MarkdownList -> MarkdownListBlock(block, scope)
        is MarkdownTable -> MarkdownTableBlock(block, scope)
        is MarkdownTableCell -> MarkdownText(block, scope.style.table, scope)
        is MarkdownRule -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .height(SpaceDivider)
                .background(scope.style.ruleColor),
        )
    }
}

/**
 * 把目标像素换算为占位符使用的 sp 单位。
 *
 * Compose 的 [Placeholder] 以 [TextUnit] 描述尺寸，这里按当前 density 精确换算，
 * 避免四舍五入引入亚像素偏移。
 *
 * @param targetPx 目标像素值
 * @return 对应的 sp 值
 * @author Joker.X
 */
private fun Density.exactPlaceholderSp(targetPx: Int): TextUnit =
    (targetPx - 0.02f).coerceAtLeast(0.5f).toSp()

/**
 * 为段落构建行内公式的 [InlineTextContent] 映射。
 *
 * 每个公式规格经 RaTeX 预排版为 [io.ratex.DisplayList]，再由 [computeInlineMathBoxMetrics]
 * 依据宿主字体度量换算出占位框与绘制偏移。占位框是排版中的原子单元：文字不会在它内部换行，
 * 绘制也被裁剪在框内，因此公式不会出现「一半留在正文、一半另起一行」的错位。
 *
 * @param text 段落富文本，用于读取公式片段所属的文字样式颜色
 * @param specs 行内公式规格列表
 * @param textStyle 宿主文本样式
 * @param fallbackColor 文字样式未指定颜色时的回落墨色
 * @param maxInlineWidthDp 单行最大可用宽度；为空时按窗口宽度推算
 * @return 公式 id 到行内内容的映射
 * @author Joker.X
 */
@Composable
private fun rememberInlineMathContentMap(
    text: AnnotatedString,
    specs: List<InlineMathSpec>,
    textStyle: TextStyle,
    fallbackColor: androidx.compose.ui.graphics.Color,
    maxInlineWidthDp: Dp? = null,
): Map<String, InlineTextContent> {
    if (specs.isEmpty()) return emptyMap()
    val fontsReady = RaTeXFontRegistry.rememberFontsReady()
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    val baseColor = if (textStyle.color != androidx.compose.ui.graphics.Color.Unspecified) {
        textStyle.color
    } else {
        fallbackColor
    }
    val maxWidthPx = with(density) {
        when {
            maxInlineWidthDp != null -> maxInlineWidthDp.roundToPx()
            windowWidthPx > 0 -> (windowWidthPx - 56.dp.roundToPx()).coerceAtLeast(120.dp.roundToPx())
            else -> (360.dp - 56.dp).roundToPx().coerceAtLeast(120.dp.roundToPx())
        }
    }
    return remember(text, specs, textStyle.fontSize, baseColor, density, maxWidthPx, fontsReady) {
        val textFontSizePx = with(density) {
            if (textStyle.fontSize != TextUnit.Unspecified) textStyle.fontSize.toPx() else 16.sp.toPx()
        }
        val paint = android.text.TextPaint().apply {
            isAntiAlias = true
            textSize = textFontSizePx
        }
        val fm = paint.fontMetricsInt
        buildMap(specs.size) {
            for (spec in specs) {
                val displayList = spec.displayList ?: continue
                val metrics = computeInlineMathBoxMetrics(
                    displayListWidthEm = displayList.width,
                    displayListHeightEm = displayList.height,
                    displayListDepthEm = displayList.depth,
                    textFontSizePx = textFontSizePx,
                    fontAscentPx = fm.ascent,
                    fontDescentPx = fm.descent,
                    maxAvailableWidthPx = maxWidthPx,
                )
                val colored = displayList.bindDefaultColor(baseColor)
                val renderer = RaTeXRenderer(
                    colored,
                    metrics.mathFontSizePx,
                    RaTeXFontRegistry::resolveTypeface,
                )
                put(
                    spec.id,
                    InlineTextContent(
                        Placeholder(
                            width = density.exactPlaceholderSp(metrics.boxWidthPx),
                            height = density.exactPlaceholderSp(metrics.boxHeightPx),
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                        ),
                    ) {
                        val contentWidthDp = with(density) { metrics.contentWidthPx.toDp() }
                        val boxWidthDp = with(density) { metrics.boxWidthPx.toDp() }
                        val boxHeightDp = with(density) { metrics.boxHeightPx.toDp() }
                        if (metrics.scrollable) {
                            val scrollState = rememberScrollState()
                            Box(
                                modifier = Modifier
                                    .size(boxWidthDp, boxHeightDp)
                                    .clipToBounds()
                                    .horizontalScroll(scrollState),
                            ) {
                                Canvas(Modifier.size(contentWidthDp, boxHeightDp)) {
                                    drawInlineMath(renderer, metrics, boxHeightDp, fontsReady)
                                }
                            }
                        } else {
                            Canvas(
                                modifier = Modifier
                                    .size(boxWidthDp, boxHeightDp)
                                    // 裁剪到占位框，杜绝内容压到相邻行。
                                    .clipToBounds(),
                            ) {
                                drawInlineMath(renderer, metrics, boxHeightDp, fontsReady)
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * 把公式绘制到当前画布。
 *
 * @param renderer 公式绘制器
 * @param metrics 占位几何
 * @param boxHeightDp 占位框高度，用于可见性判断
 * @param fontsReady 字体是否已就绪
 * @author Joker.X
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInlineMath(
    renderer: RaTeXRenderer,
    metrics: InlineMathBoxMetrics,
    boxHeightDp: Dp,
    fontsReady: Boolean,
) {
    if (!fontsReady || boxHeightDp.value <= 0f) return
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        native.save()
        native.translate(metrics.drawLeftPx, metrics.drawTopPx)
        renderer.draw(native)
        native.restore()
    }
}
/**
 * 绘制一段文本块，必要时接入逐字显现、朗读高亮与行内公式。
 *
 * @param block 文本块
 * @param style 文字样式
 * @param scope 渲染上下文
 * @param modifier 修饰符
 * @param softWrap 是否自动换行
 * @author Joker.X
 */
@Composable
internal fun MarkdownText(
    block: MarkdownTextBlock,
    style: TextStyle,
    scope: MarkdownRenderScope,
    modifier: Modifier = Modifier,
    softWrap: Boolean = true,
) {
    val reveal = scope.reveal
    val highlightColor = AppColors.primary.copy(alpha = 0.14f)
    val text = remember(block.text, scope.spokenText, highlightColor) {
        highlightSpoken(block.text, scope.spokenText, highlightColor)
    }
    val inlineContent = rememberInlineMathContentMap(
        text = block.text,
        specs = block.inlineMath,
        textStyle = style,
        fallbackColor = scope.style.textColor,
    )
    // 空单元格没有可显现的文字，也不占用显现协调器的 key。
    if (reveal == null || text.isEmpty()) {
        // AppText 不承载 inlineContent 参数，保留 COUI Text。
        Text(
            text = text,
            style = style,
            softWrap = softWrap,
            inlineContent = inlineContent,
            modifier = modifier,
        )
        return
    }
    val revealState = rememberSmoothTextRevealState(block.revealKey, reveal)
    // 显现裁剪按字素边界逐帧变化，关闭像素对齐可避免裁剪边缘抖动。
    val animatedStyle = remember(style) { style.copy(textMotion = TextMotion.Animated) }
    // AppText 不承载 inlineContent 参数，保留 COUI Text。
    Text(
        text = text,
        style = animatedStyle,
        softWrap = softWrap,
        inlineContent = inlineContent,
        modifier = modifier.smoothTextReveal(revealState),
        onTextLayout = { layout -> revealState.onTextLayout(text.text, layout) },
    )
}

/**
 * 高亮正在朗读的句子。
 *
 * @param annotated 渲染用富文本
 * @param spokenText 正在朗读的句子
 * @param highlight 高亮底色
 * @return 带高亮底色的富文本
 * @author Joker.X
 */
private fun highlightSpoken(
    annotated: AnnotatedString,
    spokenText: String?,
    highlight: androidx.compose.ui.graphics.Color,
): AnnotatedString {
    val target = spokenText?.trim().orEmpty()
    if (target.isEmpty()) return annotated
    val start = annotated.text.indexOf(target)
    if (start < 0) return annotated
    return buildAnnotatedString {
        append(annotated)
        addStyle(SpanStyle(background = highlight), start, start + target.length)
    }
}

/**
 * 为标题添加语义标记。
 *
 * @return 附带标题语义的修饰符
 * @author Joker.X
 */
private fun Modifier.semanticsHeading(): Modifier = this.then(
    Modifier.semantics { heading() },
)