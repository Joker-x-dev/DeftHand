package com.joker.defthand.feature.ai.impl.runtime.web

import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页地址校验。
 *
 * 只接受完整的 HTTP(S) 地址：拒绝空地址、超长地址、控制字符、缺失 scheme、非 HTTP(S) scheme
 * （file、javascript、content、data 等）、内嵌用户名或密码，以及无法解析的主机。
 * 校验结果是 OkHttp 规范化后的地址，作为后续请求与快照缓存的唯一来源。
 *
 * @author Joker.X
 */
internal object WebUrlValidator {

    /** 地址长度上限。 */
    const val MAX_URL_LENGTH = 8_192

    /** 允许的 scheme。 */
    private val ALLOWED_SCHEMES = setOf("http", "https")

    /**
     * 校验并规范化网页地址。
     *
     * @param raw 调用方提供的地址
     * @return 去掉 fragment 后的规范化地址
     * @throws WebToolException 地址为空、非法或 scheme 不在允许范围时
     * @author Joker.X
     */
    fun validate(raw: String): HttpUrl {
        val text = raw.trim()
        if (text.isEmpty()) fail("网址不能为空")
        if (text.length > MAX_URL_LENGTH) fail("网址超过 " + MAX_URL_LENGTH + " 个字符")
        if (text.any { character -> character.isISOControl() }) fail("网址包含控制字符")
        val scheme = text.substringBefore(':', missingDelimiterValue = "").lowercase(Locale.ROOT)
        if (scheme.isEmpty()) fail("网址缺少 scheme，请使用完整的 http(s) 地址")
        if (scheme !in ALLOWED_SCHEMES) {
            fail("只支持 http 与 https 网址，" + scheme + " 协议被拒绝")
        }
        val parsed = text.toHttpUrlOrNull()
            ?: fail("网址无法解析为合法的 HTTP(S) 地址")
        if (parsed.host.isBlank()) fail("网址缺少有效主机名")
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            fail("不接受包含用户名或密码的网址")
        }
        val normalized = parsed.newBuilder().fragment(null).build()
        if (normalized.toString().length > MAX_URL_LENGTH) fail("规范化后的网址超过长度限制")
        return normalized
    }

    /**
     * 判断地址是否为允许访问的 HTTP(S) 地址。
     *
     * @param raw 待判断地址
     * @return 校验通过时为 true
     * @author Joker.X
     */
    fun isAllowed(raw: String): Boolean = runCatching { validate(raw) }.isSuccess

    /**
     * 抛出地址非法失败。
     *
     * @param message 失败说明
     * @author Joker.X
     */
    private fun fail(message: String): Nothing =
        throw WebToolException("WEB_INVALID_URL", message)
}
