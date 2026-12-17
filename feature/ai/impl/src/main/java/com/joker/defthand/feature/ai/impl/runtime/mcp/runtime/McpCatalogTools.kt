package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.takeUtf8Bytes
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * MCP 目录模式的纯逻辑。
 *
 * 启用工具数超过直接模式上限时声明检索与调用两个元工具：检索支持关键词、服务器筛选、分页、
 * Schema 返回开关与响应字节预算，按匹配程度排序并在单条目过大时省略 Schema；调用支持稳定
 * 模型工具名、原始工具名、服务器限定名和可选服务器参数消歧。所有输出均以 JSON 对象构造。
 *
 * @author Joker.X
 */
internal object McpCatalogTools {

    /** 目录检索元工具名。 */
    const val SEARCH_TOOL = "mcp_search_tools"

    /** 目录调用元工具名。 */
    const val CALL_TOOL = "mcp_call_tool"

    /** 默认单页条数。 */
    private const val DEFAULT_LIMIT = 10

    /** 单页最大条数。 */
    private const val MAX_LIMIT = 25

    /** 元工具说明中最多列出的服务器数。 */
    private const val MAX_DESCRIPTION_SERVERS = 8

    /** 检索响应体字节预算。 */
    private const val MAX_RESPONSE_BYTES = 48 * 1024

    /** 单条目 Schema 的字节预算。 */
    private const val MAX_SINGLE_ENTRY_BYTES = 32 * 1024

    /** 单条目说明的最大字节数。 */
    private const val MAX_DESCRIPTION_BYTES = 1_024

    /** 检索结果中最多上报的服务器数。 */
    private const val MAX_REPORTED_SERVERS = 32

    /** 歧义结果中最多列出的候选数。 */
    private const val MAX_AMBIGUOUS_CANDIDATES = 8

    /** 关键词分词正则。 */
    private val QUERY_TOKEN_SPLIT = Regex("[\\s/_.:-]+")

    /** 目标解析结果。 */
    sealed interface Resolution {

        /** 唯一匹配。 */
        data class Matched(val tool: McpRunTool) : Resolution

        /** 多个同名候选。 */
        data class Ambiguous(val candidates: List<McpRunTool>) : Resolution

        /** 未找到匹配。 */
        data object NotFound : Resolution
    }

    /**
     * 判断工具名是否为目录模式元工具。
     *
     * @param name 模型工具名
     * @return 是检索或调用元工具时为 true
     * @author Joker.X
     */
    fun isMetaTool(name: String): Boolean = name == SEARCH_TOOL || name == CALL_TOOL

    /**
     * 构造目录模式的元工具描述。
     *
     * @param snapshot 本次运行的冻结快照
     * @return 工具描述列表
     * @author Joker.X
     */
    fun schemas(snapshot: McpRunSnapshot): List<JsonObject> {
        val summaries = snapshot.serverSummaries()
        val serverPreview = buildString {
            summaries.take(MAX_DESCRIPTION_SERVERS).forEachIndexed { index, (name, count) ->
                if (index > 0) append("、")
                val safeName = name.replace(Regex("[\\r\\n]+"), " ").trim().take(40)
                append(safeName).append("（").append(count).append(" 个）")
            }
            if (summaries.size > MAX_DESCRIPTION_SERVERS) {
                append(" 等 ").append(summaries.size).append(" 台服务器")
            }
        }
        val search = AgentToolSchema.function(
            name = SEARCH_TOOL,
            description = "检索本次会话已启用的 MCP 工具目录并获取参数 Schema。当前共启用 ${snapshot.tools.size} 个 MCP 工具" +
                "（已按目录模式加载，包含：$serverPreview）。调用前先按关键词或服务器名搜索，再将返回的 tool 名传入 $CALL_TOOL 执行。",
            parameters = buildJsonObject {
                put("type", "object")
                put(
                    "properties",
                    buildJsonObject {
                        put("query", prop("string", "可选关键词（空格分词），按服务器名、工具名或说明过滤；省略则按顺序列出。"))
                        put("server", prop("string", "可选服务器名称，仅搜索指定 MCP 服务器的工具。"))
                        put(
                            "limit",
                            buildJsonObject {
                                put("type", "integer")
                                put("description", "单次最多返回数量（1–$MAX_LIMIT，默认 $DEFAULT_LIMIT）。")
                                put("minimum", 1)
                                put("maximum", MAX_LIMIT)
                            },
                        )
                        put(
                            "offset",
                            buildJsonObject {
                                put("type", "integer")
                                put("description", "分页起始偏移，默认 0。")
                                put("minimum", 0)
                            },
                        )
                        put("include_schema", prop("boolean", "是否返回参数 input_schema，默认 true；仅浏览名称列表时可设 false。"))
                    },
                )
            },
        )
        val call = AgentToolSchema.function(
            name = CALL_TOOL,
            description = "调用已启用的 MCP 工具。优先传入 $SEARCH_TOOL 返回的 tool 标识，arguments 按其 input_schema 填写。",
            parameters = buildJsonObject {
                put("type", "object")
                put(
                    "properties",
                    buildJsonObject {
                        put("tool", prop("string", "$SEARCH_TOOL 返回的 tool 标识，或唯一的原始工具名。"))
                        put("server", prop("string", "可选服务器名称，仅在传入原始工具名且跨服务器重名时用于消歧。"))
                        put(
                            "arguments",
                            buildJsonObject {
                                put("type", "object")
                                put("description", "传给目标 MCP 工具的 JSON 参数对象；无参数时省略或传 {}。")
                                put("additionalProperties", true)
                            },
                        )
                    },
                )
                put("required", buildJsonArray { add(JsonPrimitive("tool")) })
            },
        )
        return listOf(search, call)
    }

    /**
     * 在冻结快照内检索工具目录。
     *
     * @param snapshot 本次运行的冻结快照
     * @param args 检索参数对象
     * @return 检索结果 JSON
     * @author Joker.X
     */
    fun search(snapshot: McpRunSnapshot, args: JsonObject): JsonObject {
        val query = args.stringOrEmpty("query").trim()
        val serverFilter = args.stringOrEmpty("server").trim()
        val limit = (args.intOrNull("limit") ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val offset = (args.intOrNull("offset") ?: 0).coerceAtLeast(0)
        val includeSchema = (args["include_schema"] as? JsonPrimitive)?.booleanOrNull ?: true

        val byServer = if (serverFilter.isEmpty()) {
            snapshot.tools
        } else {
            snapshot.tools.filter { tool -> tool.server.name.equals(serverFilter, ignoreCase = true) }
                .ifEmpty { snapshot.tools.filter { tool -> tool.server.name.contains(serverFilter, ignoreCase = true) } }
        }
        val terms = query.split(QUERY_TOKEN_SPLIT)
            .filter(String::isNotEmpty)
            .map { term -> term.lowercase(Locale.ROOT) }
        val normalizedQuery = query.lowercase(Locale.ROOT)
        val matched = if (terms.isEmpty()) {
            byServer
        } else {
            byServer
                .filter { tool ->
                    val haystack = "${tool.server.name}\n${tool.modelName}\n${tool.definition.name}\n" +
                        "${tool.definition.title}\n${tool.definition.description}"
                    val normalized = haystack.lowercase(Locale.ROOT)
                    terms.all(normalized::contains)
                }
                .sortedBy { tool ->
                    val rawName = tool.definition.name.lowercase(Locale.ROOT)
                    val modelName = tool.modelName.lowercase(Locale.ROOT)
                    when {
                        rawName == normalizedQuery || modelName == normalizedQuery -> 0
                        terms.all(rawName::contains) -> 1
                        else -> 2
                    }
                }
        }

        val pageEntries = mutableListOf<JsonObject>()
        var usedBytes = 0
        var truncatedByBudget = false
        for (tool in matched.drop(offset).take(limit)) {
            var entry = buildSearchEntry(tool, includeSchema)
            var entryBytes = entry.toString().toByteArray(Charsets.UTF_8).size
            if (pageEntries.isNotEmpty() && usedBytes + entryBytes > MAX_RESPONSE_BYTES) {
                truncatedByBudget = true
                break
            }
            if (includeSchema && entryBytes > MAX_SINGLE_ENTRY_BYTES) {
                entry = JsonObject(
                    entry.toMutableMap().apply {
                        remove("input_schema")
                        put("schema_omitted", JsonPrimitive(true))
                    },
                )
                entryBytes = entry.toString().toByteArray(Charsets.UTF_8).size
            }
            pageEntries += entry
            usedBytes += entryBytes
        }
        val toolsJson = buildJsonArray { pageEntries.forEach { add(it) } }
        val returned = toolsJson.size
        val hasMore = offset + returned < matched.size
        val serversJson = buildJsonArray {
            snapshot.serverSummaries().take(MAX_REPORTED_SERVERS).forEach { (name, count) ->
                add(buildJsonObject { put("name", name); put("tools", count) })
            }
        }
        return buildJsonObject {
            put("ok", true)
            put("total_enabled", snapshot.tools.size)
            put("matched", matched.size)
            put("offset", offset)
            put("returned", returned)
            put("has_more", hasMore)
            put("servers", serversJson)
            put("tools", toolsJson)
            if (hasMore) put("next_offset", offset + returned)
            if (truncatedByBudget) put("truncated", true)
        }
    }

    /**
     * 解析目录调用目标。
     *
     * 优先按稳定模型工具名匹配；其次在服务器筛选范围内按原始工具名匹配，唯一命中返回 Matched，
     * 多个返回 Ambiguous；无服务器筛选时还支持 `server/tool` 与 `server:tool` 限定名。
     *
     * @param snapshot 本次运行的冻结快照
     * @param rawTool 目标工具名
     * @param serverFilter 可选服务器名称
     * @return 解析结果
     * @author Joker.X
     */
    fun resolveTarget(
        snapshot: McpRunSnapshot,
        rawTool: String,
        serverFilter: String? = null,
    ): Resolution {
        val trimmed = rawTool.trim()
        if (trimmed.isEmpty()) return Resolution.NotFound
        snapshot.resolve(trimmed)?.let { return Resolution.Matched(it) }

        val normalizedServer = serverFilter?.trim()?.takeIf(String::isNotEmpty)
        val candidates = if (normalizedServer != null) {
            snapshot.tools.filter { tool -> tool.server.name.equals(normalizedServer, ignoreCase = true) }
        } else {
            snapshot.tools
        }
        val byRawName = candidates.filter { tool -> tool.definition.name == trimmed }
        if (byRawName.size == 1) return Resolution.Matched(byRawName.single())
        if (byRawName.size > 1) return Resolution.Ambiguous(byRawName)

        if (normalizedServer == null) {
            val qualified = snapshot.tools.filter { tool ->
                trimmed == "${tool.server.name}/${tool.definition.name}" ||
                    trimmed == "${tool.server.name}:${tool.definition.name}"
            }
            if (qualified.size == 1) return Resolution.Matched(qualified.single())
            if (qualified.size > 1) return Resolution.Ambiguous(qualified)
        }
        return Resolution.NotFound
    }

    /**
     * 构造同名候选歧义载荷。
     *
     * @param candidates 候选工具
     * @return 歧义结果 JSON
     * @author Joker.X
     */
    fun ambiguousPayload(candidates: List<McpRunTool>): JsonObject = buildJsonObject {
        put("ok", false)
        put("code", "AMBIGUOUS_MCP_TOOL")
        put("message", "多个 MCP 服务器存在同名工具，请使用精确 tool 标识或指定 server")
        put(
            "candidates",
            buildJsonArray {
                candidates.take(MAX_AMBIGUOUS_CANDIDATES).forEach { candidate ->
                    add(buildJsonObject { put("tool", candidate.modelName); put("server", candidate.server.name) })
                }
            },
        )
    }

    /**
     * 构造单条检索结果。
     *
     * @param tool 工具条目
     * @param includeSchema 是否包含参数 Schema
     * @return 检索条目 JSON
     * @author Joker.X
     */
    private fun buildSearchEntry(tool: McpRunTool, includeSchema: Boolean): JsonObject = buildJsonObject {
        put("tool", tool.modelName)
        put("server", tool.server.name)
        put("name", tool.definition.name)
        tool.definition.title.trim().takeIf(String::isNotEmpty)?.let { put("title", it) }
        tool.definition.description.trim().takeIf(String::isNotEmpty)?.let {
            put("description", it.takeUtf8Bytes(MAX_DESCRIPTION_BYTES))
        }
        tool.definition.readOnlyHint?.let { put("read_only", it) }
        if (includeSchema) {
            put("input_schema", McpRunSnapshot.parseSchemaObject(tool.definition.inputSchemaJson))
        }
    }

    /**
     * 构造属性 Schema 对象。
     *
     * @param type JSON Schema 类型
     * @param description 说明
     * @return 属性对象
     * @author Joker.X
     */
    private fun prop(type: String, description: String): JsonObject = buildJsonObject {
        put("type", type)
        put("description", description)
    }

    /** 读取 JSON 对象中的字符串取值，非字符串时为空字符串。 */
    private fun JsonObject.stringOrEmpty(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    /** 读取 JSON 对象中的整数取值。 */
    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.content?.toIntOrNull()
}
