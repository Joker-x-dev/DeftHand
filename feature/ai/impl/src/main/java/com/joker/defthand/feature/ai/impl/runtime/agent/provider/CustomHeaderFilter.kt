package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import okhttp3.Headers

/**
 * 自定义请求头的安全管理。
 *
 * 用户填写的自定义请求头直接并入真实请求，因此必须过滤会破坏 HTTP 协议或由框架统一管理的
 * 名称，避免出现非法报文；写日志时对承载凭据的名称脱敏。
 *
 * @author Joker.X
 */
internal object CustomHeaderFilter {

    /** 禁止用户手动设置的名称，全部小写。 */
    private val FORBIDDEN_NAMES = setOf(
        "host",
        "content-length",
        "connection",
        "transfer-encoding",
        "content-encoding",
        "accept-encoding",
        "expect",
        "keep-alive",
        "proxy-connection",
        "upgrade",
        "authorization",
        "x-api-key",
        "x-goog-api-key",
        "anthropic-version",
    )

    /** 日志中需要脱敏的名称，全部小写。 */
    private val SENSITIVE_NAMES = setOf(
        "authorization",
        "x-api-key",
        "x-goog-api-key",
        "api-key",
    )

    /** 合法的 HTTP 字段名取值。 */
    private val HEADER_NAME_PATTERN = Regex("[!#\\x24%&'*+.^_`|~0-9A-Za-z-]+")

    /**
     * 判断名称是否禁止用户设置。
     *
     * @param name 请求头名称
     * @return 空名称或系统管理名称时为 true
     * @author Joker.X
     */
    fun isForbidden(name: String): Boolean =
        name.trim().isBlank() || name.trim().lowercase() in FORBIDDEN_NAMES

    /**
     * 过滤非法请求头。
     *
     * @param headers 用户声明的请求头
     * @return 仅保留可安全设置的部分
     * @author Joker.X
     */
    fun sanitize(headers: List<ProviderCustomHeader>): List<ProviderCustomHeader> =
        headers.filterNot { isForbidden(it.name) }

    /**
     * 校验用户声明的请求头。
     *
     * @param headers 用户声明的请求头
     * @return 校验失败说明，全部合法时为 null
     * @author Joker.X
     */
    fun validationError(headers: List<ProviderCustomHeader>): String? {
        val names = mutableSetOf<String>()
        headers.forEachIndexed { index, header ->
            val name = header.name.trim()
            val prefix = "第 ${index + 1} 个请求头"
            if (isForbidden(name)) return "${prefix}名称为空或由系统管理"
            if (!name.matches(HEADER_NAME_PATTERN)) return "${prefix}名称包含无效字符"
            if (header.value.any { it != '\t' && it !in ' '..'~' }) {
                return "${prefix}值只能包含可打印的 ASCII 字符或制表符"
            }
            if (!names.add(name.lowercase())) return "${prefix}名称重复（不区分大小写）"
        }
        return null
    }

    /**
     * 把自定义请求头并入请求头构建器。
     *
     * 同名请求头以后出现的声明覆盖先出现的声明。
     *
     * @param builder 请求头构建器
     * @param headers 用户声明的请求头
     * @author Joker.X
     */
    fun mergeInto(builder: Headers.Builder, headers: List<ProviderCustomHeader>) {
        sanitize(headers).forEach { header ->
            builder.set(header.name.trim(), header.value)
        }
    }

    /**
     * 生成可写日志的请求头投影。
     *
     * @param headers 用户声明的请求头
     * @return 名值与脱敏后的值序列
     * @author Joker.X
     */
    fun redactForLog(headers: List<ProviderCustomHeader>): List<Pair<String, String>> =
        sanitize(headers).map { header ->
            val nameLower = header.name.lowercase()
            val value = if (nameLower in SENSITIVE_NAMES) "***" else header.value
            header.name to value
        }
}
