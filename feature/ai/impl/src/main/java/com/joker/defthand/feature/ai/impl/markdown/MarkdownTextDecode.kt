package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.AnnotatedString

/**
 * 处理 CommonMark 反斜杠转义与 HTML 实体。
 *
 * 解析器把它们保留在文本叶子里，需要在渲染前还原；库自带的转换器输出的是 HTML 转义文本，
 * 不适合直接显示。
 *
 * @param text 原始文本
 * @return 还原后的文本
 * @author Joker.X
 */
internal fun decodeMarkdownText(text: String): String {
    if ('\\' !in text && '&' !in text) return text
    val out = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '\\' && index + 1 < text.length && text[index + 1] in ESCAPABLE) {
            out.append(text[index + 1])
            index += 2
            continue
        }
        if (char == '&') {
            val end = text.indexOf(';', index)
            val decoded = if (end in index + 2..index + 10) decodeEntity(text.substring(index + 1, end)) else null
            if (decoded != null) {
                out.append(decoded)
                index = end + 1
                continue
            }
        }
        out.append(char)
        index += 1
    }
    return out.toString()
}

/**
 * 解码单个 HTML 实体。
 *
 * @param name 实体名，不含首尾符号
 * @return 解码结果，未知实体为 null
 * @author Joker.X
 */
private fun decodeEntity(name: String): String? = when {
    name.startsWith("#x", ignoreCase = true) -> name.substring(2).toIntOrNull(16)?.toCodePointString()
    name.startsWith("#") -> name.substring(1).toIntOrNull()?.toCodePointString()
    else -> NAMED_ENTITIES[name]
}

/**
 * 把码点转换为字符串。
 *
 * @return 合法码点对应的字符串，非法码点为 null
 * @author Joker.X
 */
private fun Int.toCodePointString(): String? =
    takeIf { Character.isValidCodePoint(it) && it != 0 }?.let { String(Character.toChars(it)) }

/** 可被反斜杠转义的字符集合。 */
private const val ESCAPABLE = "!\"#$%&'()*+,-./:;<=>?@[\\]^\u0060{|}~"

/** 聊天输出中常见的命名实体。 */
private val NAMED_ENTITIES = mapOf(
    "amp" to "&",
    "lt" to "<",
    "gt" to ">",
    "quot" to "\"",
    "apos" to "'",
    "nbsp" to " ",
    "copy" to "©",
    "reg" to "®",
    "trade" to "™",
    "hellip" to "…",
    "mdash" to "—",
    "ndash" to "–",
    "times" to "×",
    "middot" to "·",
)

/**
 * 只放行明确安全的链接协议，其余 scheme 作为普通文字显示。
 *
 * @param url 原始地址
 * @return 通过校验的地址，不通过时为 null
 * @author Joker.X
 */
internal fun safeLinkUrl(url: String): String? {
    val trimmed = url.trim()
    val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()
    return trimmed.takeIf { scheme in SAFE_LINK_SCHEMES }
}

/** 允许交给系统打开的链接协议。 */
private val SAFE_LINK_SCHEMES = setOf("http", "https", "mailto")

/**
 * 去掉富文本尾部的空白字符。
 *
 * @return 去掉尾部空白后的富文本
 * @author Joker.X
 */
internal fun AnnotatedString.trimTrailingMarkdownWhitespace(): AnnotatedString {
    var end = length
    while (end > 0 && text[end - 1].isWhitespace()) end -= 1
    return if (end == length) this else subSequence(0, end)
}
