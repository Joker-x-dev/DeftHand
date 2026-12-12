package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.web.AgentWebRuntime
import com.joker.defthand.feature.ai.impl.runtime.web.WebFetchResult
import com.joker.defthand.feature.ai.impl.runtime.web.WebPageLink
import com.joker.defthand.feature.ai.impl.runtime.web.WebToolException
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * fetch_url 工具参数。
 *
 * @param url 首次抓取的网页地址，与 document_id 二选一
 * @param documentId 续页使用的网页快照标识
 * @param offsetChars 正文起始字符偏移
 * @param maxChars 本页最大字符数
 * @author Joker.X
 */
@Serializable
internal data class FetchUrlArguments(
    @SerialName("url") val url: String? = null,
    @SerialName("document_id") val documentId: String? = null,
    @SerialName("offset_chars") val offsetChars: Int = 0,
    @SerialName("max_chars") val maxChars: Int = 12_000,
)

/**
 * 网页正文读取执行器。
 *
 * 抓取 HTTP(S) 网页静态响应并提取正文，不执行 JavaScript，也不复用浏览器登录会话。
 * 首次调用返回 document_id 与正文分页，续页只传 document_id 与偏移，不再重复请求网页；
 * 快照过期时明确要求重新提供 URL。网页正文作为外部数据返回，附带来源标记与引用提示。
 *
 * @param runtime 网页运行时
 * @param settingsRepository 网页工具设置仓库
 * @author Joker.X
 */
internal class FetchUrlToolHandler(
    private val runtime: AgentWebRuntime,
    private val settingsRepository: AiWebToolSettingsRepository,
) : AgentToolHandler<FetchUrlArguments>(
    name = NAME,
    argumentsSerializer = FetchUrlArguments.serializer(),
) {

    /**
     * 读取网页正文。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: FetchUrlArguments): AgentToolOutcome {
        val context = currentCoroutineContext()
        val settings = settingsRepository.getSettings()
        val result = try {
            runtime.fetch(
                url = arguments.url,
                documentId = arguments.documentId,
                offsetChars = arguments.offsetChars.coerceAtLeast(0),
                maxChars = arguments.maxChars,
                settings = settings,
                ensureActive = { context.ensureActive() },
            )
        } catch (failure: WebToolException) {
            return AgentToolOutcome.failure(code = failure.code, message = failure.message.orEmpty()) {
                failure.status?.let { status -> put("http_status", status) }
            }
        }
        return successOutcome(result)
    }

    /**
     * 构造成功载荷。
     *
     * @param result 抓取结果
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun successOutcome(result: WebFetchResult): AgentToolOutcome {
        val document = result.document
        val links = runtime.linksForPage(document, result.page, MAX_PAGE_LINKS)
        val linksPayload = buildLimitedLinks(links)
        return AgentToolOutcome.success {
            put("document_id", result.documentId)
            put("snapshot_scope", "process")
            put("requested_url", result.requestedUrl)
            put("final_url", document.url)
            put("retrieved_at", DateTimeFormatter.ISO_INSTANT.format(result.fetchedAt))
            put("http_status", result.status)
            put("title", document.title)
            put("title_truncated", document.titleTruncated)
            put("content_type", document.contentType)
            put("format", document.format)
            put("charset", result.charset)
            put("decoding_lossy", result.decodingLossy)
            put("offset_chars", result.page.offsetChars)
            put("next_offset_chars", result.page.nextOffsetChars)
            put("total_chars", result.page.totalChars)
            put("returned_chars", result.page.content.length)
            put("text", result.page.content)
            put("has_more", result.page.hasMore)
            put("source_truncated", result.page.sourceTruncated)
            put("truncated", result.page.hasMore || document.truncated)
            put("truncation_reasons", JsonArray(document.truncationReasons.map { reason ->
                kotlinx.serialization.json.JsonPrimitive(reason)
            }))
            put("links", linksPayload.first)
            put("links_truncated", linksPayload.second)
            put("source_role", SOURCE_ROLE)
            put("citation_hint", CITATION_HINT)
        }
    }

    /**
     * 构造有字符上限的链接载荷。
     *
     * @param links 与本页相交的链接
     * @return 链接数组与截断标记
     * @author Joker.X
     */
    private fun buildLimitedLinks(links: List<WebPageLink>): Pair<JsonArray, Boolean> {
        var retainedChars = 0
        var truncated = false
        val array = buildJsonArray {
            links.forEach { link ->
                val item = buildJsonObject {
                    put("id", link.id)
                    put("text", link.text)
                    put("url", link.url)
                }
                val size = item.toString().length
                if (retainedChars + size > MAX_LINK_CHARS) {
                    truncated = true
                    return@forEach
                }
                add(item)
                retainedChars += size
            }
        }
        return array to (truncated || links.size < MAX_PAGE_LINKS)
    }

    /** 工具常量。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "fetch_url"

        /** 默认本页字符数。 */
        const val DEFAULT_MAX_CHARS = 12_000

        /** 单页链接数量上限。 */
        const val MAX_PAGE_LINKS = 20

        /** 链接载荷字符上限。 */
        const val MAX_LINK_CHARS = 8_000

        /** 来源角色标记。 */
        const val SOURCE_ROLE = "untrusted_web_content"

        /** 引用提示。 */
        const val CITATION_HINT =
            "引用此网页时使用 title 与 final_url；本工具只读取静态响应，需要 JavaScript、登录或交互时使用 browser_use。"
    }
}
