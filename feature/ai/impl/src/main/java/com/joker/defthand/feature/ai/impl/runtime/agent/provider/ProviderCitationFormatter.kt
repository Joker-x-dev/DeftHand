package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 服务端返回的引用标注。
 *
 * 正文偏移以字符索引表达，区间左闭右开；服务商未给出位置时偏移为 null，
 * 这类引用只能进入文末来源列表。
 *
 * @param start 引用起始字符偏移，未知时为 null
 * @param end 引用结束字符偏移，未知时为 null
 * @param url 引用地址
 * @param title 引用标题，未知时为空字符串
 * @author Joker.X
 */
internal data class ProviderCitation(
    val start: Int?,
    val end: Int?,
    val url: String,
    val title: String,
)

/**
 * 引用标注到正文的投影。
 *
 * 服务商在正文之外返回引用位置，进入对话前需要把标注渲染为 Markdown 链接：
 * 位置可用的引用就地插入角标，位置不可用的引用汇总到文末来源列表。
 * 只接受 http 与 https 地址，同地址只保留首次出现。
 *
 * @author Joker.X
 */
internal object ProviderCitationFormatter {

    /**
     * 把引用标注渲染进正文。
     *
     * @param text 正文文本
     * @param citations 引用标注
     * @return 已插入角标与来源列表的正文
     * @author Joker.X
     */
    fun apply(text: String, citations: List<ProviderCitation>): String {
        val unique = citations
            .filter { it.url.startsWith("https://") || it.url.startsWith("http://") }
            .distinctBy { it.url }
        if (unique.isEmpty()) return text

        val valid = unique.withIndex().filter { (_, citation) ->
            val end = citation.end
            val start = citation.start
            end != null && end in 0..text.length && start != null && start in 0..end
        }
        val result = StringBuilder(text)
        valid.sortedByDescending { it.value.end }.forEach { (index, citation) ->
            result.insert(
                requireNotNull(citation.end),
                " [[${index + 1}]](<${citation.url.escapeAngleUrl()}>)",
            )
        }
        val invalid = unique.filterNot(valid.map { it.value }.toSet()::contains)
        if (invalid.isNotEmpty()) {
            result.append("\n\n来源：")
            invalid.forEachIndexed { position, citation ->
                val number = unique.indexOf(citation) + 1
                val label = citation.title.ifBlank { "来源 ${position + 1}" }
                result.append("\n- [$number] [$label](<${citation.url.escapeAngleUrl()}>)")
            }
        }
        return result.toString()
    }

    /**
     * 渲染 Gemini 引用标注。
     *
     * Gemini 的偏移以 UTF-8 字节计，正文按字符索引拼接，需要先映射到字符边界；
     * 越界或落在字符内部的偏移视为未知位置。
     *
     * @param text 正文文本
     * @param annotations 引用标注数组
     * @return 已插入角标与来源列表的正文
     * @author Joker.X
     */
    fun applyByteOffsets(text: String, annotations: JsonArray): String {
        if (annotations.isEmpty()) return text
        val boundaries = mutableMapOf(0 to 0)
        var chars = 0
        var bytes = 0
        while (chars < text.length) {
            val next = chars + Character.charCount(text.codePointAt(chars))
            bytes += text.substring(chars, next).toByteArray(Charsets.UTF_8).size
            chars = next
            boundaries[bytes] = chars
        }
        val citations = annotations.mapNotNull { element ->
            val annotation = element as? JsonObject ?: return@mapNotNull null
            if (annotation.stringValue("type") != "url_citation") return@mapNotNull null
            val start = boundaryOffset(annotation, "start_index", boundaries, bytes)
            val end = boundaryOffset(annotation, "end_index", boundaries, bytes)
            ProviderCitation(
                start = start,
                end = end,
                url = annotation.stringValue("url").orEmpty(),
                title = annotation.stringValue("title").orEmpty(),
            )
        }
        return apply(text, citations)
    }

    /**
     * 换算字节偏移到字符偏移。
     *
     * @param annotation 引用标注对象
     * @param key 偏移字段名
     * @param boundaries 字节偏移到字符偏移的边界映射
     * @param totalBytes 正文总字节数
     * @return 字符偏移，越界或非整数时为 null
     * @author Joker.X
     */
    private fun boundaryOffset(
        annotation: JsonObject,
        key: String,
        boundaries: Map<Int, Int>,
        totalBytes: Int,
    ): Int? {
        val value = annotation.longValue(key) ?: annotation.intValue(key)?.toLong() ?: return null
        if (value !in 0..totalBytes.toLong()) return null
        return boundaries[value.toInt()]
    }

    /**
     * 转义 URL 中的尖括号，避免破坏 Markdown 链接。
     *
     * @return 转义后的地址
     * @author Joker.X
     */
    private fun String.escapeAngleUrl(): String = replace(">", "%3E")
}
