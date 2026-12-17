package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpToolResultFormatter
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthException
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 单次运行冻结的 MCP 工具条目。
 *
 * 保存模型侧稳定工具名、服务器配置快照、远端工具定义与解析后的访问令牌；运行开始后不再读取可变配置表。
 *
 * @param modelName 面向模型的稳定工具名
 * @param server 运行开始时的服务器配置快照
 * @param definition 远端工具定义
 * @param bearerToken 运行开始时解析的访问令牌
 * @author Joker.X
 */
internal data class McpRunTool(
    val modelName: String,
    val server: McpServerConfig,
    val definition: McpToolDefinition,
    val bearerToken: String?,
)

/**
 * 一次运行冻结的 MCP 工具目录。
 *
 * 启用工具数不超过 [DIRECT_TOOL_LIMIT] 时直接展开为模型工具；超过时切换为目录模式，
 * 以 [McpCatalogTools.SEARCH_TOOL] 与 [McpCatalogTools.CALL_TOOL] 两个元工具覆盖全部工具，
 * 避免超过 Provider 的工具数组上限。
 *
 * @param tools 冻结的工具列表
 * @param truncated 是否达到运行快照工具数安全上限
 * @author Joker.X
 */
internal class McpRunSnapshot(
    val tools: List<McpRunTool>,
    val truncated: Boolean = false,
) {

    /** 模型工具名到条目映射。 */
    private val byModelName = tools.associateBy(McpRunTool::modelName)

    /** 是否使用目录模式。 */
    val usesCatalogMode: Boolean
        get() = tools.size > DIRECT_TOOL_LIMIT

    /**
     * 按模型工具名查找冻结条目。
     *
     * @param modelName 模型工具名
     * @return 条目，不存在时为 null
     * @author Joker.X
     */
    fun resolve(modelName: String): McpRunTool? = byModelName[modelName]

    /**
     * 按服务器名称汇总启用工具数。
     *
     * @return 服务器名称与工具数列表
     * @author Joker.X
     */
    fun serverSummaries(): List<Pair<String, Int>> {
        val counts = LinkedHashMap<String, Int>()
        tools.forEach { tool -> counts[tool.server.name] = (counts[tool.server.name] ?: 0) + 1 }
        return counts.entries.map { it.key to it.value }
    }

    /**
     * 生成本次运行发布给模型的 MCP 工具描述列表。
     *
     * @return 直接模式为每个启用工具一项，目录模式为检索与调用两个元工具
     * @author Joker.X
     */
    fun descriptors(): List<AgentToolDescriptor> {
        if (usesCatalogMode) {
            return McpCatalogTools.schemas(this).map { schema ->
                val function = schema["function"]!!.jsonObject
                val name = (function["name"] as JsonPrimitive).content
                val description = (function["description"] as? JsonPrimitive)?.content.orEmpty()
                val parameters = function["parameters"]!!.jsonObject
                mcpDescriptor(name, description, parameters, sensitive = false)
            }
        }
        return tools.map { tool ->
            val description = buildString {
                append("MCP 服务器「").append(tool.server.name).append("」提供的工具")
                tool.definition.description.trim().takeIf { it.isNotBlank() }?.let { append("。 ").append(it) }
            }
            mcpDescriptor(
                name = tool.modelName,
                description = description,
                parameters = parseSchemaObject(tool.definition.inputSchemaJson),
                sensitive = true,
            )
        }
    }

    /**
     * 构造远端工具的目录条目。
     *
     * @param name 模型工具名
     * @param description 工具说明
     * @param parameters 参数 Schema
     * @param sensitive 原始参数与结果是否禁止进入持久会话
     * @return 工具目录条目
     * @author Joker.X
     */
    private fun mcpDescriptor(
        name: String,
        description: String,
        parameters: JsonObject,
        sensitive: Boolean,
    ): AgentToolDescriptor = AgentToolDescriptor(
        name = name,
        description = description,
        enabled = true,
        sensitive = sensitive,
        requirement = LocalToolRequirement(RootRequirement.NONE),
        external = true,
        schema = AgentToolSchema.function(name = name, description = description, parameters = parameters),
        group = EXTERNAL_TOOL_GROUP,
    )

    companion object {

        /** 空快照。 */
        val EMPTY = McpRunSnapshot(emptyList())

        /** 直接模式允许的最大工具数。 */
        const val DIRECT_TOOL_LIMIT = 64

        /** 运行快照工具数安全上限。 */
        const val MAX_SNAPSHOT_TOOLS = 4_096

        /** 外部工具在目录索引中的分组名称。 */
        const val EXTERNAL_TOOL_GROUP = "外部工具"

        /**
         * 按服务器配置与访问令牌投影快照。
         *
         * @param entries 服务器配置与解析后的访问令牌
         * @return 冻结快照
         * @author Joker.X
         */
        internal fun fromServers(entries: List<Pair<McpServerConfig, String?>>): McpRunSnapshot {
            val projected = mutableListOf<McpRunTool>()
            var truncated = false
            entries.forEach { (server, bearerToken) ->
                server.activeTools.forEach { tool ->
                    if (projected.size >= MAX_SNAPSHOT_TOOLS) {
                        truncated = true
                        return@forEach
                    }
                    projected += McpRunTool(
                        modelName = modelToolName(server.id, tool.name),
                        server = server,
                        definition = tool,
                        bearerToken = bearerToken,
                    )
                }
            }
            return McpRunSnapshot(projected, truncated = truncated)
        }

        /**
         * 解析工具参数 Schema。
         *
         * @param rawSchema Schema JSON 文本
         * @return 对象 Schema，非法时回落空对象 Schema
         * @author Joker.X
         */
        internal fun parseSchemaObject(rawSchema: String): JsonObject =
            runCatching {
                com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpJsonRpc.json
                    .parseToJsonElement(rawSchema) as? JsonObject
            }.getOrNull() ?: JsonObject(emptyMap())

        /**
         * 计算稳定模型工具名。
         *
         * 名称由服务器标识片段、远端工具名合法片段与服务器标识+远端工具名的 SHA-256 前 8 位十六进制组成，
         * 保证不同服务器或特殊字符名不会相互覆盖，并在刷新前后保持稳定。
         *
         * @param serverId 服务器标识
         * @param toolName 远端工具名
         * @return 模型工具名
         * @author Joker.X
         */
        internal fun modelToolName(serverId: String, toolName: String): String {
            val serverPart = serverId.lowercase().filter { char -> char in 'a'..'z' || char in '0'..'9' }.take(8).ifBlank { "server" }
            val normalized = toolName
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                .trim('_')
                .take(30)
                .ifBlank { "tool" }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$serverId\u0000$toolName".toByteArray())
                .take(4)
                .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            return "mcp_${serverPart}_${normalized}_$digest"
        }
    }
}

/**
 * 运行期 MCP 快照加载器。
 *
 * 在受理运行时读取已启用服务器，解析认证令牌；目录尚未发现或现代协议目录 TTL 已过期时先刷新并写回配置。
 * OAuth 凭据不可用时尝试使用已有目录，但不以缺失令牌发起刷新；加载结果作为单次运行冻结的快照。
 *
 * @param repository 服务器配置与凭据仓库
 * @param oauthManager OAuth 令牌协调器
 * @param transport 传输层实现
 * @param nowMillis 当前时间来源
 * @author Joker.X
 */
@Singleton
internal class McpRunSnapshotLoader(
    private val repository: McpServerRepository,
    private val oauthManager: McpOAuthManager,
    private val transport: McpHttpTransport,
    private val nowMillis: () -> Long,
) {

    /** 依赖注入入口，使用系统时钟。 */
    @Inject
    constructor(
        repository: McpServerRepository,
        oauthManager: McpOAuthManager,
        transport: McpHttpTransport,
    ) : this(repository, oauthManager, transport, System::currentTimeMillis)

    /**
     * 加载本次运行的冻结快照。
     *
     * @return 冻结快照
     * @author Joker.X
     */
    /**
     * 为冻结快照创建本次运行专属的执行器。
     *
     * @param snapshot 运行快照
     * @return MCP 工具执行器
     * @author Joker.X
     */
    fun createExecutor(snapshot: McpRunSnapshot): McpRunToolExecutor =
        McpRunToolExecutor(snapshot, transport, oauthManager)

    /**
     * 加载本次运行的冻结快照。
     *
     * @return 冻结快照
     * @author Joker.X
     */
    suspend fun load(): McpRunSnapshot {
        val loaded = mutableListOf<Pair<McpServerConfig, String?>>()
        val now = nowMillis()
        repository.servers.value.filter { it.enabled }.forEach { configured ->
            val bearerToken = runCatching { oauthManager.resolveAccessToken(configured) }.getOrNull()
            val expireAt = configured.toolsExpireAt
            val needsRefresh = configured.lastProtocolVersion == null ||
                (configured.lastProtocolVersion == McpProtocolMode.LATEST &&
                    (expireAt == null || expireAt <= now))
            val canAttemptRefresh = configured.authorizationType != McpAuthorizationType.OAUTH ||
                !bearerToken.isNullOrBlank()
            val server = if (needsRefresh && canAttemptRefresh) {
                runCatching {
                    discoverAndPersist(configured, bearerToken)
                }.getOrNull()
                    ?: if (configured.tools.isNotEmpty()) configured else return@forEach
            } else {
                configured
            }
            loaded += server to bearerToken
        }
        return McpRunSnapshot.fromServers(loaded)
    }

    /**
     * 发现工具目录并写回服务器配置。
     *
     * @param configured 已保存配置
     * @param bearerToken 访问令牌
     * @return 更新后的配置
     * @author Joker.X
     */
    private suspend fun discoverAndPersist(configured: McpServerConfig, bearerToken: String?): McpServerConfig {
        val client = McpHttpClient(
            server = configured,
            transport = transport,
            bearerToken = bearerToken,
            onUnauthorizedRefresh = { rejected ->
                if (configured.authorizationType == McpAuthorizationType.OAUTH) {
                    oauthManager.refreshOnUnauthorized(configured, rejected)
                } else {
                    null
                }
            },
        )
        val discovery = try {
            client.discoverTools()
        } catch (failure: Exception) {
            runCatching { client.close() }
            throw failure
        }
        runCatching { client.close() }
        val refreshedAt = nowMillis()
        val available = discovery.tools.mapTo(mutableSetOf()) { tool -> tool.name }
        val refreshed = configured.copy(
            tools = discovery.tools,
            enabledToolNames = configured.enabledToolNames.intersect(available),
            lastRefreshedAt = refreshedAt,
            lastProtocolVersion = discovery.protocolVersion,
            toolsExpireAt = discovery.cacheTtlMs?.let { ttl ->
                if (ttl > Long.MAX_VALUE - refreshedAt) Long.MAX_VALUE else refreshedAt + ttl
            },
            toolsTruncationReason = discovery.truncation,
        )
        repository.updateServer(refreshed).getOrThrow()
        return refreshed
    }
}

/**
 * 运行期 MCP 工具执行器。
 *
 * 只解析本次运行冻结快照中的工具；目录模式下按元工具名分派检索与调用。每个服务器懒创建 HTTP 客户端并在
 * 运行结束时尽力释放旧协议会话。OAuth 令牌缺失、过期或收到要求重新授权的 401/403 时返回稳定错误码。
 *
 * @param snapshot 本次运行冻结的工具快照
 * @param transport 传输层实现
 * @param oauthManager OAuth 令牌协调器
 * @author Joker.X
 */
internal class McpRunToolExecutor(
    private val snapshot: McpRunSnapshot,
    private val transport: McpHttpTransport,
    private val oauthManager: McpOAuthManager,
) : AutoCloseable {

    /** 生命周期锁。 */
    private val lock = Any()

    /** 服务器标识到客户端的映射。 */
    private val clients = mutableMapOf<String, McpHttpClient>()

    /** 是否已关闭。 */
    private var closed: Boolean = false

    /**
     * 判断冻结快照是否包含指定模型工具（目录模式下包含两个元工具）。
     *
     * @param modelName 模型工具名
     * @return 包含时为 true
     * @author Joker.X
     */
    fun contains(modelName: String): Boolean =
        snapshot.resolve(modelName) != null || (snapshot.usesCatalogMode && McpCatalogTools.isMetaTool(modelName))

    /**
     * 执行一次模型工具调用。
     *
     * @param modelName 模型工具名
     * @param argumentsJson 工具参数 JSON 文本
     * @return 结构化结果文本与真实图片附件
     * @author Joker.X
     */
    suspend fun execute(modelName: String, argumentsJson: String): Pair<String, List<com.joker.defthand.feature.ai.api.model.agent.ModelImage>> {
        if (synchronized(lock) { closed }) return failure("MCP_EXECUTOR_CLOSED", "MCP 工具执行器已关闭") to emptyList()
        if (snapshot.usesCatalogMode) {
            when (modelName) {
                McpCatalogTools.SEARCH_TOOL -> return executeCatalogSearch(argumentsJson)
                McpCatalogTools.CALL_TOOL -> return executeCatalogCall(argumentsJson)
            }
        }
        val tool = snapshot.resolve(modelName) ?: return failure("UNKNOWN_MCP_TOOL", "MCP 工具未在本次运行中启用") to emptyList()
        val arguments = runCatching { parseObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return failure("INVALID_ARGUMENT", "MCP 工具参数不是 JSON object") to emptyList()
        return invokeTool(tool, arguments)
    }

    /**
     * 执行目录检索。
     *
     * @param argumentsJson 检索参数 JSON 文本
     * @return 检索结果文本
     * @author Joker.X
     */
    private suspend fun executeCatalogSearch(argumentsJson: String): Pair<String, List<com.joker.defthand.feature.ai.api.model.agent.ModelImage>> {
        val args = runCatching { parseObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return failure("INVALID_ARGUMENT", "搜索参数不是 JSON object") to emptyList()
        return McpCatalogTools.search(snapshot, args).toString() to emptyList()
    }

    /**
     * 执行目录调用：解析目标工具、校验参数字段并路由到冻结条目。
     *
     * @param argumentsJson 调用参数 JSON 文本
     * @return 工具结果文本与图片附件
     * @author Joker.X
     */
    private suspend fun executeCatalogCall(argumentsJson: String): Pair<String, List<com.joker.defthand.feature.ai.api.model.agent.ModelImage>> {
        val args = runCatching { parseObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            ?: return failure("INVALID_ARGUMENT", "调用参数不是 JSON object") to emptyList()
        val targetName = (args["tool"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        if (targetName.isEmpty()) {
            return failure("INVALID_ARGUMENT", "缺少必填参数 tool，请先通过 ${McpCatalogTools.SEARCH_TOOL} 查询") to emptyList()
        }
        val serverFilter = (args["server"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf(String::isNotEmpty)
        val toolArguments = when (val raw = args["arguments"]) {
            null, is JsonNull -> JsonObject(emptyMap())
            is JsonObject -> raw
            else -> return failure("INVALID_ARGUMENT", "参数 arguments 必须是 JSON object") to emptyList()
        }
        return when (val resolution = McpCatalogTools.resolveTarget(snapshot, targetName, serverFilter)) {
            is McpCatalogTools.Resolution.Matched -> invokeTool(resolution.tool, toolArguments)
            is McpCatalogTools.Resolution.Ambiguous -> McpCatalogTools.ambiguousPayload(resolution.candidates).toString() to emptyList()
            McpCatalogTools.Resolution.NotFound -> failure(
                "UNKNOWN_MCP_TOOL",
                "未找到已启用的 MCP 工具，请先调用 ${McpCatalogTools.SEARCH_TOOL} 确认名称",
            ) to emptyList()
        }
    }

    /**
     * 调用远端工具并适配结果。
     *
     * @param tool 冻结工具条目
     * @param arguments 工具参数
     * @return 结构化结果文本与图片附件
     * @author Joker.X
     */
    private suspend fun invokeTool(tool: McpRunTool, arguments: JsonObject): Pair<String, List<com.joker.defthand.feature.ai.api.model.agent.ModelImage>> {
        if (tool.server.authorizationType == McpAuthorizationType.OAUTH && tool.bearerToken.isNullOrBlank()) {
            return failure(
                "MCP_OAUTH_REAUTH_REQUIRED",
                "MCP 服务器「${tool.server.name}」的 OAuth 授权已失效或未完成，请前往「MCP 服务器」重新授权",
            ) to emptyList()
        }
        return try {
            val client = clientFor(tool)
                ?: return failure("MCP_EXECUTOR_CLOSED", "MCP 工具执行器已关闭") to emptyList()
            val result = client.callTool(tool.definition, arguments)
            result.text to result.images
        } catch (failure: McpOAuthException) {
            if (failure.requiresReauthorization) {
                failure("MCP_OAUTH_REAUTH_REQUIRED", "MCP 服务器「${tool.server.name}」的 OAuth 授权已过期，请前往「MCP 服务器」重新授权") to emptyList()
            } else {
                failure("MCP_CALL_FAILED", "MCP 工具调用失败") to emptyList()
            }
        } catch (failure: com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure.HttpStatus) {
            if (isOAuthAuthFailure(tool.server, failure)) {
                failure("MCP_OAUTH_REAUTH_REQUIRED", "MCP 服务器「${tool.server.name}」需要重新完成 OAuth 授权，请前往「MCP 服务器」重新授权") to emptyList()
            } else {
                failure("MCP_CALL_FAILED", "MCP 工具调用失败") to emptyList()
            }
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            failure("MCP_CALL_FAILED", "MCP 工具调用失败") to emptyList()
        }
    }

    /**
     * 判断 HTTP 失败是否要求重新完成 OAuth 授权。
     *
     * @param server 服务器配置快照
     * @param failure HTTP 失败
     * @return 401 或 403 insufficient_scope 且服务器使用 OAuth 时为 true
     * @author Joker.X
     */
    private fun isOAuthAuthFailure(
        server: McpServerConfig,
        failure: com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure.HttpStatus,
    ): Boolean {
        if (server.authorizationType != McpAuthorizationType.OAUTH) return false
        if (failure.statusCode == 401) return true
        if (failure.statusCode == 403) {
            val challenge = failure.wwwAuthenticate?.let { value -> McpOAuthClient.parseBearerChallenge(value.lines()) }
            return challenge?.error == "insufficient_scope"
        }
        return false
    }

    /**
     * 获取或懒创建服务器客户端。
     *
     * @param tool 冻结工具条目
     * @return 客户端，执行器已关闭时为 null
     * @author Joker.X
     */
    private fun clientFor(tool: McpRunTool): McpHttpClient? = synchronized(lock) {
        if (closed) return null
        clients[tool.server.id] ?: McpHttpClient(
            server = tool.server,
            transport = transport,
            bearerToken = tool.bearerToken,
            onUnauthorizedRefresh = if (tool.server.authorizationType == McpAuthorizationType.OAUTH) {
                { rejected -> oauthManager.refreshOnUnauthorized(tool.server, rejected) }
            } else {
                null
            },
        ).also { client -> clients[tool.server.id] = client }
    }

    /** 关闭执行器并尽力释放全部客户端旧协议会话。 */
    override fun close() {
        val closing = synchronized(lock) {
            if (closed) return
            closed = true
            clients.values.toList().also { clients.clear() }
        }
        closing.forEach { client -> runCatching { kotlinx.coroutines.runBlocking { client.close() } } }
    }

    /**
     * 构造统一失败载荷。
     *
     * @param code 稳定错误码
     * @param message 可读说明
     * @return 失败载荷 JSON 文本
     * @author Joker.X
     */
    private fun failure(code: String, message: String): String = buildJsonObject {
        put("ok", false)
        put("code", code)
        put("message", message)
    }.toString()

    /**
     * 将参数 JSON 文本解析为对象。
     *
     * @param text JSON 文本
     * @return JSON 对象
     * @author Joker.X
     */
    private fun parseObject(text: String): JsonObject =
        com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpJsonRpc.json
            .parseToJsonElement(text) as? JsonObject ?: JsonObject(emptyMap())
}

/**
 * 将本次运行的冻结 MCP 工具路由与本地工具分派器组合为统一工具执行入口。
 *
 * 只有冻结快照中存在的模型工具名（目录模式下含检索与调用元工具）才路由到 MCP 执行器，
 * 其余调用原样交给本地工具分派器；远端工具结果标记为敏感，避免原始外部内容写入持久会话。
 *
 * @param snapshot 本次运行冻结的 MCP 工具快照
 * @param mcpExecutor 本次运行专属的 MCP 执行器
 * @param local 本地工具执行器
 * @author Joker.X
 */
internal class McpRunToolRouter(
    private val snapshot: McpRunSnapshot,
    private val mcpExecutor: McpRunToolExecutor,
    private val local: com.joker.defthand.feature.ai.api.model.agent.ToolExecutor,
) : com.joker.defthand.feature.ai.api.model.agent.ToolExecutor {

    /**
     * 执行一次工具调用。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果，MCP 工具携带结构化结果文本与图片附件
     * @author Joker.X
     */
    override fun execute(toolCall: com.joker.defthand.feature.ai.api.model.agent.ToolCall): com.joker.defthand.feature.ai.api.model.agent.ToolResult {
        if (!mcpExecutor.contains(toolCall.name)) return local.execute(toolCall)
        val (text, images) = kotlinx.coroutines.runBlocking {
            mcpExecutor.execute(toolCall.name, toolCall.argumentsJson)
        }
        return com.joker.defthand.feature.ai.api.model.agent.ToolResult(
            content = text,
            images = images,
            sensitive = true,
        )
    }
}
