package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP 目录模式纯逻辑测试。
 *
 * 覆盖元工具声明、关键词与服务器过滤、排序、分页、Schema 省略与字节预算截断、稳定名与原始名解析、
 * 跨服务器重名歧义以及服务器限定名。
 *
 * @author Joker.X
 */
class McpCatalogToolsTest {

    /** 构造含指定工具的冻结快照。 */
    private fun snapshot(vararg servers: Pair<String, List<McpToolDefinition>>): McpRunSnapshot =
        McpRunSnapshot.fromServers(
            servers.mapIndexed { index, (serverName, tools) ->
                McpServerConfig(
                    id = "server-$index",
                    name = serverName,
                    url = "https://mcp.example.com/$index",
                    tools = tools,
                    enabledToolNames = tools.mapTo(mutableSetOf()) { it.name },
                ) to "token-$index"
            },
        )

    /** 构造工具定义。 */
    private fun tool(name: String, description: String = "", schema: String = "{\"type\":\"object\"}", readOnly: Boolean? = null): McpToolDefinition =
        McpToolDefinition(name = name, title = name.uppercase(), description = description, inputSchemaJson = schema, readOnlyHint = readOnly)

    /** 搜索按服务器筛选、关键词分词、排序并返回 Schema 开关。 */
    @Test
    fun `检索支持服务器过滤排序与分页`() {
        val snapshot = snapshot(
            "Weather" to listOf(
                tool("get_weather", "查询城市天气", readOnly = true),
                tool("set_alert", "设置天气提醒"),
            ),
            "Notes" to listOf(tool("create_note", "创建笔记")),
        )

        val byServer = McpCatalogTools.search(snapshot, buildJsonObject {
            put("server", "weather")
            put("query", "天气")
            put("include_schema", false)
        })
        assertEquals(2, byServer["matched"]!!.jsonPrimitive.int)
        assertEquals(2, byServer["returned"]!!.jsonPrimitive.int)
        val entries = byServer["tools"]!!.jsonArray
        assertEquals("get_weather", entries[0].jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals(true, entries[0].jsonObject["read_only"]!!.jsonPrimitive.boolean)
        assertFalse(entries[0].jsonObject.containsKey("input_schema"))
        assertFalse(byServer["has_more"]!!.jsonPrimitive.boolean)

        val page = McpCatalogTools.search(snapshot, buildJsonObject {
            put("limit", 1)
            put("offset", 1)
        })
        assertEquals(3, page["matched"]!!.jsonPrimitive.int)
        assertEquals(1, page["returned"]!!.jsonPrimitive.int)
        assertEquals(true, page["has_more"]!!.jsonPrimitive.boolean)
        assertEquals(2, page["next_offset"]!!.jsonPrimitive.int)
        assertEquals("set_alert", page["tools"]!!.jsonArray.single().jsonObject["name"]!!.jsonPrimitive.content)
        // limit 超界收敛，非法 offset 回落为 0。
        val clamped = McpCatalogTools.search(snapshot, buildJsonObject { put("limit", 999); put("offset", -5) })
        assertEquals(3, clamped["returned"]!!.jsonPrimitive.int)
        assertEquals(0, clamped["offset"]!!.jsonPrimitive.int)
    }

    /** 单条目 Schema 超过上限时省略 Schema 并标记，响应仍返回条目。 */
    @Test
    fun `单条目Schema过大时省略并标记`() {
        val hugeSchema = "{\"type\":\"object\",\"description\":\"" + "x".repeat(40 * 1024) + "\"}"
        val snapshot = snapshot("S" to listOf(tool("huge", "大 Schema", schema = hugeSchema)))
        val result = McpCatalogTools.search(snapshot, buildJsonObject { put("query", "huge") })
        val entry = result["tools"]!!.jsonArray.single().jsonObject

        assertFalse(entry.containsKey("input_schema"))
        assertEquals(true, entry["schema_omitted"]!!.jsonPrimitive.boolean)
    }

    /** 元工具 Schema 包含 query/server/limit/offset/include_schema 与 tool/server/arguments 声明。 */
    @Test
    fun `目录元工具声明参数`() {
        val snapshot = snapshot("Weather" to (0 until 65).map { tool("t$it") })
        assertTrue(snapshot.usesCatalogMode)
        val descriptors = snapshot.descriptors()
        assertEquals(listOf(McpCatalogTools.SEARCH_TOOL, McpCatalogTools.CALL_TOOL), descriptors.map { it.name })
        val searchProps = descriptors[0].schema!!["function"]!!.jsonObject["parameters"]!!.jsonObject["properties"]!!.jsonObject
        assertEquals(setOf("query", "server", "limit", "offset", "include_schema"), searchProps.keys)
        val callProps = descriptors[1].schema!!["function"]!!.jsonObject["parameters"]!!.jsonObject["properties"]!!.jsonObject
        assertEquals(setOf("tool", "server", "arguments"), callProps.keys)
        assertEquals("string", callProps["tool"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(descriptors.all { it.external && it.enabled })
        // 描述中包含服务器汇总。
        assertTrue(descriptors[0].description.contains("Weather"))
    }

    /** 目标解析支持稳定模型名、唯一原始名、限定名与服务器筛选，并返回歧义候选。 */
    @Test
    fun `目标解析支持稳定名唯一名限定名与歧义消解`() {
        val snapshot = snapshot(
            "Alpha" to listOf(tool("shared"), tool("only_alpha")),
            "Beta" to listOf(tool("shared"), tool("only_beta")),
        )
        val alphaShared = McpRunSnapshot.modelToolName("server-0", "shared")
        val betaShared = McpRunSnapshot.modelToolName("server-1", "shared")

        val byStable = McpCatalogTools.resolveTarget(snapshot, alphaShared)
        assertTrue(byStable is McpCatalogTools.Resolution.Matched)
        assertEquals("Alpha", (byStable as McpCatalogTools.Resolution.Matched).tool.server.name)

        val unique = McpCatalogTools.resolveTarget(snapshot, "only_alpha")
        assertTrue(unique is McpCatalogTools.Resolution.Matched)

        val ambiguous = McpCatalogTools.resolveTarget(snapshot, "shared")
        assertTrue(ambiguous is McpCatalogTools.Resolution.Ambiguous)
        assertEquals(setOf(alphaShared, betaShared), (ambiguous as McpCatalogTools.Resolution.Ambiguous).candidates.map { it.modelName }.toSet())
        val payload = McpCatalogTools.ambiguousPayload(ambiguous.candidates)
        assertEquals("AMBIGUOUS_MCP_TOOL", payload["code"]!!.jsonPrimitive.content)
        assertEquals(2, payload["candidates"]!!.jsonArray.size)

        val byServer = McpCatalogTools.resolveTarget(snapshot, "shared", serverFilter = "Beta")
        assertTrue(byServer is McpCatalogTools.Resolution.Matched)
        assertEquals("Beta", (byServer as McpCatalogTools.Resolution.Matched).tool.server.name)

        val qualifiedSlash = McpCatalogTools.resolveTarget(snapshot, "Beta/shared")
        assertTrue(qualifiedSlash is McpCatalogTools.Resolution.Matched)
        assertEquals(betaShared, (qualifiedSlash as McpCatalogTools.Resolution.Matched).tool.modelName)
        val qualifiedColon = McpCatalogTools.resolveTarget(snapshot, "Alpha:shared")
        assertTrue(qualifiedColon is McpCatalogTools.Resolution.Matched)
        assertEquals(alphaShared, (qualifiedColon as McpCatalogTools.Resolution.Matched).tool.modelName)

        assertEquals(McpCatalogTools.Resolution.NotFound, McpCatalogTools.resolveTarget(snapshot, ""))
        assertEquals(McpCatalogTools.Resolution.NotFound, McpCatalogTools.resolveTarget(snapshot, "missing"))
        // 只按服务器名不会匹配其他服务器的原始工具名。
        assertEquals(McpCatalogTools.Resolution.NotFound, McpCatalogTools.resolveTarget(snapshot, "only_alpha", serverFilter = "Beta"))
    }
}
