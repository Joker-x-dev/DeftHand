package com.joker.defthand.feature.ai.api.model.mcp

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * MCP 服务器配置模型测试。
 *
 * 覆盖地址校验、取值收敛与集合去重：配置是连接管理与界面展示的唯一输入，收敛规则出错会让非法地址
 * 进入请求层，或让重复标识的条目在界面上出现两次。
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

    /** 收敛去除首尾空白并过滤空名称请求头。 */
    @Test
    fun `收敛去除空白并过滤空名称请求头`() {
        val config = McpServerConfig(
            id = " id ",
            name = " Weather ",
            url = " https://mcp.example.com ",
            bearerToken = " token ",
            customHeaders = listOf(
                ProviderCustomHeader(" X-Tenant ", " acme "),
                ProviderCustomHeader("   ", "ignored"),
            ),
        ).normalized()

        assertEquals("id", config.id)
        assertEquals("Weather", config.name)
        assertEquals("https://mcp.example.com", config.url)
        assertEquals("token", config.bearerToken)
        assertEquals(listOf(ProviderCustomHeader("X-Tenant", " acme ")), config.customHeaders)
        assertTrue(config.hasBearerToken)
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
}
