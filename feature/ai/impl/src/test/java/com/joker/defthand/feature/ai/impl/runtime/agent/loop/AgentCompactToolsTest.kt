package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptTemplate
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * 精简工具模式测试。
 *
 * 覆盖工具目录索引、关键词查询、按需加载以及加载前后工具声明数量变化，确保精简模式不会一次性
 * 返回全部工具说明，且未加载的工具不会出现在模型可调用声明中。
 *
 * @author Joker.X
 */
class AgentCompactToolsTest {

    /** 空查询只返回分组索引，查询工具返回摘要，加载后才发布完整 Schema。 */
    @Test
    fun compactModeListsGroupsQueriesAndLoadsOnDemand() = runBlocking {
        val executed = mutableListOf<String>()
        val client = ScriptedAgentProviderClient { request, _ ->
            val toolResults = request.messages.toolResultCount()
            when {
                toolResults >= 4 -> assistantText("完成")
                request.tools.countByName("device_control") == 1 ->
                    assistantToolCalls(ToolCall("call-run", "device_control", """{"action":"flashlight"}"""))
                toolResults >= 2 ->
                    assistantToolCalls(ToolCall("call-load", "load_tools", "{\"names\":[\"set_flashlight\"]}"))
                toolResults == 1 ->
                    assistantToolCalls(ToolCall("call-query", "list_tools", "{\"query\":\"手电筒\"}"))
                else -> assistantToolCalls(ToolCall("call-list", "list_tools", "{}"))
            }
        }
        var completed: ModelResponse.Text? = null
        val loop = newAgentLoop(
            client,
            loopTool("set_flashlight").copy(description = "打开或关闭手电筒并读回状态。"),
            loopTool("get_flashlight").copy(description = "查询闪光灯状态及是否被相机占用。"),
        )
        val events = loop.run(
            loopRequest(
                executor = ToolExecutor { call ->
                    executed += call.name
                    ToolResult("{\"ok\":true}")
                },
                onCompleted = { completed = it },
            ).copy(
                catalogOptions = AgentToolCatalogOptions(compactMode = true),
                capabilities = AgentToolCapabilities(rootAvailable = false),
            ),
        ).toList()

        // 首轮只发布元工具，未加载的业务工具不进入工具声明
        assertEquals(listOf("list_tools", "load_tools"), client.requests.first().tools.names())
        assertEquals(0, client.requests.first().tools.countByName("device_control"))

        // 空查询返回分组索引而不是全部工具说明
        val results = completed?.transcript.orEmpty()
            .filter { message -> message.role == AgentMessageRoles.TOOL }
            .map { message -> message.content }
        val groupsResult = assertNotNull(results.getOrNull(0))
        assertTrue(groupsResult.contains("\"groups\""), groupsResult)
        assertFalse(groupsResult.contains("\"description\""), groupsResult)
        val groups = Json.parseToJsonElement(groupsResult).jsonObject["groups"]!!.jsonArray
        assertTrue(groups.isNotEmpty())

        // 关键词查询只返回少量摘要，不返回参数 Schema
        val queryResult = assertNotNull(results.getOrNull(1))
        val queryJson = Json.parseToJsonElement(queryResult).jsonObject
        val queryTools = queryJson["tools"]!!.jsonArray
        assertEquals(2, queryTools.size)
        val item = queryTools.single { it.jsonObject["name"]!!.jsonPrimitive.content == "device_control" }.jsonObject
        assertEquals("device_control", item["name"]!!.jsonPrimitive.content)
        assertTrue(item.containsKey("summary"))
        assertFalse(item.containsKey("parameters"))
        assertEquals(false, item["loaded"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(2, queryJson["total"]!!.jsonPrimitive.content.toInt())

        // 加载结果提示下一轮可调用，且下一轮才发布完整 Schema
        val loadResult = assertNotNull(results.getOrNull(2))
        assertTrue(loadResult.contains("device_control"), loadResult)
        assertEquals(1, client.requests[3].tools.countByName("device_control"))
        // 未加载的工具即使已启用也不会发布到模型工具声明
        assertEquals(0, client.requests[3].tools.countByName("device_info"))
        assertEquals(listOf("set_flashlight"), executed)
        assertTrue(events.any { it is AgentEvent.RunFinished })
    }

    /** 查询结果按上限截断，并附带总数与截断标记。 */
    @Test
    fun listToolsTruncatesAndReportsTotal() = runBlocking {
        val tools = (1..10).map { index -> loopTool("extra_tool_" + index) }
        var completed: ModelResponse.Text? = null
        val client = ScriptedAgentProviderClient { request, _ ->
            val toolResults = request.messages.toolResultCount()
            if (toolResults == 0) {
                assistantToolCalls(ToolCall("call-list", "list_tools", "{\"query\":\"extra_tool\"}"))
            } else {
                assistantText("完成")
            }
        }
        val loop = newAgentLoop(client, *tools.toTypedArray())
        loop.run(
            loopRequest(onCompleted = { completed = it }).copy(
                catalogOptions = AgentToolCatalogOptions(compactMode = true),
            ),
        ).toList()
        val result = completed?.transcript.orEmpty()
            .first { message -> message.role == AgentMessageRoles.TOOL }
            .content
        val json = Json.parseToJsonElement(result).jsonObject
        assertEquals(8, json["tools"]!!.jsonArray.size)
        assertEquals(10, json["total"]!!.jsonPrimitive.content.toInt())
        assertEquals(true, json["truncated"]!!.jsonPrimitive.booleanOrNull)
    }

    /** 端侧模型把工具名数组写成带特殊标记的字符串时仍可加载。 */
    @Test
    fun loadToolsAcceptsMalformedNamesString() = runBlocking {
        val executed = mutableListOf<String>()
        val client = ScriptedAgentProviderClient { request, _ ->
            val toolResults = request.messages.toolResultCount()
            when {
                toolResults >= 2 -> assistantText("完成")
                request.tools.countByName("device_control") == 1 ->
                    assistantToolCalls(ToolCall("call-run", "device_control", """{"action":"flashlight"}"""))
                else -> assistantToolCalls(
                    ToolCall("call-load", "load_tools", "{\"names\":\"[<|\\\"|>set_flashlight<|\\\"|>]\"}"),
                )
            }
        }
        var completed: ModelResponse.Text? = null
        val loop = newAgentLoop(client, loopTool("set_flashlight").copy(description = "打开或关闭手电筒。"))
        loop.run(
            loopRequest(
                executor = ToolExecutor { call ->
                    executed += call.name
                    ToolResult("{\"ok\":true}")
                },
                onCompleted = { completed = it },
            ).copy(catalogOptions = AgentToolCatalogOptions(compactMode = true)),
        ).toList()

        val results = completed?.transcript.orEmpty()
            .filter { message -> message.role == AgentMessageRoles.TOOL }
            .map { message -> message.content }
        val loadResult = assertNotNull(results.getOrNull(0))
        assertTrue(loadResult.contains("device_control"), loadResult)
        assertTrue(loadResult.contains("\"loaded\":[\"device_control\"]"), loadResult)
        assertEquals(1, client.requests[1].tools.countByName("device_control"))
        assertEquals(listOf("set_flashlight"), executed)
    }

    /** 系统提示在精简模式下带按需加载规则，并保留全部启用工具的名称摘要。 */
    @Test
    fun compactPromptContainsLoadRulesAndToolSummaries() {
        val template = "模型={{model}}\n{{#compact_tools}}精简工具模式：先 load_tools 加载参数 Schema。{{/compact_tools}}\n{{tools}}"
        val builder = AgentPromptBuilder(AgentPromptTemplate { template })
        val longDescription = "开启或关闭手电筒并通过系统回调验证。" + "这是一个较长的补充说明段落。".repeat(10)
        val tools = listOf(
            AgentToolDescriptor(name = "set_flashlight", description = longDescription),
            AgentToolDescriptor(name = "get_flashlight", description = "查询手电筒实际状态及是否被相机占用。"),
        )
        val compact = builder.systemMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(),
            tools = tools,
            compact = true,
        ).single().content
        assertTrue(compact.contains("精简工具模式"), compact)
        assertTrue(compact.contains("load_tools"), compact)
        assertTrue(compact.contains("- set_flashlight：开启或关闭手电筒并通过系统回调验证"), compact)
        assertTrue(compact.contains("- get_flashlight：查询手电筒实际状态及是否被相机占用"), compact)
        // 精简模式不注入整段长说明
        assertFalse(compact.contains(longDescription), compact)

        val empty = builder.systemMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(),
            tools = emptyList(),
            compact = true,
        ).single().content
        assertTrue(empty.contains("精简工具模式"), empty)

        val full = builder.systemMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(),
            tools = tools,
            compact = false,
        ).single().content
        assertFalse(full.contains("精简工具模式"), full)
        assertTrue(full.contains("这是一个较长的补充说明段落"), full)
    }

    /** 精简模式初始只发布元工具，核心操作工具也必须按需加载。 */
    @Test
    fun compactModeDoesNotPresetCoreTools() = runBlocking {
        val executed = mutableListOf<String>()
        val client = ScriptedAgentProviderClient { request, _ ->
            val toolResults = request.messages.toolResultCount()
            when {
                toolResults >= 2 -> assistantText("完成")
                request.tools.countByName("tap_element") == 1 ->
                    assistantToolCalls(ToolCall("call-tap", "tap_element", "{}"))
                else -> assistantToolCalls(
                    ToolCall("call-load", "load_tools", "{\"names\":[\"tap_element\"]}"),
                )
            }
        }
        val loop = newAgentLoop(client, loopTool("tap_element").copy(description = "点击节点。"))
        loop.run(
            loopRequest(
                executor = ToolExecutor { call ->
                    executed += call.name
                    ToolResult("{\"ok\":true}")
                },
            ).copy(catalogOptions = AgentToolCatalogOptions(compactMode = true)),
        ).toList()

        // 初始工具声明只包含元工具，业务操作工具未预置
        assertEquals(listOf("list_tools", "load_tools"), client.requests.first().tools.names())
        assertEquals(0, client.requests.first().tools.countByName("tap_element"))
        // 加载后才发布 Schema 并可执行
        assertEquals(1, client.requests[1].tools.countByName("tap_element"))
        assertEquals(listOf("tap_element"), executed)
    }

    /** 统计请求中 tool 角色消息数量。 */
    private fun JsonArray.toolResultCount(): Int = count { element ->
        (element as? JsonObject)?.get("role")?.jsonPrimitive?.content == AgentMessageRoles.TOOL
    }

    /** 读取请求中的工具结果消息数量。 */
    private fun ProviderRequest.toolResultCount(): Int = messages.toolResultCount()

    /** 统计已发布工具声明中指定工具名的数量。 */
    private fun JsonArray.countByName(name: String): Int = count { element -> nameOf(element) == name }

    /** 列出已发布工具名。 */
    private fun JsonArray.names(): List<String> = map { element -> nameOf(element) }

    /** 读取工具声明中的 function.name。 */
    private fun nameOf(element: JsonElement): String =
        element.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content
}
