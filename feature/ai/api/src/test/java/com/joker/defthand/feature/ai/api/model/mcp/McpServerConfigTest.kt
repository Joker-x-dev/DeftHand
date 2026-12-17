package com.joker.defthand.feature.ai.api.model.mcp

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * MCP 服务器配置模型测试。
 *
 * 覆盖地址校验、协议模式与认证方式收敛、取值清理、集合去重、启用工具投影与 OAuth 凭据过期判断。
 *
 * @author Joker.X
 */
class McpServerConfigTest {

    /** 只接受 http 与 https 端点，且必须包含主机。 */
    @Test
    fun `地址校验只接受 HTTP 端点`() {
        assertTrue(McpServerConfig.isValidHttpEndpoint("https://mcp.example.com/sse"))
        assertTrue(McpServerConfig.isValidHttpEndpoint("http://127.0.0.1:8080/mcp"))
        assertFalse(McpServerConfig.isValidHttpEndpoint(""))
        assertFalse(McpServerConfig.isValidHttpEndpoint("example.com/mcp"))
        assertFalse(McpServerConfig.isValidHttpEndpoint("ftp://example.com"))
        assertFalse(McpServerConfig.isValidHttpEndpoint("https://"))
        assertFalse(McpServerConfig.isValidHttpEndpoint("https://exa mple.com"))
    }

    /** 收敛去除首尾空白、过滤空名称请求头并回落非法枚举取值。 */
    @Test
    fun `收敛清理字段并回落非法枚举`() {
        val config = McpServerConfig(
            id = " id ",
            name = " Weather ",
            url = " https://mcp.example.com ",
            protocolMode = "unknown",
            authorizationType = "magic",
            customHeaders = listOf(
                ProviderCustomHeader(" X-Tenant ", " acme "),
                ProviderCustomHeader("   ", "ignored"),
            ),
            tools = listOf(McpToolDefinition(name = " get_weather "), McpToolDefinition(name = " ")),
            enabledToolNames = setOf(" get_weather ", " "),
        ).normalized()

        assertEquals("id", config.id)
        assertEquals("Weather", config.name)
        assertEquals("https://mcp.example.com", config.url)
        assertEquals(McpProtocolMode.AUTO, config.protocolMode)
        assertEquals(McpAuthorizationType.NONE, config.authorizationType)
        assertEquals(listOf(ProviderCustomHeader("X-Tenant", " acme ")), config.customHeaders)
        assertEquals(listOf("get_weather"), config.tools.map { it.name })
        assertEquals(setOf("get_weather"), config.enabledToolNames)
        assertTrue(config.ready)
    }

    /** 缺少名称或地址时配置不可用。 */
    @Test
    fun `缺少必要字段时不可用`() {
        assertFalse(McpServerConfig(name = "server", url = "").ready)
        assertFalse(McpServerConfig(name = " ", url = "https://mcp.example.com").ready)
    }

    /** 集合收敛丢弃重复与缺失标识的条目。 */
    @Test
    fun `集合收敛丢弃重复标识`() {
        val entries = McpServerConfigEntries(
            servers = listOf(
                McpServerConfig(id = "a", name = "A", url = "https://a.example.com"),
                McpServerConfig(id = "a", name = "A2", url = "https://a.example.com"),
                McpServerConfig(id = "", name = "B", url = "https://b.example.com"),
            ),
        ).normalized()

        assertEquals(1, entries.servers.size)
        assertEquals("A", entries.servers.single().name)
    }

    /** 停用服务器不投影任何启用工具；启用时仅投影启用集合中的已发现工具。 */
    @Test
    fun `启用工具投影遵循停用与启用集合`() {
        val tools = listOf(McpToolDefinition(name = "a"), McpToolDefinition(name = "b"))
        val enabled = McpServerConfig(tools = tools, enabledToolNames = setOf("a", "missing"))
        val disabled = enabled.copy(enabled = false)

        assertEquals(listOf("a"), enabled.activeTools.map { it.name })
        assertTrue(disabled.activeTools.isEmpty())
    }

    /** OAuth 凭据有效期判断与去令牌保留覆盖项。 */
    @Test
    fun `OAuth 凭据过期判断与去令牌`() {
        val credential = McpOAuthCredential(
            accessToken = "access",
            refreshToken = "refresh",
            expiresAt = 10_000L,
            scope = "read",
            clientId = "client",
            customClientId = "custom",
            customScope = "read write",
        )

        assertTrue(credential.isAuthorized)
        assertTrue(credential.isExpiredOrExpiring(8_000L, marginMillis = 60_000L))
        assertFalse(credential.isExpiredOrExpiring(0L, marginMillis = 1_000L))
        assertTrue(credential.isExpiredOrExpiring(9_500L, marginMillis = 1_000L))
        assertFalse(credential.copy(expiresAt = null).isExpiredOrExpiring(20_000L))

        val cleared = credential.withoutTokens()
        assertFalse(cleared.isAuthorized)
        assertTrue(cleared.needsReauthorization)
        assertEquals("", cleared.accessToken)
        assertEquals("", cleared.refreshToken)
        assertNull(cleared.expiresAt)
        assertEquals("custom", cleared.customClientId)
        assertEquals("read write", cleared.customScope)
        assertFalse(credential.toString().contains("access"))
        assertFalse(credential.toString().contains("refresh"))
    }
}
