package com.joker.defthand.core.tts

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 朗读切分测试。
 *
 * 朗读与高亮共用同一份切分结果，切错会导致念的内容和亮的位置不一致。
 *
 * @author Joker.X
 */
class AiTtsTextParserTest {

    /** 中文按句末标点断句。 */
    @Test
    fun `中文按句末标点断句`() {
        val text = AiTtsTextParser.parse("你好。今天天气不错！要出门吗？")
        assertEquals(3, text.sentences.size)
        assertEquals("你好。", text.sentences[0].text)
        assertEquals("今天天气不错！", text.sentences[1].text)
    }

    /** 换行也作为断句边界。 */
    @Test
    fun `换行作为断句边界`() {
        val text = AiTtsTextParser.parse("第一行\n第二行")
        assertEquals(2, text.sentences.size)
    }

    /** 围栏代码块不朗读。 */
    @Test
    fun `代码块跳过`() {
        val text = AiTtsTextParser.parse("说明如下：\n```kotlin\nval a = 1\n```\n结束。")
        assertTrue(text.sentences.none { it.text.contains("val a") })
        assertTrue(text.sentences.any { it.text.contains("说明如下") })
    }

    /** 行内标记被去掉，只保留文字。 */
    @Test
    fun `行内标记去除`() {
        val text = AiTtsTextParser.parse("这是 **加粗** 和 `代码`。")
        val spoken = text.sentences.first().text
        assertTrue(spoken.contains("加粗"))
        assertTrue(!spoken.contains("**"))
        assertTrue(!spoken.contains("`"))
    }

    /** 链接只读文字，不读地址。 */
    @Test
    fun `链接只保留文字`() {
        val text = AiTtsTextParser.parse("参考[官方文档](https://example.com)了解。")
        val spoken = text.sentences.first().text
        assertTrue(spoken.contains("官方文档"))
        assertTrue(!spoken.contains("example.com"))
    }

    /** 过长句在逗号处再切，且不超上限。 */
    @Test
    fun `长句在逗号处再切`() {
        val clause = "这是一段很长的说明文字，"
        val text = AiTtsTextParser.parse(clause.repeat(40))
        assertTrue(text.sentences.size > 1)
        assertTrue(text.sentences.all { it.text.length <= 300 })
    }

    /** 空正文不产生句子。 */
    @Test
    fun `空正文没有句子`() {
        assertTrue(AiTtsTextParser.parse("   ").isEmpty)
    }

    /** 句子区间能还原原文子串。 */
    @Test
    fun `区间指向原文`() {
        val source = "开头。中间一句。结尾。"
        val text = AiTtsTextParser.parse(source)
        text.sentences.forEach { sentence ->
            val slice = source.substring(sentence.start, sentence.end)
            assertTrue(slice.isNotBlank())
        }
    }
}
