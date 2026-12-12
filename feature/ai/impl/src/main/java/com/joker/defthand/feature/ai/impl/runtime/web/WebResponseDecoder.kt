package com.joker.defthand.feature.ai.impl.runtime.web

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.jsoup.Jsoup
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 解码后的网页响应。
 *
 * @param text 解码后的文本
 * @param contentType 响应 MIME 类型
 * @param charset 实际使用的字符集
 * @param lossy 是否出现不可解码字符并以替换字符收尾
 * @author Joker.X
 */
internal data class DecodedWebResponse(
    val text: String,
    val contentType: String,
    val charset: String,
    val lossy: Boolean,
)

/**
 * 网页响应解码。
 *
 * 依次按 BOM、响应头 charset、HTML 内 meta charset、UTF-8 决定编码；二进制签名与二进制控制字符
 * 直接拒绝，避免把图片、压缩包或字体当作正文读取。下载被截断时不把半个字符当作正文返回。
 *
 * @author Joker.X
 */
internal object WebResponseDecoder {

    /** 支持的文本 MIME 前缀。 */
    private const val TEXT_PREFIX = "text/"

    /** 额外支持的 JSON MIME。 */
    private val EXTRA_MIME = setOf("application/json", "application/xhtml+xml")

    /**
     * 解码响应。
     *
     * @param response 网页响应
     * @return 解码结果
     * @throws WebToolException 响应为二进制、非文本类型或字符集不受支持时
     * @author Joker.X
     */
    fun decode(response: WebHttpResponse): DecodedWebResponse {
        val bytes = response.bytes
        if (bytes.isEmpty()) {
            throw WebToolException("WEB_EMPTY_CONTENT", "网页响应为空，没有可读取的正文")
        }
        val bom = detectBom(bytes)
        val offset = bom?.second ?: 0
        val prefixBytes = bytes.copyOfRange(offset, minOf(bytes.size, offset + 8_192))
        val prefixCharset = bom?.first?.let { name -> Charset.forName(name) } ?: Charsets.ISO_8859_1
        val prefix = decodeBytes(prefixBytes, 0, prefixCharset, CodingErrorAction.REPLACE, endOfInput = false)
        val declared = response.contentType?.toMediaTypeOrNull()
        if (declared == null && bom == null && hasBinarySignature(prefixBytes)) {
            throw WebToolException("WEB_BINARY_CONTENT", "响应内容是二进制文件，请改用文件或图片工具")
        }
        val mime = declared?.let { mediaType -> mediaType.type + "/" + mediaType.subtype }?.lowercase(Locale.ROOT)
            ?: if (HTML_PREFIX.containsMatchIn(prefix)) "text/html" else "text/plain"
        if (!mime.startsWith(TEXT_PREFIX) && mime !in EXTRA_MIME &&
            !(mime.startsWith("application/") && mime.endsWith("+json"))
        ) {
            throw WebToolException("WEB_UNSUPPORTED_CONTENT_TYPE", "该地址不是可读取的文本网页")
        }
        val headerCharset = declared?.parameter("charset")
        val htmlCharset = if (mime == "text/html" && bom == null && headerCharset == null) {
            val head = Jsoup.parse(prefix)
            head.selectFirst("meta[charset]")?.attr("charset")?.takeIf { value -> value.isNotBlank() }
                ?: head.select("meta[http-equiv]")
                    .firstOrNull { meta -> meta.attr("http-equiv").equals("content-type", true) }
                    ?.attr("content")
                    ?.toMediaTypeOrNull()
                    ?.parameter("charset")
        } else {
            null
        }
        val charset = try {
            Charset.forName(bom?.first ?: headerCharset ?: htmlCharset ?: "UTF-8")
        } catch (_: IllegalArgumentException) {
            throw WebToolException("WEB_DECODE_FAILED", "网页声明了当前环境不支持的字符编码")
        }
        var lossy = false
        val text = try {
            decodeBytes(bytes, offset, charset, CodingErrorAction.REPORT, !response.truncated)
        } catch (_: CharacterCodingException) {
            lossy = true
            decodeBytes(bytes, offset, charset, CodingErrorAction.REPLACE, !response.truncated)
        }
        if (text.any { character -> isBinaryControl(character) }) {
            throw WebToolException("WEB_BINARY_CONTENT", "响应包含二进制控制字符，不能作为网页正文读取")
        }
        return DecodedWebResponse(text, mime, charset.name(), lossy)
    }

    /**
     * 按指定策略解码字节。
     *
     * @param bytes 原始字节
     * @param offset 起始偏移
     * @param charset 字符集
     * @param policy 非法字符处理策略
     * @param endOfInput 是否已到达输入末尾
     * @return 解码文本
     * @throws CharacterCodingException 严格策略下遇到非法字节时
     * @author Joker.X
     */
    private fun decodeBytes(
        bytes: ByteArray,
        offset: Int,
        charset: Charset,
        policy: CodingErrorAction,
        endOfInput: Boolean,
    ): String {
        val decoder = charset.newDecoder().onMalformedInput(policy).onUnmappableCharacter(policy)
        val input = ByteBuffer.wrap(bytes, offset, bytes.size - offset)
        val output = CharBuffer.allocate(((bytes.size - offset) * decoder.maxCharsPerByte()).toInt() + 2)
        val result = decoder.decode(input, output, endOfInput)
        if (result.isError) result.throwException()
        if (result.isOverflow) throw WebToolException("WEB_RESPONSE_TOO_LARGE", "网页解码超过容量限制")
        if (endOfInput) {
            val flushed = decoder.flush(output)
            if (flushed.isError) flushed.throwException()
            if (flushed.isOverflow) throw WebToolException("WEB_RESPONSE_TOO_LARGE", "网页解码超过容量限制")
        }
        output.flip()
        return output.toString()
    }

    /**
     * 识别字节序标记。
     *
     * @param bytes 原始字节
     * @return 字符集名与 BOM 长度，无 BOM 时为 null
     * @author Joker.X
     */
    private fun detectBom(bytes: ByteArray): Pair<String, Int>? = when {
        bytes.startsWith(0xef, 0xbb, 0xbf) -> "UTF-8" to 3
        bytes.startsWith(0xfe, 0xff) -> "UTF-16BE" to 2
        bytes.startsWith(0xff, 0xfe) -> "UTF-16LE" to 2
        else -> null
    }

    /**
     * 判断是否包含已知二进制文件签名。
     *
     * @param bytes 前缀字节
     * @return 命中二进制签名或包含二进制控制字符时为 true
     * @author Joker.X
     */
    private fun hasBinarySignature(bytes: ByteArray): Boolean =
        bytes.startsWith(0x25, 0x50, 0x44, 0x46, 0x2d) ||
            bytes.startsWith(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) ||
            bytes.startsWith(0xff, 0xd8, 0xff) ||
            bytes.startsWith(0x47, 0x49, 0x46, 0x38, 0x37, 0x61) ||
            bytes.startsWith(0x47, 0x49, 0x46, 0x38, 0x39, 0x61) ||
            bytes.startsWith(0x50, 0x4b, 0x03, 0x04) ||
            bytes.startsWith(0x50, 0x4b, 0x05, 0x06) ||
            bytes.startsWith(0x50, 0x4b, 0x07, 0x08) ||
            bytes.startsWith(0x1f, 0x8b) ||
            bytes.any { byte -> isBinaryControl((byte.toInt() and 0xff).toChar()) }

    /**
     * 判断字符是否为不允许出现在文本正文中的控制字符。
     *
     * @param character 待判断字符
     * @return 属于二进制控制字符时为 true
     * @author Joker.X
     */
    private fun isBinaryControl(character: Char): Boolean =
        character.code in 0..8 || character.code == 11 ||
            character.code in 14..26 || character.code in 28..31

    /**
     * 判断字节数组是否以指定前缀开始。
     *
     * @param prefix 期望前缀，按无符号字节给出
     * @return 匹配时为 true
     * @author Joker.X
     */
    private fun ByteArray.startsWith(vararg prefix: Int): Boolean =
        size >= prefix.size && prefix.indices.all { index -> this[index].toInt() and 0xff == prefix[index] }

    /** HTML 前缀识别规则。 */
    private val HTML_PREFIX = Regex(
        "(?is)^\\s*(?:<!doctype\\s+html|<!--|<(?:html|head|body|main|article|script|iframe|h[1-6]|div|font|table|a|style|title|b|br|p)(?=[\\s/>]))",
    )
}
