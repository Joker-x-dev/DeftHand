package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFakeTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpProtocol
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestId
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestMethod
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.rpcResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.testRemoteTool
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.toolListResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthHttp
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP 运行快照与执行器测试。
 *
 * 覆盖直接模式阈值、目录模式元工具与全量可达、哈希命名稳定性、运行快照冻结不随配置变化、
 * 懒加载与 TTL 刷新持久化、工具路由、真实图片回传、歧义消解与 OAuth 未授权失败码。
 *
 * @author Joker.X
 */
class McpRunContextTest {

    /** 构造不发起 OAuth 网络请求的协调器。 */
    private fun oauthManager(repository: TestMcpRepository): McpOAuthManager =
        McpOAuthManager(
            repository = repository,
            client = McpOAuthClient(NoNetworkOAuthHttp),
            dispatcher = Dispatchers.Unconfined,
            nowMillis = { 1_000L },
        )

    /** 构造服务器配置。 */
    private fun server(
        id: String,
        name: String = "Server-$id",
        tools: List<McpToolDefinition> = emptyList(),
        enabledToolNames: Set<String> = tools.mapTo(mutableSetOf()) { it.name },
        protocolMode: String = McpProtocolMode.LATEST,
        lastProtocolVersion: String? = McpProtocolMode.LATEST,
        toolsExpireAt: Long? = null,
        authorizationType: String = McpAuthorizationType.NONE,
        enabled: Boolean = true,
    ): McpServerConfig = McpServerConfig(
        id = id,
        name = name,
        url = "https://mcp.example.com/$id",
        enabled = enabled,
        protocolMode = protocolMode,
        authorizationType = authorizationType,
        tools = tools,
        enabledToolNames = enabledToolNames,
        lastProtocolVersion = lastProtocolVersion,
        toolsExpireAt = toolsExpireAt,
    )

    /** 工具定义。 */
    private fun tool(name: String, description: String = "说明"): McpToolDefinition =
        McpToolDefinition(name = name, description = description, inputSchemaJson = "{\"type\":\"object\"}")

    /** 最多 64 个启用工具直接展开，无目录元工具；超过后切换为两个元工具并保持全部可达。 */
    @Test
    fun `启用工具超过直接模式阈值时切换目录模式`() {
        val directTools = (0 until McpRunSnapshot.DIRECT_TOOL_LIMIT).map { tool("t$it") }
        val direct = McpRunSnapshot.fromServers(listOf(server("s", tools = directTools) to null))
        assertFalse(direct.usesCatalogMode)
        assertEquals(64, direct.descriptors().size)
        assertTrue(direct.descriptors().all { it.name.startsWith("mcp_") && it.schema != null })

        val catalogTools = directTools + tool("tail")
        val catalog = McpRunSnapshot.fromServers(listOf(server("s", tools = catalogTools) to null))
        assertTrue(catalog.usesCatalogMode)
        assertEquals(listOf(McpCatalogTools.SEARCH_TOOL, McpCatalogTools.CALL_TOOL), catalog.descriptors().map { it.name })
        val search = McpCatalogTools.search(catalog, buildJsonObject { put("query", "tail") })
        assertEquals(1, search["matched"]!!.jsonPrimitive.content.toInt())
        val target = McpCatalogTools.resolveTarget(catalog, "tail")
        assertTrue(target is McpCatalogTools.Resolution.Matched)
    }

    /** 稳定哈希名由服务器标识与远端工具名决定，并在刷新前后保持不变。 */
    @Test
    fun `模型工具名稳定且区分服务器与特殊字符`() {
        val first = McpRunSnapshot.modelToolName("server-a", "get weather")
        val again = McpRunSnapshot.modelToolName("server-a", "get weather")
        val otherServer = McpRunSnapshot.modelToolName("server-b", "get weather")
        val otherTool = McpRunSnapshot.modelToolName("server-a", "get_forecast")
        val longName = McpRunSnapshot.modelToolName("服务器-标识很长", "工".repeat(80))

        assertEquals(first, again)
        assertTrue(first != otherServer)
        assertTrue(first != otherTool)
        assertEquals(8, first.takeLast(8).length)
        assertTrue(first.matches(Regex("mcp_[A-Za-z0-9_-]+")))
        assertTrue(longName.startsWith("mcp_server_tool_") || longName.startsWith("mcp_server_"))
        assertTrue(longName.length <= 64)
        // 哈希摘要固定为 8 位十六进制，不同输入的摘要不同。
        assertTrue(first.substringAfterLast('_').matches(Regex("[0-9a-f]{8}")))
        assertTrue(first.substringAfterLast('_') != otherServer.substringAfterLast('_'))
    }

    /** 一次运行冻结的工具快照不随仓库配置更新或停用工具而变化。 */
    @Test
    fun `运行快照冻结不随全局配置变化`() = runBlocking {
        val repository = TestMcpRepository(
            listOf(
                server(
                    id = "s1",
                    name = "Weather",
                    tools = listOf(tool("t1"), tool("t2")),
                    enabledToolNames = setOf("t1"),
                    protocolMode = McpProtocolMode.LEGACY,
                ),
            ),
        )
        val loader = McpRunSnapshotLoader(repository, oauthManager(repository), McpFakeTransport { error("不应刷新") }, { 1_000L })
        val frozen = loader.load()
        assertEquals(listOf("t1"), frozen.tools.map { it.definition.name })

        // 运行开始后修改配置：启用 t2、禁用服务器、增加新工具，都不影响既有快照。
        repository.setToolEnabled("s1", "t2", true)
        repository.setToolEnabled("s1", "t1", false)
        repository.updateServer(server("s1", name = "Weather", tools = listOf(tool("t3")), enabled = false))
        repository.addServer(server("s2", tools = listOf(tool("t9"))), "", null)

        val resolved = assertNotNull(frozen.resolve(McpRunSnapshot.modelToolName("s1", "t1")))
        assertEquals("t1", resolved.definition.name)
        assertEquals(null, frozen.resolve(McpRunSnapshot.modelToolName("s1", "t2")))
        assertEquals(listOf("t1"), frozen.tools.map { it.definition.name })
        assertEquals("Weather", resolved.server.name)
    }

    /** 首次目录缺失时按已启用服务器发现并持久化，TTL 未过期时不重复请求，过期后刷新。 */
    @Test
    fun `加载时发现工具并持久化协议版本与TTL`() = runBlocking {
        val repository = TestMcpRepository(
            listOf(
                server(
                    id = "s1",
                    tools = listOf(tool("t1")),
                    enabledToolNames = setOf("t1"),
                    lastProtocolVersion = null,
                ),
                server(id = "disabled", lastProtocolVersion = null, enabled = false),
                server(id = "legacy", protocolMode = McpProtocolMode.LEGACY, lastProtocolVersion = McpProtocolMode.LEGACY, tools = listOf(tool("legacy_tool"))),
            ),
        )
        var now = 10_000L
        var calls = 0
        val transport = McpFakeTransport { request ->
            assertEquals("tools/list", requestMethod(request))
            calls++
            rpcResult(
                requestId(request),
                toolListResult(
                    tools = listOf(testRemoteTool("t1"), testRemoteTool("t2")),
                    resultType = "complete",
                    ttlMs = 5_000L,
                ),
            )
        }
        val loader = McpRunSnapshotLoader(repository, oauthManager(repository), transport, { now })

        val first = loader.load()
        assertEquals(setOf("t1", "legacy_tool"), first.tools.map { it.definition.name }.toSet())
        assertEquals(1, calls)
        val updated = repository.servers.value.first { it.id == "s1" }
        assertEquals(McpProtocolMode.LATEST, updated.lastProtocolVersion)
        assertEquals(15_000L, updated.toolsExpireAt)
        assertEquals(10_000L, updated.lastRefreshedAt)
        assertEquals(listOf("t1", "t2"), updated.tools.map { it.name })
        assertEquals(setOf("t1"), updated.enabledToolNames)

        // TTL 内不重新发现。
        now = 14_999L
        loader.load()
        assertEquals(1, calls)

        // 过期后重新发现，并保留仍然存在的启用工具。
        now = 15_000L
        val refreshed = loader.load()
        assertEquals(2, calls)
        // 重新发现得到 t1 与 t2，但先前禁用的 t2 不会因刷新被自动启用，快照仍只包含已启用的 t1 与旧协议工具。
        assertEquals(2, refreshed.tools.size)
        assertEquals(setOf("t1", "legacy_tool"), refreshed.tools.map { it.definition.name }.toSet())

        // 停用服务器不触发发现且不进入快照。
        assertFalse(repository.updated.any { it.id == "disabled" })
        assertFalse(first.tools.any { it.server.id == "disabled" })
    }

    /** 执行器调用远端工具并返回文本与真实图片附件，路由层保持本地工具不受影响。 */
    @Test
    fun `执行器回传图片并路由本地与MCP工具`() = runBlocking {
        val tool = tool("get_weather")
        val server = server(id = "s1", name = "Weather", tools = listOf(tool))
        val encoded = Base64.getEncoder().encodeToString("png".toByteArray())
        val transport = McpFakeTransport { request ->
            assertEquals("tools/call", requestMethod(request))
            rpcResult(
                requestId(request),
                buildJsonObject {
                    put("resultType", "complete")
                    put("content", buildJsonArray {
                        add(buildJsonObject { put("type", "text"); put("text", "晴，26℃") })
                        add(buildJsonObject { put("type", "image"); put("mimeType", "image/png"); put("data", encoded) })
                    })
                },
            )
        }
        val repository = TestMcpRepository(listOf(server))
        val snapshot = McpRunSnapshot.fromServers(listOf(server to "token"))
        val executor = McpRunToolExecutor(snapshot, transport, oauthManager(repository))
        val router = McpRunToolRouter(
            snapshot = snapshot,
            mcpExecutor = executor,
            local = ToolExecutor { ToolResult("local-result") },
        )
        val modelName = McpRunSnapshot.modelToolName("s1", "get_weather")

        val mcp = router.execute(ToolCall(id = "1", name = modelName, argumentsJson = "{\"city\":\"杭州\"}"))
        assertTrue(mcp.content.contains("晴，26℃"))
        assertEquals(1, mcp.images.size)
        assertEquals("image/png", mcp.images.single().mimeType)
        assertTrue(mcp.sensitive)
        assertEquals("Bearer token", transport.requests.single().headers["Authorization"])

        val local = router.execute(ToolCall(id = "2", name = "tap", argumentsJson = "{}"))
        assertEquals("local-result", local.content)
        assertTrue(transport.requests.size == 1)
        executor.close()
        // 关闭后不再发起远端调用。
        val (text, _) = executor.execute(modelName, "{}")
        assertTrue(text.contains("MCP_EXECUTOR_CLOSED"))
        assertEquals(1, transport.requests.size)
    }

    /** 目录模式下调用同名工具返回歧义候选，指定服务器后可正确路由。 */
    @Test
    fun `目录模式调用支持歧义消解与服务器筛选`() = runBlocking {
        val shared = tool("shared")
        val filler = (0 until 32).map { index -> tool("filler_$index") }
        val alpha = server(id = "a", name = "Alpha", tools = listOf(shared) + filler)
        val beta = server(id = "b", name = "Beta", tools = listOf(shared) + filler)
        val calls = mutableListOf<String>()
        val transport = McpFakeTransport { request ->
            calls += request.url
            rpcResult(requestId(request), buildJsonObject {
                put("resultType", "complete")
                put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "ok") }) })
            })
        }
        val repository = TestMcpRepository()
        val snapshot = McpRunSnapshot.fromServers(listOf(alpha to "a-token", beta to "b-token"))
        assertTrue(snapshot.usesCatalogMode)
        val executor = McpRunToolExecutor(snapshot, transport, oauthManager(repository))

        val ambiguous = executor.execute(McpCatalogTools.CALL_TOOL, "{\"tool\":\"shared\"}")
        assertTrue(ambiguous.first.contains("AMBIGUOUS_MCP_TOOL"))
        assertTrue(calls.isEmpty())

        val missing = executor.execute(McpCatalogTools.CALL_TOOL, "{\"arguments\":{}}")
        assertTrue(missing.first.contains("INVALID_ARGUMENT"))

        val badArgs = executor.execute(McpCatalogTools.CALL_TOOL, "{\"tool\":\"shared\",\"arguments\":\"oops\"}")
        assertTrue(badArgs.first.contains("INVALID_ARGUMENT"))

        val matched = executor.execute(McpCatalogTools.CALL_TOOL, "{\"tool\":\"shared\",\"server\":\"Beta\",\"arguments\":{}}")
        assertTrue(matched.first.contains("\"ok\":true"))
        assertEquals(listOf("https://mcp.example.com/b"), calls)

        val search = executor.execute(McpCatalogTools.SEARCH_TOOL, "{\"server\":\"Beta\"}")
        assertTrue(search.first.contains("\"total_enabled\":66"))
        assertFalse(executor.contains("mcp_unknown"))
        assertTrue(executor.contains(McpCatalogTools.SEARCH_TOOL))
    }

    /** OAuth 认证缺少可用访问令牌时，执行器返回需重新授权错误码而非泄露请求。 */
    @Test
    fun `OAuth缺少令牌返回重新授权错误码`() = runBlocking {
        val server = server(id = "oauth", tools = listOf(tool("t")), authorizationType = McpAuthorizationType.OAUTH)
        val snapshot = McpRunSnapshot.fromServers(listOf(server to null))
        val executor = McpRunToolExecutor(snapshot, McpFakeTransport { error("不应发起请求") }, oauthManager(TestMcpRepository()))

        val (text, images) = executor.execute(McpRunSnapshot.modelToolName("oauth", "t"), "{}")

        assertTrue(text.contains("MCP_OAUTH_REAUTH_REQUIRED"))
        assertTrue(images.isEmpty())
    }

    /** 目录模式检索结果 JSON 可被解析，工具元数据来自冻结定义。 */
    @Test
    fun `目录检索输出包含服务器汇总`(): Unit = runBlocking {
        val snapshot = McpRunSnapshot.fromServers(listOf(server(id = "s", name = "Weather", tools = listOf(tool("t1", "查询天气"))) to null))
        // 通过单服务器快照直接验证 search 结构（不依赖目录模式阈值）。
        val result = McpCatalogTools.search(snapshot, buildJsonObject { put("query", "天气") })
        val parsed = Json.parseToJsonElement(result.toString()).jsonObject
        val servers = parsed["servers"] as JsonArray
        assertEquals("Weather", servers.single().jsonObject["name"]!!.jsonPrimitive.content)
        val entry = parsed["tools"]!!.jsonArray.single().jsonObject
        assertEquals("t1", entry["name"]!!.jsonPrimitive.content)
        assertNotNull(entry["input_schema"]!!.jsonObject)
    }

    /** 不发起 OAuth 网络请求的假 HTTP 实现。 */
    private object NoNetworkOAuthHttp : McpOAuthHttp {
        override fun get(url: String, cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation): McpOAuthHttpResponse {
            error("OAuth 网络请求未预期")
        }

        override fun postForm(
            url: String,
            form: Map<String, String>,
            headers: Map<String, String>,
            cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation,
        ): McpOAuthHttpResponse = error("OAuth 网络请求未预期")

        override fun postJson(
            url: String,
            json: JsonObject,
            cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation,
        ): McpOAuthHttpResponse = error("OAuth 网络请求未预期")
    }
}
