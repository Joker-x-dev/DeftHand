package com.joker.defthand.feature.ai.impl.runtime.web

import java.util.Locale
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页中的一条链接。
 *
 * 链接只作为来源数据返回，工具不访问链接目标。
 *
 * @param id 正文中的引用编号
 * @param text 链接文本
 * @param url 绝对地址
 * @author Joker.X
 */
internal data class WebPageLink(
    val id: Int,
    val text: String,
    val url: String,
)

/**
 * 提取后的网页正文。
 *
 * content 已去除脚本、样式、导航等噪声节点，并按 [WebPageContent.MAX_CONTENT_CHARS] 截断；
 * truncated 与 truncationReasons 记录截断来源，供模型判断是否需要续页或改用浏览器。
 *
 * @param url 最终地址
 * @param title 页面标题
 * @param content 正文本体
 * @param contentType 原始 MIME 类型
 * @param format 正文格式，html 或 markdown/json/text
 * @param links 正文中的链接
 * @param truncated 是否发生截断
 * @param truncationReasons 截断原因
 * @param linksTruncated 链接是否被截断
 * @param titleTruncated 标题是否被截断
 * @author Joker.X
 */
internal data class WebPageDocument(
    val url: String,
    val title: String?,
    val content: String,
    val contentType: String,
    val format: String,
    val links: List<WebPageLink>,
    val truncated: Boolean,
    val truncationReasons: List<String>,
    val linksTruncated: Boolean = false,
    val titleTruncated: Boolean = false,
)

/**
 * 正文分页结果。
 *
 * @param offsetChars 本次起始字符偏移
 * @param nextOffsetChars 下次续页偏移
 * @param totalChars 正文总字符数
 * @param content 本页正文
 * @param hasMore 是否还有后续正文
 * @param sourceTruncated 源正文是否在抓取阶段被截断
 * @author Joker.X
 */
internal data class WebPageContentPage(
    val offsetChars: Int,
    val nextOffsetChars: Int,
    val totalChars: Int,
    val content: String,
    val hasMore: Boolean,
    val sourceTruncated: Boolean,
)

/**
 * 网页正文提取与分页。
 *
 * 只处理调用方提供的文本：HTML 解析不发起请求、不执行脚本，也不使用浏览器登录会话。
 * 所有输出都有字符上限，续页偏移始终落在完整 Unicode 字符边界上。
 *
 * @author Joker.X
 */
internal object WebPageContent {

    /** 参与解析的输入字符上限。 */
    const val MAX_INPUT_CHARS = 512_000

    /** 正文保留字符上限。 */
    const val MAX_CONTENT_CHARS = 200_000

    /** 单页默认返回字符上限。 */
    const val MAX_PAGE_CHARS = 16_000

    /** 链接数量上限。 */
    const val MAX_LINKS = 200

    /** 链接地址字符上限。 */
    const val MAX_LINK_URL_CHARS = 4_096

    /** 链接文本字符上限。 */
    const val MAX_LINK_TEXT_CHARS = 200

    /** 链接总量字符上限。 */
    const val MAX_LINK_TOTAL_CHARS = 24_000

    /** 标题字符上限。 */
    const val MAX_TITLE_CHARS = 512

    /** 截断原因：源响应超过抓取上限。 */
    const val REASON_SOURCE_LIMIT = "source_limit"

    /** 截断原因：输入文本超过解析上限。 */
    const val REASON_INPUT_LIMIT = "input_limit"

    /** 截断原因：正文超过保留上限。 */
    const val REASON_CONTENT_LIMIT = "content_limit"

    /** 截断原因：解码出现不可识别字符。 */
    const val REASON_DECODING_LOSSY = "decoding_lossy"

    /**
     * 按内容类型提取正文。
     *
     * @param text 已解码文本
     * @param contentType 响应 MIME 类型
     * @param finalUrl 最终地址，用于解析相对链接
     * @param sourceTruncated 源响应是否被截断
     * @param ensureActive 取消检查
     * @return 提取后的文档
     * @throws WebToolException 内容类型不受支持或正文为空时
     * @author Joker.X
     */
    fun extract(
        text: String,
        contentType: String,
        finalUrl: String,
        sourceTruncated: Boolean = false,
        ensureActive: () -> Unit = {},
    ): WebPageDocument {
        ensureActive()
        val mime = contentType.substringBefore(';').trim().lowercase(Locale.ROOT)
        val format = when {
            mime == "text/html" || mime == "application/xhtml+xml" -> "html"
            mime == "text/markdown" || mime == "text/x-markdown" -> "markdown"
            mime == "application/json" || (mime.startsWith("application/") && mime.endsWith("+json")) -> "json"
            mime.startsWith("text/") -> "text"
            else -> throw WebToolException("WEB_UNSUPPORTED_CONTENT_TYPE", "该内容类型不支持正文提取")
        }
        val reasons = mutableListOf<String>()
        if (sourceTruncated) reasons += REASON_SOURCE_LIMIT
        val input = takeCompleteCharacters(text, MAX_INPUT_CHARS)
        if (input.length < text.length) reasons += REASON_INPUT_LIMIT
        if (format == "html") {
            val extracted = HtmlPageContent.extract(input, finalUrl, ensureActive)
            if (extracted.contentTruncated) reasons += REASON_CONTENT_LIMIT
            if (extracted.content.isBlank()) {
                throw WebToolException("WEB_EMPTY_CONTENT", "网页没有可提取的正文，可能需要 JavaScript 渲染")
            }
            return WebPageDocument(
                url = finalUrl,
                title = extracted.title,
                content = extracted.content,
                contentType = mime,
                format = format,
                links = extracted.links,
                truncated = reasons.isNotEmpty(),
                truncationReasons = reasons,
                linksTruncated = extracted.linksTruncated,
                titleTruncated = extracted.titleTruncated,
            )
        }
        val content = takeCompleteCharacters(input, MAX_CONTENT_CHARS)
        if (content.length < input.length) reasons += REASON_CONTENT_LIMIT
        val links = WebPageLinks()
        links.addPlainTextLinks(content, ensureActive)
        ensureActive()
        return WebPageDocument(
            url = finalUrl,
            title = null,
            content = content,
            contentType = mime,
            format = format,
            links = links.items,
            truncated = reasons.isNotEmpty(),
            truncationReasons = reasons,
            linksTruncated = links.truncated,
        )
    }

    /**
     * 截取一页正文。
     *
     * @param document 文档
     * @param offsetChars 起始字符偏移
     * @param maxChars 本页最大字符数
     * @return 分页结果
     * @throws WebToolException 偏移非法、落在字符中间或单页上限不足一个字符时
     * @author Joker.X
     */
    fun page(
        document: WebPageDocument,
        offsetChars: Int = 0,
        maxChars: Int = MAX_PAGE_CHARS,
    ): WebPageContentPage {
        val content = document.content
        if (offsetChars !in 0..content.length || maxChars <= 0) {
            throw WebToolException("WEB_CONTENT_RANGE_INVALID", "正文分页范围无效")
        }
        if (offsetChars > 0 && offsetChars < content.length &&
            content[offsetChars].isLowSurrogate() && content[offsetChars - 1].isHighSurrogate()
        ) {
            throw WebToolException(
                "WEB_CONTENT_RANGE_INVALID",
                "正文游标位于 Unicode 字符中间，请使用上次返回的 next_offset_chars",
            )
        }
        val limit = (offsetChars.toLong() + maxChars.coerceAtMost(MAX_PAGE_CHARS))
            .coerceAtMost(content.length.toLong())
            .toInt()
        val end = completeCharacterEnd(content, limit)
        if (end == offsetChars && offsetChars < content.length) {
            throw WebToolException("WEB_CONTENT_RANGE_INVALID", "分页上限不足以返回一个完整字符")
        }
        return WebPageContentPage(
            offsetChars = offsetChars,
            nextOffsetChars = end,
            totalChars = content.length,
            content = content.substring(offsetChars, end),
            hasMore = end < content.length,
            sourceTruncated = document.truncated,
        )
    }
}

/**
 * 按完整 Unicode 字符截取文本。
 *
 * @param text 原始文本
 * @param maxChars 最大字符数
 * @return 不超过上限且不以半个代理对结尾的文本
 * @author Joker.X
 */
internal fun takeCompleteCharacters(text: String, maxChars: Int): String =
    text.substring(0, completeCharacterEnd(text, maxChars.coerceAtMost(text.length)))

/**
 * 计算不切断代理对的结束位置。
 *
 * @param text 原始文本
 * @param end 期望结束位置
 * @return 调整后的结束位置
 * @author Joker.X
 */
internal fun completeCharacterEnd(text: String, end: Int): Int =
    if (end > 0 && end < text.length && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) {
        end - 1
    } else {
        end
    }
