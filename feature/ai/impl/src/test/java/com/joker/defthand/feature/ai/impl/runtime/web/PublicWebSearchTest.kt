package com.joker.defthand.feature.ai.impl.runtime.web

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 内置免配置搜索测试。
 *
 * 覆盖结果解析（标题、链接、摘要）、广告位过滤、条数与正文上限截断，以及解析失败、人工验证、
 * 限流与响应过大四类明确错误码；这些异常都不能伪装成零条结果。
 *
 * @author Joker.X
 */
class PublicWebSearchTest {

    /** 搜索页样例：两条正常结果加一条广告位。 */
    private val sampleHtml = """
        <!DOCTYPE html>
        <html><head><title>kotlin - DuckDuckGo</title></head>
        <body>
        <div id="links" class="results">
          <div class="result results_links results_links_deep web-result">
            <div class="result__body links_main links_deep">
              <h2 class="result__title">
                <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2F&amp;rut=abc">Kotlin Programming Language</a>
              </h2>
              <a class="result__snippet" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2F">Kotlin is a modern, concise language.</a>
            </div>
          </div>
          <div class="result results_links web-result">
            <h2 class="result__title"><a class="result__a" href="https://github.com/JetBrains/kotlin">JetBrains/kotlin</a></h2>
            <a class="result__snippet">Kotlin source code repository.</a>
          </div>
          <div class="result result--ad web-result">
            <h2 class="result__title"><a class="result__a" href="https://ads.example.com/course">Kotlin Course</a></h2>
            <a class="result__snippet">Advertisement.</a>
          </div>
        </div>
        </body></html>
    """.trimIndent()

    /** 搜索页地址。 */
    private val searchPageUrl = "https://html.duckduckgo.com/html/?q=kotlin"

    @Test
    fun parsesTitlesLinksAndSnippets() {
        val page = PublicWebSearch.parse(sampleHtml, searchPageUrl, maxResults = 5, maxChars = 12_000)

        assertEquals(PublicWebSearch.PROVIDER, page.provider)
        assertEquals(searchPageUrl, page.endpoint)
        assertEquals(2, page.items.size)
        assertEquals("Kotlin Programming Language", page.items[0].title)
        // 中转链接解析为真实目标，广告位被过滤。
        assertEquals("https://kotlinlang.org/", page.items[0].url)
        assertTrue(page.items[0].snippet.contains("modern"))
        assertEquals("https://github.com/JetBrains/kotlin", page.items[1].url)
    }

    @Test
    fun resultLimitTruncatesList() {
        val page = PublicWebSearch.parse(sampleHtml, searchPageUrl, maxResults = 1, maxChars = 12_000)

        assertEquals(1, page.items.size)
        assertTrue(page.truncated)
    }

    @Test
    fun textBudgetStopsAfterRecognizedBlocks() {
        val page = PublicWebSearch.parse(sampleHtml, searchPageUrl, maxResults = 5, maxChars = 10)

        assertTrue(page.items.isEmpty())
        assertTrue(page.truncated)
    }

    @Test
    fun explicitEmptyPageReturnsNoResults() {
        val html = """
            <html><body>
            <div id="links" class="results"></div>
            <div class="no-results">No results found for that query.</div>
            </body></html>
        """.trimIndent()

        val page = PublicWebSearch.parse(html, searchPageUrl, maxResults = 5, maxChars = 12_000)

        assertTrue(page.items.isEmpty())
        assertTrue(!page.truncated)
    }

    @Test
    fun unrecognizedPageReportsParseFailure() {
        val failure = assertFailsWith<WebToolException> {
            PublicWebSearch.parse(
                html = "<html><body><p>nothing here</p></body></html>",
                finalUrl = searchPageUrl,
                maxResults = 5,
                maxChars = 12_000,
            )
        }

        assertEquals("WEB_SEARCH_PARSE_FAILED", failure.code)
    }

    @Test
    fun pageFromUnexpectedHostReportsParseFailure() {
        val failure = assertFailsWith<WebToolException> {
            PublicWebSearch.parse(sampleHtml, "https://example.com/html/?q=kotlin", maxResults = 5, maxChars = 12_000)
        }

        assertEquals("WEB_SEARCH_PARSE_FAILED", failure.code)
    }

    @Test
    fun challengePageReportsChallengeCode() {
        val failure = assertFailsWith<WebToolException> {
            PublicWebSearch.parse(
                html = "<html><body><div id=\"challenge-form\"></div></body></html>",
                finalUrl = searchPageUrl,
                maxResults = 5,
                maxChars = 12_000,
            )
        }

        assertEquals("WEB_SEARCH_CHALLENGE", failure.code)
    }

    @Test
    fun rateLimitedPageReportsRateLimitCode() {
        val failure = assertFailsWith<WebToolException> {
            PublicWebSearch.parse(
                html = "<html><head><title>Too many requests</title></head><body></body></html>",
                finalUrl = searchPageUrl,
                maxResults = 5,
                maxChars = 12_000,
            )
        }

        assertEquals("WEB_SEARCH_RATE_LIMITED", failure.code)
    }

    @Test
    fun oversizedPageReportsSizeCode() {
        val html = "x".repeat(PublicWebSearch.MAX_HTML_CHARS + 1)

        val failure = assertFailsWith<WebToolException> {
            PublicWebSearch.parse(html, searchPageUrl, maxResults = 5, maxChars = 12_000)
        }

        assertEquals("WEB_SEARCH_RESPONSE_TOO_LARGE", failure.code)
    }

    @Test
    fun invalidArgumentsAreRejected() {
        assertEquals(
            "INVALID_ARGUMENTS",
            assertFailsWith<WebToolException> { PublicWebSearch.searchUrl("   ") }.code,
        )
        assertEquals(
            "INVALID_ARGUMENTS",
            assertFailsWith<WebToolException> { PublicWebSearch.parse(sampleHtml, searchPageUrl, 0, 12_000) }.code,
        )
    }

    @Test
    fun searchUrlEncodesQuery() {
        val url = PublicWebSearch.searchUrl("  kotlin coroutines  ")

        assertTrue(url.startsWith(PublicWebSearch.SEARCH_ENDPOINT))
        assertEquals("kotlin coroutines", url.toHttpUrl().queryParameter("q"))
    }
}
