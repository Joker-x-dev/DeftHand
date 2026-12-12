package com.joker.defthand.feature.ai.impl.runtime.web

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页正文提取测试。
 *
 * 覆盖标题提取、噪声节点移除、链接绝对化、正文截断与分页边界。
 *
 * @author Joker.X
 */
class WebPageContentTest {

    /** 提取标题、正文并移除脚本与导航。 */
    @Test
    fun `提取标题与正文并移除噪声`() {
        val html = """
            <html><head><title>示例标题</title>
            <style>body { color: red; }</style>
            <script>alert('x')</script></head>
            <body>
              <nav>导航项</nav>
              <main><h1>主标题</h1><p>第一段正文。</p><p>第二段 <a href="/next">下一页</a>。</p></main>
              <footer>页脚</footer>
            </body></html>
        """.trimIndent()
        val document = WebPageContent.extract(html, "text/html", "https://example.com/doc")
        assertEquals("示例标题", document.title)
        assertEquals("html", document.format)
        assertTrue(document.content.contains("第一段正文"))
        assertTrue(document.content.contains("[1]"))
        assertFalse(document.content.contains("导航项"))
        assertFalse(document.content.contains("页脚"))
        assertFalse(document.content.contains("alert"))
        assertEquals("https://example.com/next", document.links.single().url)
        assertTrue(document.content.isNotBlank())
    }

    /** 纯文本内容按原样保留并提取链接。 */
    @Test
    fun `纯文本保留并提取链接`() {
        val text = "参考 https://example.com/a 。"
        val document = WebPageContent.extract(text, "text/plain", "https://example.com/")
        assertEquals("text", document.format)
        assertTrue(document.content.contains("https://example.com/a"))
        assertEquals("https://example.com/a", document.links.single().url)
    }

    /** 不受支持的内容类型被拒绝。 */
    @Test
    fun `不支持的内容类型被拒绝`() {
        val failure = assertFailsWith<WebToolException> {
            WebPageContent.extract("pdf", "application/pdf", "https://example.com/a.pdf")
        }
        assertEquals("WEB_UNSUPPORTED_CONTENT_TYPE", failure.code)
    }

    /** 超长正文被截断并记录原因。 */
    @Test
    fun `超长正文被截断`() {
        val paragraph = "<p>" + "字".repeat(2_000) + "</p>"
        val html = "<html><body><main>" + paragraph.repeat(150) + "</main></body></html>"
        val document = WebPageContent.extract(html, "text/html", "https://example.com/long")
        assertTrue(document.content.length <= WebPageContent.MAX_CONTENT_CHARS)
        assertTrue(document.truncated)
        assertTrue(document.truncationReasons.contains(WebPageContent.REASON_CONTENT_LIMIT))
    }

    /** 分页按偏移续读并返回续页游标。 */
    @Test
    fun `分页按偏移续读`() {
        val text = "a".repeat(5_000)
        val document = WebPageContent.extract(text, "text/plain", "https://example.com/")
        val first = WebPageContent.page(document, offsetChars = 0, maxChars = 1_000)
        assertEquals(1_000, first.returnedChars())
        assertTrue(first.hasMore)
        val second = WebPageContent.page(document, offsetChars = first.nextOffsetChars, maxChars = 1_000)
        assertEquals(1_000, second.content.length)
        assertEquals(1_000, second.offsetChars)
        assertTrue(second.hasMore)
        assertTrue(second.nextOffsetChars <= document.content.length)
    }

    /** 分页偏移落在代理对中间时拒绝。 */
    @Test
    fun `代理对中间的偏移被拒绝`() {
        val document = WebPageContent.extract("😀😀", "text/plain", "https://example.com/")
        val failure = assertFailsWith<WebToolException> {
            WebPageContent.page(document, offsetChars = 1, maxChars = 1_000)
        }
        assertEquals("WEB_CONTENT_RANGE_INVALID", failure.code)
    }

    /** 读取分页返回字符数。 */
    private fun WebPageContentPage.returnedChars(): Int = content.length
}
