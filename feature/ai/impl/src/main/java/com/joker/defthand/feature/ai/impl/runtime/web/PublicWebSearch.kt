package com.joker.defthand.feature.ai.impl.runtime.web

import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * 一条网页搜索结果。
 *
 * @param title 结果标题
 * @param url 原始链接
 * @param snippet 结果摘要
 * @author Joker.X
 */
internal data class WebSearchItem(
    val title: String,
    val url: String,
    val snippet: String,
)

/**
 * 一次网页搜索的结果页。
 *
 * @param provider 后端标识，内置搜索固定为 [PublicWebSearch.PROVIDER]
 * @param endpoint 实际请求的搜索页地址
 * @param items 结果列表，按搜索页顺序排列
 * @param truncated 结果是否被条数、扫描块数或正文上限截断
 * @author Joker.X
 */
internal data class WebSearchPage(
    val provider: String,
    val endpoint: String,
    val items: List<WebSearchItem>,
    val truncated: Boolean,
)

/**
 * 内置免配置公开搜索。
 *
 * 以 DuckDuckGo 的 HTML 结果页作为搜索页，只负责链接发现：解析结果标题、链接与摘要，
 * 不访问结果页、不执行 JavaScript，也不使用浏览器登录态。搜索页只作为外部数据来源，
 * 解析失败、人工验证页、限流页与超大响应都返回明确错误码，不伪装成零条结果；
 * 只有搜索页明确给出「无结果」提示时才返回空列表。
 *
 * @author Joker.X
 */
internal object PublicWebSearch {

    /** 后端标识。 */
    const val PROVIDER = "duckduckgo_html"

    /** 搜索页地址。 */
    const val SEARCH_ENDPOINT = "https://html.duckduckgo.com/html/"

    /** 查询词字符上限。 */
    const val MAX_QUERY_CHARS = 2_000

    /** 结果条数上限。 */
    const val MAX_RESULTS = 10

    /** 搜索页响应的字节上限。 */
    const val MAX_RESPONSE_BYTES = 512 * 1_024

    /** 搜索页 HTML 的字符上限。 */
    const val MAX_HTML_CHARS = 512_000

    /** 链接字符上限。 */
    const val MAX_URL_CHARS = 8_192

    /** 标题字符上限。 */
    private const val MAX_TITLE_CHARS = 512

    /** 摘要字符上限。 */
    private const val MAX_SNIPPET_CHARS = 1_200

    /** 最多扫描的结果块数。 */
    private const val MAX_RESULT_BLOCKS = 100

    /**
     * 构造搜索页地址。
     *
     * @param query 查询词
     * @return 带查询参数的搜索页地址
     * @throws WebToolException 查询词为空、过长、含控制字符或编码后超过长度上限时
     * @author Joker.X
     */
    fun searchUrl(query: String): String {
        val normalized = query.trim()
        if (normalized.isEmpty()) {
            throw WebToolException("INVALID_ARGUMENTS", "query 不能为空")
        }
        if (normalized.length > MAX_QUERY_CHARS) {
            throw WebToolException("INVALID_ARGUMENTS", "query 超过 " + MAX_QUERY_CHARS + " 个字符")
        }
        if (normalized.any { character -> character.isISOControl() }) {
            throw WebToolException("INVALID_ARGUMENTS", "query 包含控制字符")
        }
        val url = requireNotNull(SEARCH_ENDPOINT.toHttpUrlOrNull()).newBuilder()
            .addQueryParameter("q", normalized)
            .build()
            .toString()
        if (url.length > MAX_URL_CHARS) {
            throw WebToolException("INVALID_ARGUMENTS", "查询编码后的搜索地址超过长度限制，请缩短 query")
        }
        return url
    }

    /**
     * 解析搜索结果页。
     *
     * @param html 搜索页 HTML
     * @param finalUrl 跟随重定向后的搜索页地址
     * @param maxResults 最多返回结果条数
     * @param maxChars 结果文本总量上限，取自设置的单次正文上限
     * @param ensureActive 取消检查
     * @return 搜索结果页
     * @throws WebToolException 结果条数非法、响应过大、页面来源不符、人工验证、限流或结构无法解析时
     * @author Joker.X
     */
    fun parse(
        html: String,
        finalUrl: String,
        maxResults: Int,
        maxChars: Int,
        ensureActive: () -> Unit = {},
    ): WebSearchPage {
        requireLimit(maxResults)
        ensureActive()
        if (html.length > MAX_HTML_CHARS) {
            throw WebToolException("WEB_SEARCH_RESPONSE_TOO_LARGE", "搜索页面超过解析大小限制")
        }
        val base = httpUrl(finalUrl)?.takeIf { url -> isSearchHost(url.host) }
            ?: throw WebToolException("WEB_SEARCH_PARSE_FAILED", "搜索响应没有来自预期的搜索站点")
        val document = Jsoup.parse(html, base.toString())
        ensureActive()
        requireUsablePage(document, base)
        val blocks = document.select(RESULT_BLOCK_SELECTOR)
            .filterNot { block -> block.hasClass("result--ad") || block.hasClass("result--no-result") }
        var truncated = blocks.size > MAX_RESULT_BLOCKS
        // 是否识别到至少一个结构完整的结果块：用于区分「结构无法解析」与「正文预算不足」。
        var recognized = false
        val items = mutableListOf<WebSearchItem>()
        val seen = hashSetOf<String>()
        var retainedChars = 0
        for (block in blocks.take(MAX_RESULT_BLOCKS)) {
            ensureActive()
            val anchor = block.selectFirst("a.result__a[href]") ?: block.selectFirst("h2 a[href]")
            val url = anchor?.attr("href")?.let { href -> resultUrl(href, base) }
            val rawTitle = anchor?.text().orEmpty().trim()
            // 缺链接或缺标题的块属于广告位或结构变化，跳过而不当成结果。
            if (url == null || rawTitle.isEmpty() || !seen.add(url)) continue
            recognized = true
            if (items.size >= maxResults) {
                truncated = true
                continue
            }
            val rawSnippet = block.selectFirst(".result__snippet")?.text().orEmpty().trim()
            val title = takeCompleteCharacters(rawTitle, MAX_TITLE_CHARS)
            val snippet = takeCompleteCharacters(rawSnippet, MAX_SNIPPET_CHARS)
            if (title.length != rawTitle.length || snippet.length != rawSnippet.length) truncated = true
            val cost = title.length + snippet.length + url.length
            if (retainedChars + cost > maxChars) {
                truncated = true
                break
            }
            items += WebSearchItem(title = title, url = url, snippet = snippet)
            retainedChars += cost
        }
        requireExplicitEmptyPage(document, recognized, items.isEmpty())
        ensureActive()
        return WebSearchPage(
            provider = PROVIDER,
            endpoint = base.toString(),
            items = items,
            truncated = truncated,
        )
    }

    /**
     * 判断页面是否为人工验证或限流页。
     *
     * @param document 搜索页文档
     * @param base 搜索页地址
     * @throws WebToolException 命中验证页或限流页时
     * @author Joker.X
     */
    private fun requireUsablePage(document: Document, base: HttpUrl) {
        val challenge = document.selectFirst("#challenge-form, .anomaly-modal__modal, .anomaly-modal__puzzle")
        val redirected = document.select("form[action]").any { form ->
            base.resolve(form.attr("action"))?.encodedPath == "/anomaly.js"
        }
        if (challenge != null || redirected) {
            throw WebToolException("WEB_SEARCH_CHALLENGE", "搜索站点要求人工验证，稍后重试或改用浏览器工具")
        }
        val headings = listOf(document.title()) +
            document.select("h1, .error-title, #error-title").map { element -> element.text() }
        val limited = headings.any { text ->
            text.trim().lowercase(Locale.ROOT) in RATE_LIMITED_TITLES
        }
        if (limited) {
            throw WebToolException("WEB_SEARCH_RATE_LIMITED", "搜索站点暂时限制请求，请稍后重试")
        }
    }

    /**
     * 校验没有结果时页面是否给出了明确的无结果提示。
     *
     * 解析结果为空但已经识别到结构完整的结果块时，空列表来自正文预算限制而非页面结构变化，
     * 不按解析失败处理；只有既没有识别到结果块、也没有明确无结果提示时才判定结构无法识别。
     *
     * @param document 搜索页文档
     * @param recognized 是否识别到结构完整的结果块
     * @param empty 解析结果是否为空
     * @throws WebToolException 页面结构无法识别时
     * @author Joker.X
     */
    private fun requireExplicitEmptyPage(document: Document, recognized: Boolean, empty: Boolean) {
        if (!empty || recognized) return
        val notice = document.selectFirst(".no-results")
        if (notice == null || notice.text().isBlank()) {
            throw WebToolException(
                "WEB_SEARCH_PARSE_FAILED",
                "未识别到搜索结果，也没有明确的无结果提示，搜索页结构可能已变化",
            )
        }
    }

    /**
     * 把结果块中的链接解析为真实目标地址。
     *
     * 搜索页通过 /l/?uddg= 中转外部链接，这里直接取真实目标；指向搜索站点自身的脚本与验证地址
     * 一律丢弃，带用户名或口令的地址同样丢弃。
     *
     * @param href 原始链接
     * @param base 搜索页地址
     * @return 可引用的目标地址，无法解析时为 null
     * @author Joker.X
     */
    private fun resultUrl(href: String, base: HttpUrl): String? {
        if (href.isBlank() || href.length > MAX_URL_CHARS) return null
        if (href.any { character -> character == '\r' || character == '\n' || character == '\u0000' }) return null
        val resolved = base.resolve(href) ?: return null
        val target = if (isSearchHost(resolved.host) && resolved.encodedPath.trimEnd('/') == "/l") {
            resolved.queryParameter("uddg")?.let { value -> httpUrl(value) } ?: return null
        } else {
            resolved
        }
        if (isSearchHost(target.host) && target.encodedPath.trimEnd('/') in SEARCH_HOST_PATHS) return null
        if (target.username.isNotEmpty() || target.password.isNotEmpty()) return null
        return target.toString().takeIf { value -> value.length <= MAX_URL_CHARS }
    }

    /**
     * 解析绝对地址。
     *
     * @param value 地址文本
     * @return 解析结果，非法地址或换行注入时为 null
     * @author Joker.X
     */
    private fun httpUrl(value: String): HttpUrl? {
        if (value.length > MAX_URL_CHARS) return null
        if (value.any { character -> character == '\r' || character == '\n' || character == '\u0000' }) return null
        return value.toHttpUrlOrNull()
    }

    /**
     * 判断主机是否属于搜索站点。
     *
     * @param host 主机名
     * @return 属于搜索站点时为 true
     * @author Joker.X
     */
    private fun isSearchHost(host: String): Boolean =
        host == "duckduckgo.com" || host.endsWith(".duckduckgo.com")

    /**
     * 校验结果条数。
     *
     * @param maxResults 结果条数
     * @throws WebToolException 条数不在 1 到 [MAX_RESULTS] 时
     * @author Joker.X
     */
    private fun requireLimit(maxResults: Int) {
        if (maxResults !in 1..MAX_RESULTS) {
            throw WebToolException("INVALID_ARGUMENTS", "max_results 必须为 1 到 " + MAX_RESULTS)
        }
    }

    /** 结果块选择器。 */
    private const val RESULT_BLOCK_SELECTOR = "#links .web-result, .results > .result"

    /** 指向搜索站点自身、不应作为结果的路径。 */
    private val SEARCH_HOST_PATHS = setOf("/l", "/y.js", "/anomaly.js")

    /** 视为限流的页面标题。 */
    private val RATE_LIMITED_TITLES = setOf(
        "too many requests",
        "429 too many requests",
        "rate limit exceeded",
        "rate limited",
    )
}
