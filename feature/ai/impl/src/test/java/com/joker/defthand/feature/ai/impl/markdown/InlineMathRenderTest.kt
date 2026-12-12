package com.joker.defthand.feature.ai.impl.markdown

import io.ratex.DisplayItem
import io.ratex.DisplayList
import io.ratex.RaTeXColor
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 行内公式渲染链路测试。
 *
 * 覆盖公式出现在句中、紧邻中文、同段落多个公式、货币符号不误判，
 * 以及排版失败时完整保留原文的降级路径。
 *
 * @author Joker.X
 */
class InlineMathRenderTest {

    /** 构造一个固定尺寸的假显示列表。 */
    private fun fakeDisplayList(): DisplayList = DisplayList(
        width = 2.0,
        height = 0.8,
        depth = 0.2,
        items = listOf(
            DisplayItem.Line(
                x = 0.0,
                y = 0.0,
                width = 1.0,
                thickness = 0.05,
                color = RaTeXColor.Black,
            ),
        ),
    )

    /** 全部公式排版成功的缓存。 */
    private fun workingCache(): MarkdownMathLayoutCache =
        MarkdownMathLayoutCache(engine = { _, _ -> fakeDisplayList() })

    /** 全部公式排版失败的缓存（模拟原生引擎不可用）。 */
    private fun failingCache(): MarkdownMathLayoutCache =
        MarkdownMathLayoutCache(engine = { _, _ -> null })

    /** 取文档中第一个段落。 */
    private fun firstParagraph(document: MarkdownDocument): MarkdownParagraph? =
        document.blocks.filterIsInstance<MarkdownParagraph>().firstOrNull()

    /** 断言文本以指定片段开头与结尾，验证公式以外的文字未被吞掉。 */
    private fun assertSurroundingText(text: String, prefix: String, suffix: String) {
        assertTrue(text.startsWith(prefix), "文本应以 [$prefix] 开头，实际：[$text]")
        assertTrue(text.endsWith(suffix), "文本应以 [$suffix] 结尾，实际：[$text]")
    }

    /** 句中行内公式产出一份可绘制的规格，且前后文字完整保留。 */
    @Test
    fun inlineMathInSentenceProducesRenderableSpec() {
        val session = StreamingGfmParserSession(workingCache())
        val source = "这里 a = 1，" + "$" + "b = -5" + "$" + "，继续。"
        val paragraph = firstParagraph(session.parse(source, isComplete = true).document)
        assertNotNull(paragraph, "应解析出段落")

        val spec = paragraph.inlineMath.singleOrNull()
        assertNotNull(spec, "句中公式应产出一份行内公式规格")
        assertEquals("b = -5", spec.latex)
        assertEquals("$" + "b = -5" + "$", spec.rawSource)
        assertNotNull(spec.displayList, "排版成功时应有显示列表")
        assertTrue(spec.id.startsWith("inline_math_"), "占位符 id 应带固定前缀：" + spec.id)

        // 定界符仍作为 alternateText 留在文本里，供划词复制与无障碍读取。
        assertEquals(spec.rangeEnd - spec.rangeStart, spec.rawSource.length)
        assertEquals(spec.rawSource, paragraph.text.text.substring(spec.rangeStart, spec.rangeEnd))
        assertSurroundingText(paragraph.text.text, "这里 a = 1，", "，继续。")
    }

    /** 紧邻中文（前后都没有空格）时公式仍被识别，中文不被吞掉。 */
    @Test
    fun inlineMathAdjacentToChineseIsRecognised() {
        val session = StreamingGfmParserSession(workingCache())
        val source = "求根公式" + "$" + "x = -b/2a" + "$" + "在初中出现"
        val paragraph = firstParagraph(session.parse(source, isComplete = true).document)
        assertNotNull(paragraph)

        val spec = paragraph.inlineMath.singleOrNull()
        assertNotNull(spec, "紧邻中文的公式应被识别")
        assertEquals("x = -b/2a", spec.latex)
        assertSurroundingText(paragraph.text.text, "求根公式", "在初中出现")
    }

    /** 同一段落内的多个公式各自产出规格，顺序与源码一致。 */
    @Test
    fun multipleInlineMathInOneParagraphKeepSourceOrder() {
        val session = StreamingGfmParserSession(workingCache())
        val source = "已知" + "$" + "a = 1" + "$" + "，" + "$" + "b = -5" + "$" + "，" +
            "$" + "c = 6" + "$" + "。"
        val paragraph = firstParagraph(session.parse(source, isComplete = true).document)
        assertNotNull(paragraph)

        val specs = paragraph.inlineMath
        assertEquals(3, specs.size, "三个公式应各自产出一份规格")
        assertEquals(listOf("a = 1", "b = -5", "c = 6"), specs.map { it.latex })
        assertEquals(3, specs.map { it.id }.toSet().size, "占位符 id 应互不相同")
        // 区间严格递增且互不重叠
        assertTrue(specs[0].rangeEnd <= specs[1].rangeStart)
        assertTrue(specs[1].rangeEnd <= specs[2].rangeStart)
        assertSurroundingText(paragraph.text.text, "已知", "。")
    }

    /** 货币表达式 $4 / $20 不是公式，不产出规格。 */
    @Test
    fun currencyExpressionsAreNotTreatedAsMath() {
        val session = StreamingGfmParserSession(workingCache())
        val source = "价格 " + "$" + "4" + " 和 " + "$" + "20" + " 每百万"
        val paragraph = firstParagraph(session.parse(source, isComplete = true).document)
        assertNotNull(paragraph)

        assertTrue(paragraph.inlineMath.isEmpty(), "货币表达式不应产出公式规格")
        assertTrue(paragraph.text.text.contains("$" + "4"), "货币数值应原样保留")
        assertTrue(paragraph.text.text.contains("$" + "20"), "货币数值应原样保留")
    }

    /** 排版失败时完整保留带定界符的原文，且不产出规格。 */
    @Test
    fun failedLayoutKeepsRawSourceAndProducesNoSpec() {
        val session = StreamingGfmParserSession(failingCache())
        val source = "这里 " + "$" + "b = -5" + "$" + " 结束"
        val paragraph = firstParagraph(session.parse(source, isComplete = true).document)
        assertNotNull(paragraph)

        assertTrue(paragraph.inlineMath.isEmpty(), "排版失败时不应产出规格")
        assertEquals("这里 " + "$" + "b = -5" + "$" + " 结束", paragraph.text.text)
    }

    /** 行内公式与块级公式可以出现在同一份文档中。 */
    @Test
    fun inlineAndBlockMathCoexist() {
        val session = StreamingGfmParserSession(workingCache())
        val source = "行内 " + "$" + "a = 1" + "$" + " 与块级：\n\n" +
            "$" + "$" + "x = 2" + "$" + "$"
        val document = session.parse(source, isComplete = true).document

        val paragraph = firstParagraph(document)
        assertNotNull(paragraph)
        assertEquals(1, paragraph.inlineMath.size, "行内公式产出规格")
        assertTrue(document.blocks.any { it is MarkdownMath }, "块级公式独立成块")
    }

    /** 空公式字符串立即返回 null，不触发排版。 */
    @Test
    fun emptyLatexIsNotLaidOut() {
        assertNull(workingCache().layout("", displayMode = false))
    }
}