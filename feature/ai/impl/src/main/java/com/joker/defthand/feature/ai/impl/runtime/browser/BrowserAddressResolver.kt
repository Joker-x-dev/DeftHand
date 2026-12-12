package com.joker.defthand.feature.ai.impl.runtime.browser

import java.util.Locale

/**
 * 浏览器地址栏输入解析。
 *
 * 地址栏接受完整 HTTP(S) 地址，也接受省略 scheme 的主机名或路径并补全为 https。
 * 显式写了其他 scheme（file、javascript、content 等）时返回 null，由页面拒绝导航；
 * 工具侧的 browser_use 仍按原始 URL 校验，不经过本解析。
 *
 * @author Joker.X
 */
internal object BrowserAddressResolver {

    /** 显式 scheme 识别规则。 */
    private val SCHEME_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

    /**
     * 解析地址栏输入。
     *
     * @param input 用户输入
     * @return 可导航地址，空输入或非 HTTP(S) scheme 时为 null
     * @author Joker.X
     */
    fun resolve(input: String): String? {
        val value = input.trim()
        if (value.isEmpty()) return null
        if (SCHEME_PATTERN.containsMatchIn(value)) {
            val scheme = value.substringBefore(':').lowercase(Locale.ROOT)
            return value.takeIf { scheme == "http" || scheme == "https" }
        }
        return "https://" + value
    }
}
