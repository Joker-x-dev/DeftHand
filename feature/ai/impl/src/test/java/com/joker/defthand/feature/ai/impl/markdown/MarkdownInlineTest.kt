package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行内渲染的聊天场景宽松规则。
 *
 * 模型常写加粗句号后直接接下文，按 CommonMark 的 flanking 规则不构成强调（解析器留下落单
 * 分隔符），渲染层按书写意图宽松配对。
 *
 * @author Joker.X
 */
class MarkdownInlineTest {

    @Test
    fun boldClosingBetweenCjkPunctuationAndTextIsPairedByIntent() {
        val paragraph = paragraphOf("**这不代表你的真机。**但你研究")

        assertEquals("这不代表你的真机。但你研究", paragraph.text.text)
        assertTrue(paragraph.text.hasSpanCovering("这不代表你的真机。") { it.fontWeight == FontWeight.Bold })
        assertFalse(paragraph.text.hasSpanCovering("但你研究") { it.fontWeight == FontWeight.Bold })
    }

    @Test
    fun boldFollowedImmediatelyByCjkTextIsPairedByIntent() {
        val paragraph = paragraphOf("**我建议你先别把假期变成“大厂题库全背一遍”。**先准备好：")

        assertFalse(paragraph.text.text.contains('*'))
        assertTrue(
            paragraph.text.hasSpanCovering("我建议你先别把假期变成“大厂题库全背一遍”。") {
                it.fontWeight == FontWeight.Bold
            },
        )
        assertFalse(paragraph.text.hasSpanCovering("先准备好") { it.fontWeight == FontWeight.Bold })
    }

    @Test
    fun boldAroundInlineCodeInCjkSentenceIsPairedByIntent() {
        val paragraph = paragraphOf("发现 **Android 17 的 \u0060mmd\u0060（内存管理守护程序）**值得你了解")

        assertFalse(paragraph.text.text.contains('*'))
        assertTrue(paragraph.text.hasSpanCovering("内存管理守护程序") { it.fontWeight == FontWeight.Bold })
        assertTrue(paragraph.text.hasSpanCovering("mmd") { it.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun unmatchedDelimiterStaysLiteral() {
        val paragraph = paragraphOf("未闭合 **标记")

        assertEquals("未闭合 **标记", paragraph.text.text)
        assertFalse(paragraph.text.hasSpanCovering("标记") { it.fontWeight == FontWeight.Bold })
    }

    @Test
    fun spacedAsterisksStayLiteral() {
        val paragraph = paragraphOf("2 * 3 * 4")

        assertEquals("2 * 3 * 4", paragraph.text.text)
        assertTrue(paragraph.text.spanStyles.isEmpty())
    }

    @Test
    fun looseSingleStarPairsAsItalic() {
        val paragraph = paragraphOf("这是 *斜体* 内容")

        assertFalse(paragraph.text.text.contains('*'))
        assertTrue(paragraph.text.hasSpanCovering("斜体") { it.fontStyle == FontStyle.Italic })
    }

    @Test
    fun looseTildePairsAsStrikethrough() {
        val paragraph = paragraphOf("这是 ~~删除线~~ 内容")

        assertFalse(paragraph.text.text.contains('~'))
        assertTrue(paragraph.text.hasSpanCovering("删除线") { it.textDecoration == TextDecoration.LineThrough })
    }

    @Test
    fun parserStrongKeepsWorkingWithoutLoosePairing() {
        val paragraph = paragraphOf("普通 **加粗** 普通")

        assertEquals("普通 加粗 普通", paragraph.text.text)
        assertTrue(paragraph.text.hasSpanCovering("加粗") { it.fontWeight == FontWeight.Bold })
    }

    @Test
    fun nestedLooseEmphasisPairsIndependently() {
        val paragraph = paragraphOf("**加粗 *斜体* 结束**接")

        assertFalse(paragraph.text.text.contains('*'))
        assertTrue(paragraph.text.hasSpanCovering("结束") { it.fontWeight == FontWeight.Bold })
        assertTrue(paragraph.text.hasSpanCovering("斜体") { it.fontStyle == FontStyle.Italic })
    }

    @Test
    fun streamingPrefixAndFinalTextRenderTheSameBold() {
        val partial = paragraphOf("**它。", isComplete = false)
        val complete = paragraphOf("**它。**但", isComplete = true)

        assertTrue(partial.text.hasSpanCovering("它。") { it.fontWeight == FontWeight.Bold })
        assertEquals("它。但", complete.text.text)
        assertTrue(complete.text.hasSpanCovering("它。") { it.fontWeight == FontWeight.Bold })
    }

    @Test
    fun kbdTagRendersContentAsInlineCode() {
        val paragraph = paragraphOf("按 <kbd>Ctrl</kbd> 继续")

        assertFalse(paragraph.text.text.contains('<'))
        assertTrue(paragraph.text.text.contains("Ctrl"))
        assertTrue(paragraph.text.hasSpanCovering("Ctrl") { it.fontFamily == FontFamily.Monospace })
    }

    /**
     * 解析出一段段落。
     *
     * @param source 源码
     * @param isComplete 是否终态
     * @return 唯一段落块
     * @author Joker.X
     */
    private fun paragraphOf(source: String, isComplete: Boolean = true): MarkdownParagraph =
        StreamingGfmParserSession().parse(source, isComplete = isComplete)
            .document.blocks.filterIsInstance<MarkdownParagraph>().single()

    /**
     * 判断富文本在指定子串范围内是否存在满足条件的样式。
     *
     * @param substring 目标子串
     * @param predicate 样式条件
     * @return 覆盖该子串时为 true
     * @author Joker.X
     */
    private fun AnnotatedString.hasSpanCovering(
        substring: String,
        predicate: (SpanStyle) -> Boolean,
    ): Boolean {
        val start = text.indexOf(substring)
        if (start < 0) return false
        val end = start + substring.length
        return spanStyles.any { range ->
            range.start <= start && range.end >= end && predicate(range.item)
        }
    }
}
