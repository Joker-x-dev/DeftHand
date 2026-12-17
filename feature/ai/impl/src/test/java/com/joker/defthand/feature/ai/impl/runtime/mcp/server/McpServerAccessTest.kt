package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.net.InetAddress
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 本地 MCP 服务访问控制测试。
 *
 * 覆盖来源网段、Origin 拒绝、回环 Host 校验、Bearer 常量时间鉴权、失败计数窗口与封禁恢复，
 * 以及令牌重新生成后旧令牌立即失效。
 *
 * @author Joker.X
 */
class McpServerAccessTest {

    /** 可推进的测试时钟。 */
    private var now = 1_000_000L

    /** 当前有效令牌。 */
    private var token = "dh_valid_token"

    /** 是否允许局域网来源。 */
    private var lan = false

    /** 待测访问控制。 */
    private val access = McpServerAccess(
        token = { token },
        lanEnabled = { lan },
        clock = { now },
    )

    /**
     * 构造测试请求。
     *
     * @param remote 对端地址
     * @param headers 附加请求头
     * @return 测试请求
     */
    private fun request(
        remote: InetAddress = InetAddress.getByName("127.0.0.1"),
        headers: Map<String, String> = mapOf(
            "host" to "127.0.0.1:8790",
            "authorization" to "Bearer dh_valid_token",
        ),
    ) = McpHttpRequest("POST", "/mcp", headers, ByteArray(0), remote)

    /** 合法本机请求与大小写不敏感的 Bearer 前缀均允许通过。 */
    @Test
    fun `loopback request with valid bearer is allowed`() {
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request()))
        assertEquals(
            McpServerAccess.Decision.Allowed,
            access.check(request(headers = mapOf("host" to "localhost:8790", "authorization" to "bearer   dh_valid_token  "))),
        )
        assertEquals(
            McpServerAccess.Decision.Allowed,
            access.check(request(headers = mapOf("host" to "[::1]:8790", "authorization" to "Bearer dh_valid_token"))),
        )
    }

    /** 缺失或错误令牌返回 401 并附带 Bearer 挑战。 */
    @Test
    fun `missing or invalid bearer token is rejected`() {
        val missing = assertIs<McpServerAccess.Decision.Denied>(access.check(request(headers = mapOf("host" to "127.0.0.1"))))
        assertEquals(401, missing.status)
        assertEquals("Bearer", missing.headers["WWW-Authenticate"])
        val wrong = assertIs<McpServerAccess.Decision.Denied>(
            access.check(request(headers = mapOf("host" to "127.0.0.1", "authorization" to "Bearer dh_wrong"))),
        )
        assertEquals(401, wrong.status)
    }

    /** 带 Origin 的请求一律拒绝，阻断浏览器跨站与 DNS rebinding。 */
    @Test
    fun `origin header is always rejected`() {
        val result = assertIs<McpServerAccess.Decision.Denied>(
            access.check(request(headers = mapOf(
                "host" to "127.0.0.1",
                "authorization" to "Bearer dh_valid_token",
                "origin" to "http://127.0.0.1:8790",
            ))),
        )
        assertEquals(403, result.status)
        assertEquals("Origin not allowed", result.message)
    }

    /** 仅本机模式拒绝非回环 Host，开放局域网后不再受回环限制。 */
    @Test
    fun `non loopback host is rejected unless lan is enabled`() {
        val denied = assertIs<McpServerAccess.Decision.Denied>(
            access.check(request(headers = mapOf("host" to "192.168.1.5:8790", "authorization" to "Bearer dh_valid_token"))),
        )
        assertEquals(403, denied.status)
        assertEquals("Host not allowed", denied.message)
        lan = true
        assertEquals(
            McpServerAccess.Decision.Allowed,
            access.check(request(headers = mapOf("host" to "192.168.1.5:8790", "authorization" to "Bearer dh_valid_token"))),
        )
    }

    /** 未开放局域网时私有网段来源被拒绝，开放后允许。 */
    @Test
    fun `private remote address requires lan access`() {
        val privateAddress = InetAddress.getByName("192.168.1.30")
        val denied = assertIs<McpServerAccess.Decision.Denied>(access.check(request(remote = privateAddress)))
        assertEquals(403, denied.status)
        assertEquals("Remote address not allowed", denied.message)
        lan = true
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request(remote = privateAddress)))
    }

    /** 即使开放局域网，公网来源仍然拒绝。 */
    @Test
    fun `public remote address is rejected even with lan access`() {
        lan = true
        val result = assertIs<McpServerAccess.Decision.Denied>(
            access.check(request(remote = InetAddress.getByName("8.8.8.8"))),
        )
        assertEquals(403, result.status)
    }

    /** 连续十次鉴权失败后返回 429 与 Retry-After，封禁到期后成功请求恢复。 */
    @Test
    fun `repeated auth failures are rate limited and recover after block`() {
        val bad = mapOf("host" to "127.0.0.1", "authorization" to "Bearer dh_wrong")
        repeat(9) { assertEquals(401, (access.check(request(headers = bad)) as McpServerAccess.Decision.Denied).status) }
        assertEquals(401, (access.check(request(headers = bad)) as McpServerAccess.Decision.Denied).status)
        val limited = assertIs<McpServerAccess.Decision.Denied>(access.check(request()))
        assertEquals(429, limited.status)
        assertEquals("60", limited.headers["Retry-After"])
        now += 30_000
        val stillLimited = assertIs<McpServerAccess.Decision.Denied>(access.check(request()))
        assertEquals(429, stillLimited.status)
        assertEquals("30", stillLimited.headers["Retry-After"])
        now += 30_001
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request()))
    }

    /** 失败窗口过去后计数清零，分散的失败不会累计触发封禁。 */
    @Test
    fun `failure window resets after one minute`() {
        val bad = mapOf("host" to "127.0.0.1", "authorization" to "Bearer dh_wrong")
        repeat(9) {
            assertEquals(401, (access.check(request(headers = bad)) as McpServerAccess.Decision.Denied).status)
            now += 7_000
        }
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request()))
        repeat(3) { assertEquals(401, (access.check(request(headers = bad)) as McpServerAccess.Decision.Denied).status) }
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request()))
    }

    /** 令牌不可用时返回 503，不泄露内部状态。 */
    @Test
    fun `blank token makes server unavailable`() {
        token = ""
        val result = assertIs<McpServerAccess.Decision.Denied>(access.check(request()))
        assertEquals(503, result.status)
    }

    /** 重新生成令牌后旧令牌立即失效，新令牌立即可用。 */
    @Test
    fun `rotated token takes effect immediately`() {
        assertEquals(McpServerAccess.Decision.Allowed, access.check(request()))
        token = "dh_new_token"
        assertEquals(401, (access.check(request()) as McpServerAccess.Decision.Denied).status)
        assertEquals(
            McpServerAccess.Decision.Allowed,
            access.check(request(headers = mapOf("host" to "127.0.0.1", "authorization" to "Bearer dh_new_token"))),
        )
    }

    /** 私有网段判定覆盖 IPv4 私网、链路本地、100\.64/10 与 IPv6 ULA，公网地址不视为私有。 */
    @Test
    fun `private network detection matches allowed ranges`() {
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("127.0.0.1")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("10.1.2.3")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("172.16.0.1")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("192.168.0.2")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("169.254.1.2")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("100.64.0.1")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("100.127.255.254")))
        assertTrue(McpServerAccess.isPrivateNetwork(InetAddress.getByName("fd12:3456::1")))
        assertEquals(false, McpServerAccess.isPrivateNetwork(InetAddress.getByName("8.8.8.8")))
        assertEquals(false, McpServerAccess.isPrivateNetwork(InetAddress.getByName("100.128.0.1")))
        assertEquals(false, McpServerAccess.isPrivateNetwork(InetAddress.getByName("2001:4860:4860::8888")))
    }

    /** 回环 Host 仅接受 127\.0\.0\.1、localhost 与 [::1]，允许带端口。 */
    @Test
    fun `loopback host accepts only local names`() {
        assertEquals(true, McpServerAccess.isLoopbackHost("127.0.0.1"))
        assertEquals(true, McpServerAccess.isLoopbackHost("LOCALHOST:8790"))
        assertEquals(true, McpServerAccess.isLoopbackHost("[::1]:8790"))
        assertEquals(true, McpServerAccess.isLoopbackHost("[::1]"))
        assertEquals(false, McpServerAccess.isLoopbackHost(null))
        assertEquals(false, McpServerAccess.isLoopbackHost("127.0.0.2"))
        assertEquals(false, McpServerAccess.isLoopbackHost("localhost.evil.example"))
        assertEquals(false, McpServerAccess.isLoopbackHost("192.168.1.20:8790"))
    }
}
