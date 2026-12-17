package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 本地 MCP 服务协议测试使用的工具来源替身。
 *
 * 提供只读设备状态与敏感剪贴板两个工具，记录每次调用收到的参数与客户端名称，用于验证允许、
 * 拒绝与未知工具分支；不访问任何设备或系统服务。
 *
 * @author Joker.X
 */
internal class FakeMcpServerBackend : McpServerBackend {

    /** 访问说明。 */
    override val instructions: String = "测试用本地工具说明"

    /** 已收到的调用记录：工具名、参数与客户端名称。 */
    val calls = CopyOnWriteArrayList<Triple<String, JsonObject, String>>()

    /** 返回两个工具对象。 */
    override fun tools(): JsonArray = buildJsonArray {
        add(
            buildJsonObject {
                put("name", "device_status")
                put("description", "查询设备状态")
                put("inputSchema", buildJsonObject { put("type", "object") })
            },
        )
        add(
            buildJsonObject {
                put("name", "get_clipboard")
                put("description", "读取剪贴板")
                put("inputSchema", buildJsonObject { put("type", "object") })
            },
        )
    }

    /** 执行允许的工具或返回拒绝结果；未知工具返回 null。 */
    override fun callTool(name: String, arguments: JsonObject, clientName: String): JsonObject? {
        if (name != "device_status" && name != "get_clipboard") return null
        calls += Triple(name, arguments, clientName)
        return when (name) {
            "device_status" -> McpServerToolBridge.toCallToolResult(
                ToolResult(content = buildJsonObject { put("ok", true); put("model", "test-device") }.toString()),
            )
            else -> McpServerToolBridge.errorResult("USER_DENIED", "本次调用未获确认")
        }
    }
}
