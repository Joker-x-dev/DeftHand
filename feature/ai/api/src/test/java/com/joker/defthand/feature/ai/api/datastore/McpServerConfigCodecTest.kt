package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * MCP 服务器配置编解码测试。
 *
 * 覆盖往返一致、未知字段容错与损坏内容回落：存储内容是跨版本读取的唯一来源，解码过严会让升级后的
 * 用户配置整体丢失。
 *
 * @author Joker.X
 */
class McpServerConfigCodecTest {

    /** 编码后可原样解码。 */
    @Test
    fun `编码后可以原样解码`() {
        val entries = McpServerConfigEntries(
            servers = listOf(
                McpServerConfig(
                    id = "server-1",
                    name = "Weather",
                    url = "https://mcp.example.com/weather",
                    bearerToken = "token",
                    enabled = false,
                    customHeaders = listOf(ProviderCustomHeader("X-Tenant", "acme")),
                ),
            ),
        )

        val decoded = McpServerConfigCodec.decodeOrNull(McpServerConfigCodec.encode(entries))

        assertEquals(entries, decoded)
    }

    /** 未知字段与缺失字段都不影响读取。 */
    @Test
    fun `未知字段不影响读取`() {
        val raw = """{"servers":[{"id":"a","name":"A","url":"https://a.example.com","unknown":1}]}"""

        val decoded = McpServerConfigCodec.decodeOrNull(raw)

        assertEquals("a", decoded?.servers?.single()?.id)
        assertEquals(emptyList(), decoded?.servers?.single()?.customHeaders)
    }

    /** 空内容与非法 JSON 返回 null，由仓库回落到空集合。 */
    @Test
    fun `损坏内容返回空`() {
        assertNull(McpServerConfigCodec.decodeOrNull(null))
        assertNull(McpServerConfigCodec.decodeOrNull("  "))
        assertNull(McpServerConfigCodec.decodeOrNull("{not json"))
    }
}
