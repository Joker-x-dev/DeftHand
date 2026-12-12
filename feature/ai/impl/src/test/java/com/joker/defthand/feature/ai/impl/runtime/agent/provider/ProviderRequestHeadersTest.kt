package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import okhttp3.Headers
import org.junit.Test

/**
 * Provider 请求头构建测试。
 *
 * 请求头承载客户端身份与用户自定义扩展，认证类请求头必须由协议实现独占，
 * 否则用户配置可以覆盖凭据导致请求失败或凭据外泄。
 *
 * @author Joker.X
 */
class ProviderRequestHeadersTest {

    /** 客户端身份写入且自定义请求头合并。 */
    @Test
    fun `写入客户端身份并合并自定义请求头`() {
        val builder = Headers.Builder()
        ProviderRequestHeaders.mergeInto(
            builder = builder,
            baseUrl = "https://api.deepseek.com/v1",
            customHeaders = listOf(ProviderCustomHeader("X-Trace", "abc")),
            sessionId = "session-1",
        )
        assertEquals("DeftHand", builder["User-Agent"])
        assertEquals("abc", builder["X-Trace"])
        assertNull(builder["x-opencode-session"])
    }

    /** 用户声明无法覆盖认证类请求头。 */
    @Test
    fun `自定义请求头不能覆盖认证字段`() {
        val builder = Headers.Builder()
        ProviderRequestHeaders.mergeInto(
            builder = builder,
            baseUrl = "https://api.deepseek.com/v1",
            customHeaders = listOf(
                ProviderCustomHeader("Authorization", "forged"),
                ProviderCustomHeader("Host", "evil.example.com"),
            ),
            sessionId = "session-1",
        )
        assertNull(builder["Authorization"])
        assertNull(builder["Host"])
    }

    /** 会话路由头按会话稳定生成且不同会话取值不同。 */
    @Test
    fun `会话路由头按会话稳定生成`() {
        val first = routingHeader("session-1")
        assertNotNull(first)
        assertEquals(first, routingHeader("session-1"))
        assertNotEquals(first, routingHeader("session-2"))
    }

    /**
     * 构建指定会话的路由请求头。
     *
     * @param sessionId 会话标识
     * @return 会话路由请求头取值
     * @author Joker.X
     */
    private fun routingHeader(sessionId: String): String? {
        val builder = Headers.Builder()
        ProviderRequestHeaders.mergeInto(
            builder = builder,
            baseUrl = "https://opencode.ai/api",
            customHeaders = emptyList(),
            sessionId = sessionId,
        )
        return builder["x-opencode-session"]
    }
}
