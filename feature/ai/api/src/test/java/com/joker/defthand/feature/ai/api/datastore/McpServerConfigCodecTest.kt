package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * MCP 服务器配置编解码与旧配置迁移测试。
 *
 * 覆盖往返一致、未知字段容错、损坏内容回落，以及旧版本明文 bearerToken 的提取、认证方式补齐与
 * 编码输出不再包含令牌。
 *
 * @author Joker.X
 */
class McpServerConfigCodecTest {

    /** 编码后可原样解码，且输出不包含令牌字段。 */
    @Test
    fun `编码后可以原样解码且不包含令牌`() {
        val entries = McpServerConfigEntries(
            servers = listOf(
                McpServerConfig(
                    id = "server-1",
                    name = "Weather",
                    url = "https://mcp.example.com/weather",
                    enabled = false,
                    protocolMode = McpProtocolMode.LATEST,
                    authorizationType = McpAuthorizationType.BEARER,
                    customHeaders = listOf(ProviderCustomHeader("X-Tenant", "acme")),
                    tools = listOf(McpToolDefinition(name = "get_weather", title = "天气", readOnlyHint = true)),
                    enabledToolNames = setOf("get_weather"),
                    createdAt = 100L,
                    sortOrder = 3,
                    lastRefreshedAt = 200L,
                    lastProtocolVersion = "2026-07-28",
                    toolsExpireAt = 300L,
                    toolsTruncationReason = McpDiscoveryTruncation.TOOL_LIMIT,
                ),
            ),
        )

        val encoded = McpServerConfigCodec.encode(entries)
        val decoded = McpServerConfigCodec.decodeOrNull(encoded)

        assertEquals(entries, decoded)
        assertFalse(encoded.contains("bearerToken"))
    }

    /** 未知字段与缺失字段都不影响读取。 */
    @Test
    fun `未知字段不影响读取`() {
        val raw = """{"servers":[{"id":"a","name":"A","url":"https://a.example.com","unknown":1}]}"""

        val decoded = McpServerConfigCodec.decodeOrNull(raw)

        assertEquals("a", decoded?.servers?.single()?.id)
        assertEquals(emptyList(), decoded?.servers?.single()?.customHeaders)
        assertEquals(McpProtocolMode.AUTO, decoded?.servers?.single()?.protocolMode)
        assertEquals(McpAuthorizationType.NONE, decoded?.servers?.single()?.authorizationType)
    }

    /** 空内容与非法 JSON 返回 null，由仓库回落到空集合。 */
    @Test
    fun `损坏内容返回空`() {
        assertNull(McpServerConfigCodec.decodeOrNull(null))
        assertNull(McpServerConfigCodec.decodeOrNull("  "))
        assertNull(McpServerConfigCodec.decodeOrNull("{not json"))
        assertNull(McpServerConfigCodec.decode("not object"))
    }

    /** 旧版本明文令牌被提取为迁移数据，且认证方式补齐为 Bearer。 */
    @Test
    fun `旧版本明文令牌提取并标记需要回写`() {
        val raw = """{"servers":[{"id":"legacy","name":"Legacy","url":"https://legacy.example.com","bearerToken":" secret-token ","enabled":true}]}"""

        val decoded = assertNotNull(McpServerConfigCodec.decode(raw))

        assertTrue(decoded.needsRewrite)
        assertEquals(mapOf("legacy" to "secret-token"), decoded.legacyBearerTokens)
        val server = decoded.entries.servers.single()
        assertEquals(McpAuthorizationType.BEARER, server.authorizationType)
        assertFalse(McpServerConfigCodec.encode(decoded.entries).contains("secret-token"))
        // 已带认证方式的旧配置保留原认证方式。
        val oauthRaw = """{"servers":[{"id":"oauth","name":"OAuth","url":"https://oauth.example.com","authorizationType":"oauth","bearerToken":"old"}]}"""
        val oauthDecoded = assertNotNull(McpServerConfigCodec.decode(oauthRaw))
        assertEquals(McpAuthorizationType.OAUTH, oauthDecoded.entries.servers.single().authorizationType)
        assertEquals(mapOf("oauth" to "old"), oauthDecoded.legacyBearerTokens)
    }
}
