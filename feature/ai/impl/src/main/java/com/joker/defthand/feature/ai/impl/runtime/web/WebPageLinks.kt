package com.joker.defthand.feature.ai.impl.runtime.web

import java.net.URI
import java.net.URISyntaxException
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页链接收集器。
 *
 * 按地址去重，只保留 HTTP(S) 且有 authority 的链接；数量、单条地址长度、单条文本长度与总量
 * 都有上限，超出时置位 truncated 而不是无限追加。链接只作为来源数据返回，不访问目标。
 *
 * @author Joker.X
 */
internal class WebPageLinks {

    /** 地址到链接的映射，保持发现顺序。 */
    private val byUrl = linkedMapOf<String, WebPageLink>()

    /** 已保留的地址与文本字符数。 */
    private var retainedChars = 0

    /** 链接是否被截断。 */
    var truncated: Boolean = false
        private set

    /** 已保留的链接列表。 */
    val items: List<WebPageLink> get() = byUrl.values.toList()

    /**
     * 添加一条链接。
     *
     * @param url 链接地址
     * @param label 链接文本
     * @return 已保留的链接，被拒绝或已存在时返回既有条目或 null
     * @author Joker.X
     */
    fun add(url: String, label: String): WebPageLink? {
        if (url.isBlank() || url.any { character -> character.isWhitespace() || character.isISOControl() }) {
            return null
        }
        val parsed = try {
            URI(url)
        } catch (_: URISyntaxException) {
            return null
        }
        if ((!parsed.scheme.equals("http", true) && !parsed.scheme.equals("https", true)) ||
            parsed.rawAuthority.isNullOrBlank()
        ) {
            return null
        }
        byUrl[url]?.let { existing -> return existing }
        val text = takeCompleteCharacters(
            label.replace(WHITESPACE, " ").trim().ifBlank { url },
            WebPageContent.MAX_LINK_TEXT_CHARS,
        )
        if (url.length > WebPageContent.MAX_LINK_URL_CHARS ||
            byUrl.size >= WebPageContent.MAX_LINKS ||
            retainedChars + url.length + text.length > WebPageContent.MAX_LINK_TOTAL_CHARS
        ) {
            truncated = true
            return null
        }
        return WebPageLink(byUrl.size + 1, text, url).also { link ->
            byUrl[url] = link
            retainedChars += url.length + text.length
        }
    }

    /**
     * 从纯文本中提取链接。
     *
     * @param text 纯文本正文
     * @param ensureActive 取消检查
     * @author Joker.X
     */
    fun addPlainTextLinks(text: String, ensureActive: () -> Unit) {
        for (match in HTTP_URL.findAll(text)) {
            ensureActive()
            var url = match.value.trimEnd('.', ',', ';', '!', '。', '，', '；', '！')
            var end = url.length
            for ((closing, opening) in CLOSING_PAIRS) {
                var extra = url.count { character -> character == closing } - url.count { character -> character == opening }
                while (end > 0 && url[end - 1] == closing && extra > 0) {
                    end--
                    extra--
                }
            }
            url = url.substring(0, end)
            add(url, url)
            if (truncated) break
        }
    }

    /** 链接收集常量。 */
    private companion object {

        /** 空白压缩规则。 */
        val WHITESPACE = Regex("\\s+")

        /** 纯文本中的 HTTP(S) 地址规则。 */
        val HTTP_URL = Regex(
            "https?://[^\\s<>\"，。；！、\\u0000-\\u001f]+",
            RegexOption.IGNORE_CASE,
        )

        /** 成对括号，用于去掉地址末尾多余的闭括号。 */
        val CLOSING_PAIRS = listOf(')' to '(', ']' to '[', '}' to '{')
    }
}
