package com.joker.defthand.feature.ai.impl.runtime.web

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * HTML 正文提取结果。
 *
 * @param title 页面标题
 * @param content 正文文本
 * @param links 正文中的链接
 * @param contentTruncated 正文是否被截断
 * @param linksTruncated 链接是否被截断
 * @param titleTruncated 标题是否被截断
 * @author Joker.X
 */
internal data class HtmlPageExtraction(
    val title: String?,
    val content: String,
    val links: List<WebPageLink>,
    val contentTruncated: Boolean,
    val linksTruncated: Boolean,
    val titleTruncated: Boolean,
)

/**
 * HTML 解析与正文提取。
 *
 * 先移除脚本、样式、导航、表单等噪声节点，再优先从 main/article 提取，缺失时回落到整个 body。
 * 段落、列表、表格单元格与换行按语义插入分隔，链接以编号引用形式内联，图片只保留 alt 文本。
 * 解析使用 jsoup，只处理静态 HTML，不执行脚本。
 *
 * @author Joker.X
 */
internal object HtmlPageContent {

    /** 段落级标签。 */
    private val PARAGRAPH_TAGS = setOf(
        "p", "div", "section", "article", "main", "h1", "h2", "h3", "h4", "h5", "h6",
        "blockquote", "pre", "figure", "table",
    )

    /** 行级标签。 */
    private val LINE_TAGS = setOf("li", "ul", "ol", "tr", "dl", "dt", "dd", "figcaption", "hr")

    /** 需要整体移除的噪声选择器。 */
    private const val NOISE_SELECTORS = "script, style, noscript, template, iframe, object, embed, svg, canvas, " +
        "nav, aside, form, button, input, select, textarea, [hidden], [aria-hidden=true], " +
        "[role=navigation], [role=banner], [role=complementary], body > header, body > footer"

    /**
     * 提取 HTML 正文。
     *
     * @param html HTML 文本
     * @param baseUrl 页面地址，用于解析相对链接
     * @param ensureActive 取消检查
     * @return 提取结果
     * @author Joker.X
     */
    fun extract(
        html: String,
        baseUrl: String,
        ensureActive: () -> Unit,
    ): HtmlPageExtraction {
        ensureActive()
        val document = Jsoup.parse(html, baseUrl)
        ensureActive()
        val titleText = document.title().ifBlank {
            document.select("meta[property=og:title]").firstOrNull()?.attr("content").orEmpty()
        }.trim()
        document.select(NOISE_SELECTORS).remove()
        val body = document.body()
        val primary = body.select("main, [role=main]").firstOrNull()?.takeIf { element -> element.text().isNotBlank() }
            ?: body.select("article").firstOrNull()?.takeIf { element -> element.text().isNotBlank() }
            ?: body
        val title = titleText.ifBlank { primary.select("h1").firstOrNull()?.text().orEmpty() }
        val links = WebPageLinks()
        val output = HtmlTextBuffer(WebPageContent.MAX_CONTENT_CHARS)
        var preformattedDepth = 0
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                ensureActive()
                when (node) {
                    is TextNode -> output.appendText(node.wholeText, preformattedDepth > 0)
                    is Element -> {
                        val tag = node.normalName()
                        if (tag in PARAGRAPH_TAGS) {
                            output.lineBreak(2)
                        } else if (tag in LINE_TAGS) {
                            output.lineBreak(1)
                        }
                        when (tag) {
                            "pre" -> preformattedDepth++
                            "br" -> output.lineBreak(1)
                            "li" -> output.appendToken("- ")
                            "img" -> node.attr("alt").takeIf { value -> value.isNotBlank() }?.let { alt ->
                                output.appendText("[图片：" + alt + "]", false)
                            }
                        }
                    }
                }
            }

            override fun tail(node: Node, depth: Int) {
                ensureActive()
                if (node !is Element) return
                val tag = node.normalName()
                when (tag) {
                    "a" -> {
                        val label = node.text().ifBlank {
                            node.attr("aria-label").ifBlank { node.attr("title") }
                        }
                        links.add(node.absUrl("href"), label)?.let { link ->
                            output.appendToken(" [" + link.id + "]")
                        }
                    }
                    "pre" -> preformattedDepth--
                    "td", "th" -> output.appendToken(" | ")
                }
                if (tag in PARAGRAPH_TAGS) {
                    output.lineBreak(2)
                } else if (tag in LINE_TAGS) {
                    output.lineBreak(1)
                }
            }
        }, primary)
        ensureActive()
        return HtmlPageExtraction(
            title = takeCompleteCharacters(title, WebPageContent.MAX_TITLE_CHARS).takeIf { value -> value.isNotEmpty() },
            content = output.content(),
            links = links.items,
            contentTruncated = output.truncated,
            linksTruncated = links.truncated,
            titleTruncated = title.length > WebPageContent.MAX_TITLE_CHARS,
        )
    }
}

/**
 * 正文文本缓冲。
 *
 * 折叠连续空白、控制换行数量，并在达到字符上限时置位 truncated；所有追加都保证不切断代理对。
 *
 * @param limit 字符上限
 * @author Joker.X
 */
private class HtmlTextBuffer(private val limit: Int) {

    /** 正文缓冲。 */
    private val text = StringBuilder()

    /** 是否有待插入的空格。 */
    private var pendingSpace = false

    /** 是否已触发截断。 */
    var truncated: Boolean = false
        private set

    /**
     * 追加普通文本。
     *
     * @param value 文本片段
     * @param preformatted 是否处于预格式化上下文
     * @author Joker.X
     */
    fun appendText(value: String, preformatted: Boolean) {
        if (truncated) return
        if (preformatted) {
            appendToken(value)
            return
        }
        var index = 0
        while (index < value.length) {
            val character = value[index]
            if (character.isWhitespace() || character == '\u00a0') {
                pendingSpace = true
                index++
                continue
            }
            if (pendingSpace && text.isNotEmpty() && !text.last().isWhitespace()) appendToken(" ")
            pendingSpace = false
            val width = if (character.isHighSurrogate() && index + 1 < value.length &&
                value[index + 1].isLowSurrogate()
            ) {
                2
            } else {
                1
            }
            if (text.length + width > limit) {
                truncated = true
                return
            }
            text.append(value, index, index + width)
            index += width
        }
    }

    /**
     * 追加原文片段。
     *
     * @param value 文本片段
     * @author Joker.X
     */
    fun appendToken(value: String) {
        if (truncated) return
        pendingSpace = false
        val retained = takeCompleteCharacters(value, (limit - text.length).coerceAtLeast(0))
        text.append(retained)
        if (retained.length < value.length) truncated = true
    }

    /**
     * 追加换行，合并多余空行。
     *
     * @param count 期望换行数量
     * @author Joker.X
     */
    fun lineBreak(count: Int) {
        if (truncated) return
        pendingSpace = false
        while (text.isNotEmpty() && (text.last() == ' ' || text.last() == '\t')) {
            text.setLength(text.length - 1)
        }
        if (text.isEmpty()) return
        var existing = 0
        var index = text.lastIndex
        while (index >= 0 && text[index] == '\n') {
            existing++
            index--
        }
        repeat((count - existing).coerceAtLeast(0)) {
            if (text.length < limit) text.append('\n')
        }
    }

    /**
     * 读取正文。
     *
     * @return 去除首尾换行的正文
     * @author Joker.X
     */
    fun content(): String = text.toString().trim('\n', '\r')
}
