package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 本地 MCP 服务的网络来源、Host、令牌与失败限速判定。
 *
 * 纯 JVM 逻辑，不依赖 Android API，便于以真实 socket 与可控时钟覆盖访问控制。
 *
 * @param token 读取当前有效访问令牌，未生成时为 null
 * @param lanEnabled 是否允许局域网来源
 * @param clock 当前时间毫秒数，测试可替换
 * @author Joker.X
 */
internal class McpServerAccess(
    private val token: () -> String?,
    private val lanEnabled: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** 访问判定结果。 */
    sealed interface Decision {

        /** 校验通过。 */
        data object Allowed : Decision

        /** 校验失败，携带 HTTP 状态码、说明与附加响应头。 */
        data class Denied(
            /** 应返回的 HTTP 状态码。 */
            val status: Int,
            /** 面向客户端的原因说明。 */
            val message: String,
            /** 附加响应头，例如鉴权挑战与重试等待时间。 */
            val headers: Map<String, String> = emptyMap(),
        ) : Decision
    }

    /** 单个来源地址的失败窗口与封禁截止时间。 */
    private class FailureWindow(
        /** 窗口起始时间。 */
        var startedAt: Long,
        /** 窗口内失败次数。 */
        var count: Int,
        /** 封禁截止时间。 */
        var blockedUntil: Long = 0,
    )

    /** 按来源地址记录的失败窗口。 */
    private val failures = ConcurrentHashMap<String, FailureWindow>()

    /**
     * 判定一次请求是否允许进入协议处理。
     *
     * @param request 已解析的 HTTP 请求
     * @return 允许或拒绝决定
     */
    fun check(request: McpHttpRequest): Decision {
        val remote = request.remoteAddress
        if (!remote.isLoopbackAddress && !(lanEnabled() && isPrivateNetwork(remote))) {
            return Decision.Denied(403, "Remote address not allowed")
        }
        // 浏览器发起的请求都会带 Origin，MCP 客户端不需要；一律拒绝可阻断 DNS rebinding 与网页跨站调用
        if (request.header("origin") != null) return Decision.Denied(403, "Origin not allowed")
        if (!lanEnabled() && !isLoopbackHost(request.header("host"))) {
            return Decision.Denied(403, "Host not allowed")
        }
        val key = remote.hostAddress.orEmpty()
        val now = clock()
        failures[key]?.let { window ->
            if (window.blockedUntil > now) {
                val retryAfter = ((window.blockedUntil - now + 999) / 1000).coerceAtLeast(1)
                return Decision.Denied(429, "Too many failed attempts", mapOf("Retry-After" to retryAfter.toString()))
            }
        }
        val expected = token()?.takeIf { it.isNotBlank() }
            ?: return Decision.Denied(503, "Server token unavailable")
        val presented = request.header("authorization")
            ?.takeIf { it.regionMatches(0, BEARER_PREFIX, 0, BEARER_PREFIX.length, ignoreCase = true) }
            ?.substring(BEARER_PREFIX.length)
            ?.trim()
            .orEmpty()
        // 常量时间比较，避免逐字节比较的耗时差异泄露令牌前缀
        if (!MessageDigest.isEqual(presented.toByteArray(), expected.toByteArray())) {
            recordFailure(key, now)
            return Decision.Denied(401, "Invalid or missing bearer token", mapOf("WWW-Authenticate" to "Bearer"))
        }
        failures.remove(key)
        return Decision.Allowed
    }

    /**
     * 记录一次鉴权失败并按窗口节奏触发封禁。
     *
     * @param key 来源地址键
     * @param now 当前时间毫秒数
     */
    private fun recordFailure(key: String, now: Long) {
        if (failures.size > MAX_TRACKED_ADDRESSES) failures.clear()
        val window = failures.getOrPut(key) { FailureWindow(now, 0) }
        synchronized(window) {
            if (now - window.startedAt > FAILURE_WINDOW_MS) {
                window.startedAt = now
                window.count = 0
            }
            window.count++
            if (window.count >= MAX_FAILURES) {
                window.blockedUntil = now + BLOCK_MS
                window.count = 0
                window.startedAt = now
            }
        }
    }

    companion object {
        /** Bearer 鉴权方案前缀。 */
        private const val BEARER_PREFIX = "Bearer "
        /** 失败计数窗口毫秒数。 */
        private const val FAILURE_WINDOW_MS = 60_000L
        /** 触发封禁的失败次数。 */
        private const val MAX_FAILURES = 10
        /** 单次封禁毫秒数。 */
        private const val BLOCK_MS = 60_000L
        /** 同时记录的来源地址上限。 */
        private const val MAX_TRACKED_ADDRESSES = 1024

        /**
         * 判断地址是否属于允许局域网访问的私有网络或回环地址。
         *
         * 私有网段、链路本地、回环、100.64.0.0/10 运营商级 NAT 与 fc00::/7 唯一本地地址均视为可访问来源。
         *
         * @param address 对端地址
         * @return 属于私有或回环网段时为 true
         */
        fun isPrivateNetwork(address: InetAddress): Boolean {
            if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress) return true
            val bytes = address.address
            return when (address) {
                // 100.64.0.0/10：运营商级 NAT，也是组网工具的常见地址段
                is Inet4Address -> (bytes[0].toInt() and 0xff) == 100 && (bytes[1].toInt() and 0xc0) == 64
                // fc00::/7：IPv6 唯一本地地址
                is Inet6Address -> (bytes[0].toInt() and 0xfe) == 0xfc
                else -> false
            }
        }

        /**
         * 判断 Host 请求头是否只指向本机回环地址。
         *
         * @param host Host 请求头取值
         * @return 为 127.0.0.1、localhost 或 [::1]（可带端口）时为 true
         */
        fun isLoopbackHost(host: String?): Boolean {
            val name = host?.trim()?.lowercase() ?: return false
            val hostname = if (name.startsWith("[")) name.substringBefore(']') + "]" else name.substringBefore(':')
            return hostname == "127.0.0.1" || hostname == "localhost" || hostname == "[::1]"
        }
    }
}
