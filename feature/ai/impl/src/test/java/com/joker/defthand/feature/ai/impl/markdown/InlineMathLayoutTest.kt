package com.joker.defthand.feature.ai.impl.markdown

import io.ratex.DisplayItem
import io.ratex.DisplayList
import io.ratex.RaTeXColor
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 行内公式几何与整体性测试。
 *
 * 覆盖「外层括号 + 分数 + 上标」这类会把占位框撑高的公式：断言占位框完整包住绘制内容、
 * 内容不越界，并且解析后只产生一个覆盖整段公式的规格。
 *
 * @author Joker.X
 */
class InlineMathLayoutTest {

    /** 16sp 正文在 mdpi 下的字号像素值。 */
    private val textFontSizePx = 16f

    /** 典型中文字体的 ascent。 */
    private val ascentPx = -42

    /** 典型中文字体的 descent。 */
    private val descentPx = 11

    /** 构造指定度量与内容条数的显示列表。 */
    private fun displayList(
        widthEm: Double,
        heightEm: Double,
        depthEm: Double,
        itemCount: Int = 1,
    ): DisplayList = DisplayList(
        width = widthEm,
        height = heightEm,
        depth = depthEm,
        items = List(itemCount) { index ->
            DisplayItem.Line(
                x = 0.0,
                y = index * 0.1,
                width = 0.5,
                thickness = 0.05,
                color = RaTeXColor.Black,
            )
        },
    )

    /** 按默认宿主字体度量计算占位几何。 */
    private fun metrics(
        widthEm: Double = 2.4,
        heightEm: Double = 1.2,
        depthEm: Double = 0.4,
        maxWidthPx: Int = 720,
    ): InlineMathBoxMetrics = computeInlineMathBoxMetrics(
        displayListWidthEm = widthEm,
        displayListHeightEm = heightEm,
        displayListDepthEm = depthEm,
        textFontSizePx = textFontSizePx,
        fontAscentPx = ascentPx,
        fontDescentPx = descentPx,
        maxAvailableWidthPx = maxWidthPx,
    )

    /** 分数叠上标这类高公式：内容必须完整落在占位框内。 */
    @Test
    fun fractionWithSuperscriptFitsInsideBox() {
        // (rac{b}{2a})^2 的典型度量：宽 2.6em、基线上 1.4em、基线下 0.5em。
        val m = metrics(widthEm = 2.6, heightEm = 1.4, depthEm = 0.5)
        assertTrue(m.boxWidthPx > 0, "占位宽度必须为正，否则换行点会落在公式内部")
        assertTrue(m.boxHeightPx > 0, "占位高度必须为正")
        assertTrue(m.drawTopPx >= 0f, "绘制顶部偏移不能为负，否则内容会压到上一行：" + m.drawTopPx)
        assertTrue(m.drawLeftPx >= 0f, "绘制左侧偏移不能为负")
        assertTrue(
            m.drawTopPx + m.contentHeightPx <= m.boxHeightPx + 0.5f,
            "内容高度必须落在占位框内：drawTop=" + m.drawTopPx +
                " contentH=" + m.contentHeightPx + " boxH=" + m.boxHeightPx,
        )
        assertTrue(
            m.drawLeftPx + m.contentWidthPx <= m.boxWidthPx + 0.5f,
            "内容宽度必须落在占位框内",
        )
        assertFalse(m.scrollable, "能放进一行时不应开启内部滚动")
        assertTrue(m.fitsInBox, "整体应可在框内完整绘制")
    }

    /** 普通行内公式（如 b = -5）不需要撑高行距。 */
    @Test
    fun simpleInlineFormulaKeepsCompactBox() {
        val m = metrics(widthEm = 2.0, heightEm = 0.7, depthEm = 0.2)
        assertTrue(m.fitsInBox)
        // 占位高度不会比宿主行高多出一倍以上。
        val hostLineHeight = (descentPx - ascentPx).toFloat()
        assertTrue(
            m.boxHeightPx <= hostLineHeight * 2f,
            "简单公式不应把行距撑到两倍以上：boxH=" + m.boxHeightPx,
        )
    }

    /** 超长公式先等比缩小，仍放不下才转为框内滚动，且占位宽度不超过可用宽度。 */
    @Test
    fun overlongFormulaIsScaledOrScrollableWithinAvailableWidth() {
        val narrow = 220
        val m = metrics(widthEm = 20.0, heightEm = 0.8, depthEm = 0.2, maxWidthPx = narrow)
        assertTrue(m.boxWidthPx <= narrow, "占位宽度不得超过可用宽度")
        if (m.scrollable) {
            assertTrue(m.contentWidthPx >= m.boxWidthPx, "滚动模式下内容应不窄于占位框")
        } else {
            assertTrue(m.fitsInBox, "缩放模式内容应完整可见")
        }
    }

    /** 适度超宽时等比缩小到一行内，不开启滚动。 */
    @Test
    fun slightlyOverwideFormulaShrinksToSingleLine() {
        val m = metrics(widthEm = 6.0, heightEm = 0.9, depthEm = 0.2, maxWidthPx = 150)
        assertTrue(m.boxWidthPx <= 150, "占位宽度不得超过可用宽度")
        assertFalse(m.scrollable, "轻微超宽应缩小而不是滚动")
        assertTrue(m.mathFontSizePx <= textFontSizePx * INLINE_MATH_FONT_SCALE + 0.001f)
    }

    /** 极端度量下绘制偏移被夹紧，绝不出现负偏移。 */
    @Test
    fun extremeMetricsNeverProduceNegativeDrawOffset() {
        val m = computeInlineMathBoxMetrics(
            displayListWidthEm = 3.0,
            displayListHeightEm = 4.0,
            displayListDepthEm = 3.0,
            textFontSizePx = 96f,
            fontAscentPx = -30,
            fontDescentPx = 8,
            maxAvailableWidthPx = 400,
        )
        assertTrue(m.drawTopPx >= 0f, "极端度量也必须夹紧绘制偏移")
    }

    // ---- 解析层整体性 ----

    /** 公式排版成功的缓存。 */
    private fun workingCache(): MarkdownMathLayoutCache =
        MarkdownMathLayoutCache(engine = { _, _ -> displayList(2.6, 1.4, 0.5) })

    /** 公式排版失败的缓存。 */
    private fun failingCache(): MarkdownMathLayoutCache =
        MarkdownMathLayoutCache(engine = { _, _ -> null })

    /** 产出空显示列表的缓存（模拟引擎退化）。 */
    private fun emptyCache(): MarkdownMathLayoutCache =
        MarkdownMathLayoutCache(engine = { _, _ -> displayList(0.0, 0.0, 0.0, itemCount = 0) })

    /** 取第一个段落。 */
    private fun paragraphOf(source: String, cache: MarkdownMathLayoutCache): MarkdownParagraph? =
        StreamingGfmParserSession(cache).parse(source, isComplete = true)
            .document.blocks.filterIsInstance<MarkdownParagraph>().firstOrNull()

    /** 去掉所有公式区间后剩下的正文。 */
    private fun textOutsideSpecs(paragraph: MarkdownParagraph): String {
        val builder = StringBuilder()
        var cursor = 0
        for (spec in paragraph.inlineMath.sortedBy { it.rangeStart }) {
            builder.append(paragraph.text.text, cursor, spec.rangeStart)
            cursor = spec.rangeEnd
        }
        builder.append(paragraph.text.text, cursor, paragraph.text.text.length)
        return builder.toString()
    }

    /** 外层括号 + 分数 + 上标只产生一个规格，区间完整覆盖整段公式。 */
    @Test
    fun fractionWithSuperscriptProducesSingleCompleteSpec() {
        val dollar = "$"
        val formula = "(\\frac{b}{2a})^2"
        val source = "第四步：两边同时加上一次项系数一半的平方 " + dollar + formula + dollar + "，配方"
        val paragraph = paragraphOf(source, workingCache())
        assertNotNull(paragraph, "应解析出段落")

        val spec = paragraph.inlineMath.singleOrNull()
        assertNotNull(spec, "整段公式必须只产生一个占位规格")
        assertEquals(formula, spec.latex, "规格应包含完整公式，含上标")
        assertEquals("$" + formula + "$", spec.rawSource)
        assertEquals(
            spec.rawSource,
            paragraph.text.text.substring(spec.rangeStart, spec.rangeEnd),
            "占位区间必须与原始公式文本完全一致",
        )

        // 正文里不能残留公式的任何片段。
        val outside = textOutsideSpecs(paragraph)
        val dollarSign = "$"
        listOf(dollarSign, "^", "\\", "frac").forEach { token ->
            assertFalse(
                outside.contains(token),
                "正文不应残留公式片段 [" + token + "]，实际正文：[" + outside + "]",
            )
        }
        assertTrue(outside.startsWith("第四步："), "公式前的正文应完整：[" + outside + "]")
        assertTrue(outside.endsWith("，配方"), "公式后的正文应完整：[" + outside + "]")
    }

    /** 上标不会被单独留在正文里。 */
    @Test
    fun superscriptIsNotLeftBehindInText() {
        val dollar = "$"
        val source = "配方 " + dollar + "(b/(2a))^2" + dollar + " 成立"
        val paragraph = paragraphOf(source, workingCache())
        assertNotNull(paragraph)
        val spec = paragraph.inlineMath.singleOrNull()
        assertNotNull(spec)
        assertEquals("(b/(2a))^2", spec.latex)
        val outside = textOutsideSpecs(paragraph)
        assertFalse(outside.contains("^2"), "上标不应残留在正文：[" + outside + "]")
        assertEquals("配方  成立", outside)
    }

    /** 排版失败时保留完整原文，且不产生占位（不会出现半截公式）。 */
    @Test
    fun failedLayoutKeepsWholeRawSourceWithoutSpec() {
        val dollar = "$"
        val source = "配方 " + dollar + "(\\frac{b}{2a})^2" + dollar + " 成立"
        val paragraph = paragraphOf(source, failingCache())
        assertNotNull(paragraph)
        assertTrue(paragraph.inlineMath.isEmpty(), "失败时不应产生占位规格")
        assertEquals(source, paragraph.text.text, "失败时必须完整保留原文")
    }

    /** 引擎产出空显示列表时同样降级为原文，避免零宽占位。 */
    @Test
    fun emptyDisplayListDegradesToRawText() {
        val dollar = "$"
        val source = "配方 " + dollar + "a = 1" + dollar + " 成立"
        val paragraph = paragraphOf(source, emptyCache())
        assertNotNull(paragraph)
        assertTrue(paragraph.inlineMath.isEmpty(), "空显示列表不应生成占位")
        assertEquals(source, paragraph.text.text)
    }

    /** 空公式内容不触发排版。 */
    @Test
    fun blankLatexIsNotLaidOut() {
        assertNull(workingCache().layout("", displayMode = false))
    }
}
