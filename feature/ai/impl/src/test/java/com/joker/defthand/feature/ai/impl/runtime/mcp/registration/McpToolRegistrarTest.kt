package com.joker.defthand.feature.ai.impl.runtime.mcp.registration

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFakeTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpProtocol
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.initializeResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestId
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestMethod
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.rpcResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.toolListResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunSnapshot
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * 远端工具登记与注销测试。
 *
 * 覆盖稳定哈希命名、来源说明、参数 Schema 收敛、注销清理、内置同名拒绝、服务器内重名去重、
 * 与内置工具重名时由目录拒绝，以及登记执行器到 tools/call 的桥接。
 *
 * @author Joker.X
 */
class McpToolRegistrarTest {

    /** 工具需求注册表。 */
    private val requirements = DefaultAgentToolRequirementRegistry()

    /** 动态工具注册表。 */
    private val dynamicTools = AgentDynamicToolRegistry(requirements)

    /** 使用默认命名的登记器。 */
    private val registrar = McpToolRegistrar(dynamicTools)

    /** 测试服务器配置。 */
    private val server = McpServerConfig(
        id = "server-1",
        name = "Weather API",
        url = "https://mcp.example.com/mcp",
        protocolMode = McpProtocolMode.LEGACY,
    )

    /** 工具目录，用于验证登记结果是否发布给模型。 */
    private val catalog = DefaultAgentToolCatalog(
        registry = requirements,
        sections = emptyList(),
        dynamicTools = dynamicTools,
    )

    /** 能力快照。 */
    private val capabilities = AgentToolCapabilities(rootAvailable = true)

    /** 登记后的工具名带来源前缀与稳定哈希并进入目录。 */
    @Test
    fun `登记后进入动态注册表与工具目录`() {
        val result = registrar.register(
            server = server,
            tools = listOf(remoteTool("get_weather"), remoteTool("get_forecast")),
            client = client(),
        )

        val weatherName = McpRunSnapshot.modelToolName(server.id, "get_weather")
        val forecastName = McpRunSnapshot.modelToolName(server.id, "get_forecast")
        assertEquals(listOf(weatherName, forecastName), result.registeredNames)
        assertTrue(weatherName.startsWith("mcp_server1_get_weather_"))
        assertTrue(weatherName.length <= 64)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(2, dynamicTools.registrations().size)
        val registration = dynamicTools.registrations().first()
        assertTrue(registration.description.startsWith("[MCP·Weather API]"))
        assertTrue(registration.attached)
        assertEquals(RootRequirement.NONE, registration.requirement.rootRequirement)
        assertEquals(2, catalog.schemas(capabilities).size)
        val descriptor = assertNotNull(catalog.descriptors(capabilities).firstOrNull { it.name == weatherName })
        assertTrue(descriptor.external)
        // 相同服务器标识与工具名在服务器改名后仍生成相同名称。
        assertEquals(weatherName, McpToolNaming.registeredName(server.copy(name = "Renamed"), "get_weather"))
        assertTrue(weatherName != McpToolNaming.registeredName(server.copy(id = "server-2"), "get_weather"))
    }

    /** 注销后需求声明与目录条目一并清理。 */
    @Test
    fun `注销后退出动态注册表与工具目录`() {
        val result = registrar.register(
            server = server,
            tools = listOf(remoteTool("get_weather")),
            client = client(),
        )

        val removed = registrar.unregister(result.registeredNames)

        assertEquals(1, removed)
        assertTrue(dynamicTools.registrations().isEmpty())
        assertEquals(null, requirements.find(result.registeredNames.single()))
        assertTrue(catalog.schemas(capabilities).isEmpty())
    }

    /** 与内置工具同名时按动态登记规则拒绝，内置声明保持不变。 */
    @Test
    fun `与内置工具同名时拒绝登记`() {
        val rawNamingRegistrar = McpToolRegistrar(dynamicTools) { _, remoteName -> remoteName }
        val builtIn = assertNotNull(requirements.find("tap"))

        val result = rawNamingRegistrar.register(
            server = server,
            tools = listOf(remoteTool("tap")),
            client = client(),
        )

        assertTrue(result.registeredNames.isEmpty())
        assertEquals(listOf("tap"), result.conflicts)
        assertTrue(dynamicTools.registrations().isEmpty())
        assertEquals(builtIn, requirements.find("tap"))
    }

    /** 远端工具名规范化后重名时只登记第一个。 */
    @Test
    fun `服务器内重名只登记第一个`() {
        val rawNamingRegistrar = McpToolRegistrar(dynamicTools) { serverConfig, remoteName -> "mcp_test_" + remoteName.replace(" ", "_") }
        val result = rawNamingRegistrar.register(
            server = server,
            tools = listOf(remoteTool("get weather"), remoteTool("get_weather")),
            client = client(),
        )

        assertEquals(listOf("mcp_test_get_weather"), result.registeredNames)
        assertEquals(listOf("get_weather"), result.conflicts)
        assertEquals(1, dynamicTools.registrations().size)
    }

    /** 非对象参数 Schema 收敛为对象形态。 */
    @Test
    fun `参数 Schema 收敛为对象`() {
        registrar.register(
            server = server,
            tools = listOf(
                remoteTool("empty_schema", inputSchemaJson = "{}"),
                remoteTool("string_schema", inputSchemaJson = "{\"type\":\"string\"}"),
            ),
            client = client(),
        )

        val schemas = dynamicTools.registrations().associate { registration ->
            registration.name to registration.parameters
        }
        assertTrue(isObjectSchema(assertNotNull(schemas[McpRunSnapshot.modelToolName(server.id, "empty_schema")])))
        assertTrue(isObjectSchema(assertNotNull(schemas[McpRunSnapshot.modelToolName(server.id, "string_schema")])))
    }

    /** 执行器把参数转发到远端 tools/call 并返回文本。 */
    @Test
    fun `执行器调用远端工具`() = runBlocking {
        val transport = McpFakeTransport { request ->
            when (requestMethod(request)) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(protocolVersion = McpProtocolMode.LEGACY),
                    headers = mapOf("Mcp-Session-Id" to "session-1"),
                )

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                McpProtocol.METHOD_TOOL_LIST -> rpcResult(requestId(request), toolListResult(listOf(remoteToolJson("get_weather"))))
                else -> rpcResult(requestId(request), buildJsonObject {
                    put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "晴，26℃") }) })
                })
            }
        }
        val client = McpHttpClient(server, transport)
        val tool = client.discoverTools().tools.single()
        registrar.register(
            server = server,
            tools = listOf(tool),
            client = client,
        )
        val executor = assertNotNull(dynamicTools.registrations().single().executor)

        val text = executor.execute(buildJsonObject { put("city", "Hangzhou") })

        assertTrue(text.contains("晴，26℃"))
        val callRequest = transport.requests.last()
        assertEquals(McpProtocol.METHOD_TOOL_CALL, requestMethod(callRequest))
        assertTrue(requestMethod(callRequest) == McpProtocol.METHOD_TOOL_CALL)
    }

    /** 构造远端工具声明。 */
    private fun remoteTool(
        name: String,
        inputSchemaJson: String = "{\"type\":\"object\",\"properties\":{}}",
    ): McpToolDefinition = McpToolDefinition(
        name = name,
        title = name,
        description = "工具说明",
        inputSchemaJson = inputSchemaJson,
    )

    /** 构造工具列表 JSON。 */
    private fun remoteToolJson(name: String): JsonObject = buildJsonObject {
        put("name", name)
        put("description", "工具说明")
        put("inputSchema", buildJsonObject { put("type", "object") })
    }

    /** 构造不发起请求的客户端。 */
    private fun client(): McpHttpClient = McpHttpClient(server, McpFakeTransport { McpHttpResponse(200) })

    /** 判断 Schema 是否为对象形态。 */
    private fun isObjectSchema(schema: JsonObject): Boolean = schema["type"]?.jsonPrimitive?.content == "object"
}
