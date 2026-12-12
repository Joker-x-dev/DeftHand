package com.joker.defthand.feature.ai.impl.runtime.web

import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 一次正文抓取的结果。
 *
 * @param documentId 快照标识，续页时回传给工具
 * @param document 完整正文文档
 * @param page 本次返回的正文分页
 * @param requestedUrl 请求地址
 * @param status HTTP 状态码
 * @param charset 实际字符集
 * @param decodingLossy 解码是否出现不可识别字符
 * @param fetchedAt 抓取时间
 * @author Joker.X
 */
internal data class WebFetchResult(
    val documentId: String,
    val document: WebPageDocument,
    val page: WebPageContentPage,
    val requestedUrl: String,
    val status: Int,
    val charset: String,
    val decodingLossy: Boolean,
    val fetchedAt: Instant,
)

/**
 * 网页工具运行时。
 *
 * 负责静态正文抓取、正文快照缓存与内置免配置搜索。快照只在进程内保留最近若干个文档，
 * 供 fetch_url 续页时复用同一份正文，不重复请求网页；过期或超限时返回快照失效，
 * 由模型重新提供 URL。抓取只读取 HTTP 响应，不执行 JavaScript，也不共享浏览器会话与 Cookie。
 *
 * @param transport 网页传输层
 * @param snapshotTtlMillis 快照有效期
 * @param maxSnapshots 快照数量上限
 * @param maxRetainedChars 快照保留字符总量上限
 * @author Joker.X
 */
internal class AgentWebRuntime(
    private val transport: WebHttpTransport = WebHttpTransport(),
    private val snapshotTtlMillis: Long = DEFAULT_SNAPSHOT_TTL_MILLIS,
    private val maxSnapshots: Int = DEFAULT_MAX_SNAPSHOTS,
    private val maxRetainedChars: Int = DEFAULT_MAX_RETAINED_CHARS,
) {

    /** 网页快照。 */
    private data class Snapshot(
        val document: WebPageDocument,
        val requestedUrl: String,
        val status: Int,
        val charset: String,
        val decodingLossy: Boolean,
        val fetchedAtMillis: Long,
    )

    /** 当前进程保留的网页快照，按访问顺序淘汰。 */
    private val snapshots = object : LinkedHashMap<String, Snapshot>(8, 0.75f, true) {}

    /** 快照集合的互斥锁。 */
    private val snapshotLock = Any()

    /**
     * 抓取网页并截取一页正文。
     *
     * @param url 首次抓取的网页地址，续页时传 null
     * @param documentId 续页使用的快照标识，首次抓取时传 null
     * @param offsetChars 正文起始字符偏移
     * @param maxChars 本页最大字符数
     * @param settings 网页工具设置
     * @param ensureActive 取消检查
     * @return 抓取结果
     * @throws WebToolException 地址非法、请求失败、正文为空或快照失效时
     * @author Joker.X
     */
    suspend fun fetch(
        url: String?,
        documentId: String?,
        offsetChars: Int,
        maxChars: Int,
        settings: AiWebToolSettings,
        ensureActive: () -> Unit = {},
    ): WebFetchResult {
        if ((url == null) == (documentId == null)) {
            throw WebToolException("INVALID_ARGUMENTS", "url 与 document_id 必须且只能提供一个")
        }
        val limit = maxChars.coerceIn(MIN_PAGE_CHARS, minOf(WebPageContent.MAX_PAGE_CHARS, settings.fetchMaxChars))
        val id: String
        val snapshot: Snapshot
        if (url != null) {
            val requested = WebUrlValidator.validate(url).toString()
            snapshot = withContext(Dispatchers.IO) {
                fetchSnapshot(requested, settings.fetchTimeoutSeconds, ensureActive)
            }
            id = "web_" + UUID.randomUUID()
            retain(id, snapshot)
        } else {
            id = documentId.orEmpty()
            if (id.isEmpty() || id.length > MAX_DOCUMENT_ID_CHARS) {
                throw WebToolException("INVALID_ARGUMENTS", "document_id 无效")
            }
            snapshot = synchronized(snapshotLock) { snapshots[id] }
                ?: throw WebToolException(
                    "WEB_DOCUMENT_EXPIRED",
                    "网页快照已失效，请重新提供 url 抓取",
                )
            if (System.currentTimeMillis() - snapshot.fetchedAtMillis > snapshotTtlMillis) {
                synchronized(snapshotLock) { snapshots.remove(id) }
                throw WebToolException("WEB_DOCUMENT_EXPIRED", "网页快照已过期，请重新提供 url 抓取")
            }
        }
        ensureActive()
        val page = WebPageContent.page(snapshot.document, offsetChars, limit)
        return WebFetchResult(
            documentId = id,
            document = snapshot.document,
            page = page,
            requestedUrl = snapshot.requestedUrl,
            status = snapshot.status,
            charset = snapshot.charset,
            decodingLossy = snapshot.decodingLossy,
            fetchedAt = Instant.ofEpochMilli(snapshot.fetchedAtMillis),
        )
    }

    /**
     * 执行一次网页搜索。
     *
     * 使用内置免配置搜索：请求 DuckDuckGo 的 HTML 结果页并解析标题、链接与摘要。
     * 请求超时沿用抓取超时，返回文本总量沿用单次正文上限，结果条数受 max_results 约束。
     * 超时、限流、人工验证、响应过大与结构无法解析都返回明确错误码，不伪装成零条结果。
     *
     * @param query 查询词
     * @param maxResults 期望结果条数
     * @param settings 网页工具设置
     * @param ensureActive 取消检查
     * @return 搜索结果页
     * @throws WebToolException 查询词非法、请求失败或搜索页无法解析时
     * @author Joker.X
     */
    suspend fun search(
        query: String,
        maxResults: Int,
        settings: AiWebToolSettings,
        ensureActive: () -> Unit = {},
    ): WebSearchPage {
        val searchUrl = PublicWebSearch.searchUrl(query)
        val response = withContext(Dispatchers.IO) {
            transport.get(
                rawUrl = searchUrl,
                timeoutSeconds = settings.fetchTimeoutSeconds,
                maxBytes = PublicWebSearch.MAX_RESPONSE_BYTES,
                ensureActive = ensureActive,
            )
        }
        requireSuccess(response)
        // 响应被字节上限截断时结构必然不完整，直接按响应过大失败。
        if (response.truncated) {
            throw WebToolException("WEB_SEARCH_RESPONSE_TOO_LARGE", "搜索页面超过解析大小限制")
        }
        val decoded = WebResponseDecoder.decode(response)
        if (decoded.lossy) {
            throw WebToolException("WEB_DECODE_FAILED", "搜索响应包含无法可靠解码的内容")
        }
        ensureActive()
        return PublicWebSearch.parse(
            html = decoded.text,
            finalUrl = response.finalUrl,
            maxResults = maxResults,
            maxChars = settings.fetchMaxChars,
            ensureActive = ensureActive,
        )
    }

    /**
     * 取与本页正文相交的链接。
     *
     * HTML 正文中的链接以 [编号] 内联，按编号引用位置与本页区间相交判断；
     * 纯文本正文按链接地址出现位置判断。链接只作为来源数据返回，不访问目标。
     *
     * @param document 正文文档
     * @param page 当前分页
     * @param limit 最多返回的链接数量
     * @return 与本页相交的链接
     * @author Joker.X
     */
    fun linksForPage(
        document: WebPageDocument,
        page: WebPageContentPage,
        limit: Int = MAX_PAGE_LINKS,
    ): List<WebPageLink> {
        val html = document.format == "html"
        return document.links.asSequence()
            .filter { link ->
                if (html) {
                    val marker = "[" + link.id + "]"
                    var position = document.content.indexOf(marker)
                    while (position >= 0) {
                        val end = position + marker.length
                        if (position < page.nextOffsetChars && end > page.offsetChars) return@filter true
                        position = document.content.indexOf(marker, end)
                    }
                    false
                } else {
                    val start = (page.offsetChars - link.url.length + 1).coerceAtLeast(0)
                    val position = document.content.indexOf(link.url, start)
                    position >= 0 && position < page.nextOffsetChars &&
                        position + link.url.length > page.offsetChars
                }
            }
            .take(limit)
            .toList()
    }

    /**
     * 抓取并解析一次网页。
     *
     * @param requestedUrl 已校验的请求地址
     * @param timeoutSeconds 超时秒数
     * @param ensureActive 取消检查
     * @return 网页快照
     * @author Joker.X
     */
    private fun fetchSnapshot(
        requestedUrl: String,
        timeoutSeconds: Int,
        ensureActive: () -> Unit,
    ): Snapshot {
        val response = transport.get(
            rawUrl = requestedUrl,
            timeoutSeconds = timeoutSeconds,
            ensureActive = ensureActive,
        )
        requireSuccess(response)
        val decoded = WebResponseDecoder.decode(response)
        ensureActive()
        val document = WebPageContent.extract(
            text = decoded.text,
            contentType = decoded.contentType,
            finalUrl = response.finalUrl,
            sourceTruncated = response.truncated,
            ensureActive = ensureActive,
        )
        val retained = if (decoded.lossy) {
            document.copy(
                truncated = true,
                truncationReasons = document.truncationReasons + WebPageContent.REASON_DECODING_LOSSY,
            )
        } else {
            document
        }
        return Snapshot(
            document = retained,
            requestedUrl = response.requestedUrl,
            status = response.status,
            charset = decoded.charset,
            decodingLossy = decoded.lossy,
            fetchedAtMillis = System.currentTimeMillis(),
        )
    }

    /**
     * 保存快照并按数量与字符总量淘汰旧快照。
     *
     * @param id 快照标识
     * @param snapshot 快照
     * @author Joker.X
     */
    private fun retain(id: String, snapshot: Snapshot) {
        synchronized(snapshotLock) {
            snapshots[id] = snapshot
            while (snapshots.size > maxSnapshots ||
                snapshots.values.sumOf { value -> value.document.content.length } > maxRetainedChars
            ) {
                val oldest = snapshots.keys.firstOrNull() ?: break
                snapshots.remove(oldest)
            }
        }
    }

    /**
     * 校验响应状态码。
     *
     * @param response 网页响应
     * @throws WebToolException 状态码不在 2xx 范围时
     * @author Joker.X
     */
    private fun requireSuccess(response: WebHttpResponse) {
        if (response.status in 200..299) return
        val code = when (response.status) {
            401, 403 -> "WEB_ACCESS_DENIED"
            404 -> "WEB_NOT_FOUND"
            429 -> "WEB_RATE_LIMITED"
            else -> "WEB_HTTP_ERROR"
        }
        throw WebToolException(code, "网页请求失败（HTTP " + response.status + "）", response.status)
    }

    /** 运行时常量。 */
    companion object {

        /** 快照默认有效期。 */
        const val DEFAULT_SNAPSHOT_TTL_MILLIS = 10 * 60 * 1000L

        /** 快照数量上限。 */
        const val DEFAULT_MAX_SNAPSHOTS = 4

        /** 快照保留字符总量上限。 */
        const val DEFAULT_MAX_RETAINED_CHARS = 400_000

        /** 单页字符下限。 */
        const val MIN_PAGE_CHARS = 1_000

        /** 单页返回链接数量上限。 */
        const val MAX_PAGE_LINKS = 20

        /** 快照标识长度上限。 */
        const val MAX_DOCUMENT_ID_CHARS = 128
    }
}
