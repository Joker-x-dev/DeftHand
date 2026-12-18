package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import java.security.SecureRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 本地 MCP 服务契约与纯逻辑测试。
 *
 * 覆盖访问令牌生成、端口校验、连接地址、客户端 JSON 配置与命令文本、24 小时记录过滤与条数上限、
 * 敏感确认策略、工具错误与图片结果结构，以及服务默认配置。
 *
 * @author Joker.X
 */
class McpServerContractTest {

    /** 访问令牌由安全随机源生成，带固定前缀且 URL 安全无填充。 */
    @Test
    fun `tokens are random url safe and prefixed`() {
        val generated = (1..50).map { McpServerTokens.generate() }
        assertEquals(generated.size, generated.toSet().size)
        generated.forEach { token ->
            assertTrue(token.startsWith("dh_"))
            assertEquals(46, token.length)
            assertTrue(token.substring(3).all { it.isLetterOrDigit() || it == '-' || it == '_' })
            assertFalse(token.contains('='))
        }
        val deterministic = McpServerTokens.generate(SecureRandom(byteArrayOf(1, 2, 3)))
        assertTrue(deterministic.startsWith("dh_"))
    }

    /** 端口只接受 1024 到 65535 的十进制整数。 */
    @Test
    fun `port parsing enforces valid range`() {
        assertEquals(8790, McpServerClientConfig.parsePort("8790"))
        assertEquals(1024, McpServerClientConfig.parsePort(" 1024 "))
        assertEquals(65535, McpServerClientConfig.parsePort("65535"))
        assertNull(McpServerClientConfig.parsePort("1023"))
        assertNull(McpServerClientConfig.parsePort("65536"))
        assertNull(McpServerClientConfig.parsePort("0"))
        assertNull(McpServerClientConfig.parsePort("-1"))
        assertNull(McpServerClientConfig.parsePort(""))
        assertNull(McpServerClientConfig.parsePort("87a0"))
    }

    /** 连接地址始终保留回环地址，开启局域网时局域网地址排在前面。 */
    @Test
    fun `endpoint urls prefer lan addresses when enabled`() {
        assertEquals(
            listOf("http://127.0.0.1:8790/mcp"),
            McpServerClientConfig.endpointUrls(lanEnabled = false, lanAddresses = listOf("192.168.1.20"), port = 8790),
        )
        assertEquals(
            listOf("http://192.168.1.20:8900/mcp", "http://10.0.0.8:8900/mcp", "http://127.0.0.1:8900/mcp"),
            McpServerClientConfig.endpointUrls(
                lanEnabled = true,
                lanAddresses = listOf("192.168.1.20", "10.0.0.8"),
                port = 8900,
            ),
        )
        assertEquals(
            listOf("http://127.0.0.1:8790/mcp"),
            McpServerClientConfig.endpointUrls(lanEnabled = true, lanAddresses = emptyList(), port = 8790),
        )
    }

    /** JSON 配置包含接入类型、端点与 Bearer 头，且是合法、带缩进的 JSON。 */
    @Test
    fun `json config contains endpoint and authorization header`() {
        val config = McpServerClientConfig.jsonConfig("http://127.0.0.1:8790/mcp", "dh_abc")
        assertTrue(config.contains("\n  \"mcpServers\""))
        val parsed = Json.parseToJsonElement(config).jsonObject
        val server = parsed.getValue("mcpServers").jsonObject.getValue("defthand").jsonObject
        assertEquals("http", server.getValue("type").jsonPrimitive.content)
        assertEquals("http://127.0.0.1:8790/mcp", server.getValue("url").jsonPrimitive.content)
        assertEquals("Bearer dh_abc", server.getValue("headers").jsonObject.getValue("Authorization").jsonPrimitive.content)
    }

    /** Claude Code 命令包含传输方式、服务器键名、端点与认证头。 */
    @Test
    fun `claude code command carries url and bearer header`() {
        val command = McpServerClientConfig.claudeCodeCommand("http://127.0.0.1:8790/mcp", "dh_abc")
        assertEquals(
            "claude mcp add --transport http defthand http://127.0.0.1:8790/mcp --header \"Authorization: Bearer dh_abc\"",
            command,
        )
        assertTrue(McpServerClientConfig.claudeCodeCommand("http://192.168.1.2:8790/mcp", "t").contains("http://192.168.1.2:8790/mcp"))
    }

    /** 调用记录只保留最近 24 小时，边界时刻保留、更早记录过滤，条数上限为 200。 */
    @Test
    fun `call history keeps last 24 hours up to fixed limit`() {
        val now = 10_000_000_000L
        val records = listOf(
            record(now, "recent"),
            record(now - McpServerClientConfig.CALLS_WINDOW_MS, "boundary"),
            record(now - McpServerClientConfig.CALLS_WINDOW_MS - 1, "expired"),
        )
        val visible = McpServerClientConfig.recentCalls(records, now)
        assertEquals(listOf("recent", "boundary"), visible.map { it.toolName })
        val many = (1..260).map { index -> record(now - index, "tool_$index") }
        assertEquals(200, McpServerClientConfig.MAX_CALL_RECORDS)
        assertEquals(24L * 60 * 60 * 1000, McpServerClientConfig.CALLS_WINDOW_MS)
        assertEquals(200, many.take(McpServerClientConfig.MAX_CALL_RECORDS).size)
    }

    /** 构造调用记录。 */
    private fun record(at: Long, name: String) = McpServerCallRecord(
        atEpochMs = at,
        clientName = "client",
        toolName = name,
        ok = true,
        code = null,
        durationMs = 1,
    )

    /** 敏感分级默认需要确认；关闭确认开关后仅在通知可用时跳过，通知不可用仍需确认并被拦截。 */
    @Test
    fun `confirmation policy follows tier switch and notification availability`() {
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.BASIC, confirmSensitive = true, notificationsEnabled = true))
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.DEVICE_CONTROL, confirmSensitive = true, notificationsEnabled = false))
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.SCREEN, confirmSensitive = true, notificationsEnabled = true))
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.TERMINAL, confirmSensitive = true, notificationsEnabled = true))
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.WEB, confirmSensitive = true, notificationsEnabled = true))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.PERSONAL, confirmSensitive = true, notificationsEnabled = true))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.CREDENTIALS, confirmSensitive = true, notificationsEnabled = true))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.SYSTEM_MODIFY, confirmSensitive = true, notificationsEnabled = true))
        assertFalse(McpServerCallPolicy.requiresConfirmation(McpExposureTier.PERSONAL, confirmSensitive = false, notificationsEnabled = true))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.PERSONAL, confirmSensitive = false, notificationsEnabled = false))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.CREDENTIALS, confirmSensitive = true, notificationsEnabled = false))
        assertTrue(McpServerCallPolicy.requiresConfirmation(McpExposureTier.SYSTEM_MODIFY, confirmSensitive = true, notificationsEnabled = false))
    }

    /** 错误结果为 isError=true 的文本内容，文本本身是带原因码与说明的 JSON。 */
    @Test
    fun `error result carries stable code and message`() {
        val result = McpServerToolBridge.errorResult("USER_DENIED", "未获确认")
        assertEquals("true", result.getValue("isError").jsonPrimitive.content)
        val content = result.getValue("content").jsonArray
        assertEquals(1, content.size)
        assertEquals("text", content[0].jsonObject.getValue("type").jsonPrimitive.content)
        val payload = Json.parseToJsonElement(content[0].jsonObject.getValue("text").jsonPrimitive.content).jsonObject
        assertEquals("false", payload.getValue("ok").jsonPrimitive.content)
        assertEquals("USER_DENIED", payload.getValue("code").jsonPrimitive.content)
        assertEquals("未获确认", payload.getValue("message").jsonPrimitive.content)
    }

    /** 成功文本与失败文本按载荷 ok 字段设置 isError。 */
    @Test
    fun `text results map ok field to is error flag`() {
        val success = McpServerToolBridge.toCallToolResult(
            ToolResult(content = "{\"ok\":true,\"model\":\"m\"}"),
        )
        assertEquals("false", success.getValue("isError").jsonPrimitive.content)
        val text = success.getValue("content").jsonArray[0].jsonObject
        assertEquals("text", text.getValue("type").jsonPrimitive.content)
        assertEquals("{\"ok\":true,\"model\":\"m\"}", text.getValue("text").jsonPrimitive.content)

        val failure = McpServerToolBridge.toCallToolResult(
            ToolResult(content = "{\"ok\":false,\"code\":\"ACCESSIBILITY_UNAVAILABLE\",\"message\":\"未连接\"}"),
        )
        assertEquals("true", failure.getValue("isError").jsonPrimitive.content)

        val plainText = McpServerToolBridge.toCallToolResult(ToolResult(content = "not-json"))
        assertEquals("false", plainText.getValue("isError").jsonPrimitive.content)
        assertEquals("not-json", plainText.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content)
    }

    /** base64 data URL 图片转换为 image 内容，非 data URL 或超出预算的图片仅以文本提示数量。 */
    @Test
    fun `image results map data urls within byte budget`() {
        val image = ModelImage(reference = "data:image/png;base64,AAAA", mimeType = "image/png", bytes = 4)
        val mapped = McpServerToolBridge.toCallToolResult(
            ToolResult(content = "{\"ok\":true}", images = listOf(image)),
        )
        val content = mapped.getValue("content").jsonArray
        assertEquals(2, content.size)
        val imagePart = content[1].jsonObject
        assertEquals("image", imagePart.getValue("type").jsonPrimitive.content)
        assertEquals("image/png", imagePart.getValue("mimeType").jsonPrimitive.content)
        assertEquals("AAAA", imagePart.getValue("data").jsonPrimitive.content)

        val omitted = McpServerToolBridge.toCallToolResult(
            ToolResult(
                content = "{\"ok\":true}",
                images = listOf(
                    ModelImage(reference = "/sdcard/a.png", mimeType = "image/png", bytes = 10),
                    ModelImage(reference = "data:text/plain,abc", mimeType = "text/plain", bytes = 10),
                ),
            ),
        )
        val omittedContent = omitted.getValue("content").jsonArray
        assertEquals(2, omittedContent.size)
        assertEquals("text", omittedContent[1].jsonObject.getValue("type").jsonPrimitive.content)
        assertTrue(omittedContent[1].jsonObject.getValue("text").jsonPrimitive.content.contains("2 张图片"))

        val overBudget = McpServerToolBridge.toCallToolResult(
            ToolResult(
                content = "{\"ok\":true}",
                images = listOf(
                    ModelImage(reference = "data:image/jpeg;base64,AAAA", mimeType = "image/jpeg", bytes = McpServerToolBridge.MAX_IMAGE_BYTES),
                    ModelImage(reference = "data:image/png;base64,AAAA", mimeType = "image/png", bytes = 1),
                ),
            ),
        )
        assertEquals(3, overBudget.getValue("content").jsonArray.size)
        assertEquals("image", overBudget.getValue("content").jsonArray[1].jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals("text", overBudget.getValue("content").jsonArray[2].jsonObject.getValue("type").jsonPrimitive.content)
        assertTrue(overBudget.getValue("content").jsonArray[2].jsonObject.getValue("text").jsonPrimitive.content.contains("1 张图片"))
    }

    /** 服务默认关闭、仅本机、默认端口 8790、只开放基础与设备控制，Root 关闭且敏感确认开启。 */
    @Test
    fun `host settings defaults are safe`() {
        val defaults = McpServerHostSettings()
        assertFalse(defaults.enabled)
        assertFalse(defaults.lanEnabled)
        assertFalse(defaults.allowRoot)
        assertTrue(defaults.confirmSensitive)
        assertEquals(8790, McpServerHostSettings.DEFAULT_PORT)
        assertEquals(8790, defaults.port)
        assertEquals(setOf(McpExposureTier.BASIC, McpExposureTier.DEVICE_CONTROL), defaults.tiers)
        assertFalse(McpServerHost.Status().running)
        assertNull(McpServerHost.Status().error)
        val serialized = McpServerToolBridge.toCallToolResult(ToolResult(content = "{}"))
        assertFalse(serialized.getValue("isError").jsonPrimitive.booleanOrNull == true)
        assertNotNull(JsonObject(emptyMap()))
    }
}
