package com.joker.defthand.feature.ai.impl.runtime.debug

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** 系统消息角色。 */
internal const val ROLE_SYSTEM = "system"

/** 用户消息角色。 */
internal const val ROLE_USER = "user"

/** 助手消息角色。 */
internal const val ROLE_ASSISTANT = "assistant"

/** 工具消息角色。 */
internal const val ROLE_TOOL = "tool"

/**
 * 调试页的消息视图。
 *
 * 由请求或响应记录中的消息对象解析得到，保留正文、思考、工具调用与工具调用标识；
 * 多模态正文折叠为文本并附加图片占位，原始结构仍可通过请求 JSON 查看。
 *
 * @property role 协议角色
 * @property content 折叠后的正文文本
 * @property contentJson 非标量正文的原始 JSON，标量正文时为空
 * @property reasoningContent 思考内容
 * @property toolCalls 工具调用列表
 * @property toolCallId 工具消息关联的调用标识
 * @author Joker.X
 */
internal data class AgentDebugMessageInfo(
    val role: String,
    val content: String,
    val contentJson: String,
    val reasoningContent: String,
    val toolCalls: List<AgentDebugToolCallInfo>,
    val toolCallId: String,
)

/**
 * 调试页的工具调用视图。
 *
 * @property id 调用标识
 * @property name 工具名
 * @property arguments 参数文本
 * @author Joker.X
 */
internal data class AgentDebugToolCallInfo(
    val id: String,
    val name: String,
    val arguments: String,
)

/**
 * 调试页的工具声明视图。
 *
 * @property name 工具名
 * @property description 工具说明
 * @property parametersJson 参数 Schema 文本
 * @property schemaJson 完整函数声明 JSON
 * @author Joker.X
 */
internal data class AgentDebugToolInfo(
    val name: String,
    val description: String,
    val parametersJson: String,
    val schemaJson: String,
)

/**
 * 调试页的请求视图。
 *
 * 对应一次模型请求的完整上下文：模型参数、系统提示词、消息列表与工具声明；
 * 字段缺失时使用空字符串或 false，原始报文保留在 [raw]。
 *
 * @property purpose 请求用途
 * @property providerId 服务商标识
 * @property providerName 服务商名称
 * @property providerType 协议类型
 * @property baseUrl 接口地址
 * @property model 模型标识
 * @property modelDisplayName 模型显示名
 * @property contextWindow 上下文窗口 Token 数
 * @property hasApiKey 是否携带 API Key
 * @property thinkingEnabled 是否开启思考
 * @property reasoningEffort 思考强度
 * @property autoCompactionEnabled 是否开启自动压缩
 * @property terminalTools 是否允许终端工具
 * @property browserTools 是否允许浏览器工具
 * @property deviceDirectTools 是否允许设备直接操作
 * @property deviceSensitiveReadTools 是否允许设备敏感读取
 * @property deviceSensitiveActionTools 是否允许设备敏感操作
 * @property hostedWebSearchEnabled 是否开启托管联网
 * @property extraBodyJson 自定义请求体 JSON
 * @property customHeaderCount 自定义请求头数量
 * @property customBodyCount 自定义请求体字段数量
 * @property systemPrompt 配置中的自定义系统提示词
 * @property messages 请求消息列表，包含系统提示词
 * @property tools 工具声明列表
 * @property raw 原始请求 JSON
 * @author Joker.X
 */
internal data class AgentDebugRequestInfo(
    val purpose: String,
    val providerId: String,
    val providerName: String,
    val providerType: String,
    val baseUrl: String,
    val model: String,
    val modelDisplayName: String,
    val contextWindow: Int,
    val hasApiKey: Boolean,
    val thinkingEnabled: Boolean,
    val reasoningEffort: String,
    val autoCompactionEnabled: Boolean,
    val terminalTools: Boolean,
    val browserTools: Boolean,
    val deviceDirectTools: Boolean,
    val deviceSensitiveReadTools: Boolean,
    val deviceSensitiveActionTools: Boolean,
    val hostedWebSearchEnabled: Boolean,
    val extraBodyJson: String,
    val customHeaderCount: Int,
    val customBodyCount: Int,
    val systemPrompt: String,
    val messages: List<AgentDebugMessageInfo>,
    val tools: List<AgentDebugToolInfo>,
    val raw: String,
) {

    /** 请求中的系统消息。 */
    val systemMessages: List<AgentDebugMessageInfo>
        get() = messages.filter { message -> message.role == ROLE_SYSTEM }

    /** 请求中的非系统消息。 */
    val conversationMessages: List<AgentDebugMessageInfo>
        get() = messages.filter { message -> message.role != ROLE_SYSTEM }
}

/**
 * 调试页的响应视图。
 *
 * @property stopReason 结束原因
 * @property model 模型标识
 * @property providerType 协议类型
 * @property assistant 助手消息
 * @property raw 原始响应 JSON
 * @author Joker.X
 */
internal data class AgentDebugResponseInfo(
    val stopReason: String,
    val model: String,
    val providerType: String,
    val assistant: AgentDebugMessageInfo?,
    val raw: String,
)

/**
 * 单个轮次的调试视图。
 *
 * 把同一轮次内的请求、响应、工具、引擎与错误记录归并成一张卡片；轮次按首次记录的顺序排列，
 * 轮次为 0 的记录同样保留并单独成组。
 *
 * @property round 轮次序号，0 表示未分轮
 * @property runId 所属运行标识，用于区分同一会话内多次运行从 1 重新计数的轮次
 * @property request 请求视图，记录缺失或解析失败时为 null
 * @property response 响应视图，记录缺失或解析失败时为 null
 * @property requestRaw 原始请求 JSON
 * @property responseRaw 原始响应 JSON
 * @property toolRecords 工具调用与结果记录
 * @property engineRecords 端侧引擎记录
 * @property errorRecords 错误记录
 * @property records 本轮全部记录，按时间正序
 * @author Joker.X
 */
internal data class AgentDebugRound(
    val round: Int,
    val runId: String = "",
    val request: AgentDebugRequestInfo?,
    val response: AgentDebugResponseInfo?,
    val requestRaw: String,
    val responseRaw: String,
    val toolRecords: List<AgentDebugTrace.Record>,
    val engineRecords: List<AgentDebugTrace.Record>,
    val errorRecords: List<AgentDebugTrace.Record>,
    val records: List<AgentDebugTrace.Record>,
) {

    /** 列表与折叠区块的稳定键；旧记录没有运行标识时按轮次归并。 */
    val key: String get() = if (runId.isEmpty()) "round-" + round else "run-" + runId + "-round-" + round
}

/**
 * 调试记录结构化解析。
 *
 * 把运行原始记录的 JSON 报文拆分为请求参数、上下文消息、工具声明、模型响应与工具执行等可展开区块；
 * 解析失败时保留原始文本，由调用方在原始数据区展示，不抛出异常。
 *
 * @author Joker.X
 */
internal object AgentDebugDetails {

    /** 宽松解析配置，兼容缺失字段与未知字段。 */
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * 把运行记录按运行标识与轮次归并。
     *
     * 每次运行都从第 1 轮重新计数，分组键同时包含运行标识；缺少运行标识的记录沿用按轮次归并。
     *
     * @param records 当前会话的运行记录，按时间正序
     * @return 按首次出现顺序排列的轮次视图
     * @author Joker.X
     */
    fun rounds(records: List<AgentDebugTrace.Record>): List<AgentDebugRound> =
        records.groupBy { record -> record.runId to record.round }
            .values
            .sortedBy { group -> group.minOf { record -> record.sequence } }
            .map { group ->
                val ordered = group.sortedBy { record -> record.sequence }
                val requestRecord = ordered.lastOrNull { record -> record.kind == AgentDebugTrace.Kind.REQUEST }
                val responseRecord = ordered.lastOrNull { record -> record.kind == AgentDebugTrace.Kind.RESPONSE }
                AgentDebugRound(
                    round = ordered.first().round,
                    runId = ordered.first().runId,
                    request = requestRecord?.let { record -> request(record.detail) },
                    response = responseRecord?.let { record -> response(record.detail) },
                    requestRaw = requestRecord?.detail.orEmpty(),
                    responseRaw = responseRecord?.detail.orEmpty(),
                    toolRecords = ordered.filter { record -> record.kind == AgentDebugTrace.Kind.TOOL },
                    engineRecords = ordered.filter { record -> record.kind == AgentDebugTrace.Kind.ENGINE },
                    errorRecords = ordered.filter { record -> record.kind == AgentDebugTrace.Kind.ERROR },
                    records = ordered,
                )
            }

    /**
     * 解析一次模型请求记录。
     *
     * @param raw 请求记录明细 JSON
     * @return 请求视图，明细不是 JSON 对象时为 null
     * @author Joker.X
     */
    fun request(raw: String): AgentDebugRequestInfo? {
        val obj = parseObject(raw) ?: return null
        val messages = (obj["messages"] as? JsonArray)
            ?.mapNotNull { element -> (element as? JsonObject)?.let(::message) }
            .orEmpty()
        val tools = (obj["tools"] as? JsonArray)
            ?.mapNotNull { element -> (element as? JsonObject)?.let(::tool) }
            .orEmpty()
        return AgentDebugRequestInfo(
            purpose = obj.string("purpose"),
            providerId = obj.string("providerId"),
            providerName = obj.string("providerName"),
            providerType = obj.string("providerType"),
            baseUrl = obj.string("baseUrl"),
            model = obj.string("model"),
            modelDisplayName = obj.string("modelDisplayName"),
            contextWindow = obj.int("contextWindow"),
            hasApiKey = obj.string("apiKey").isNotEmpty(),
            thinkingEnabled = obj.boolean("thinkingEnabled"),
            reasoningEffort = obj.string("reasoningEffort"),
            autoCompactionEnabled = obj.boolean("autoCompactionEnabled"),
            terminalTools = obj.boolean("terminalTools"),
            browserTools = obj.boolean("browserTools"),
            deviceDirectTools = obj.boolean("deviceDirectTools"),
            deviceSensitiveReadTools = obj.boolean("deviceSensitiveReadTools"),
            deviceSensitiveActionTools = obj.boolean("deviceSensitiveActionTools"),
            hostedWebSearchEnabled = obj.boolean("hostedWebSearchEnabled"),
            extraBodyJson = obj.string("extraBodyJson"),
            customHeaderCount = (obj["customHeaders"] as? JsonArray)?.size ?: 0,
            customBodyCount = (obj["customBody"] as? JsonArray)?.size ?: 0,
            systemPrompt = obj.string("systemPrompt"),
            messages = messages,
            tools = tools,
            raw = raw,
        )
    }

    /**
     * 解析一次模型响应记录。
     *
     * @param raw 响应记录明细 JSON
     * @return 响应视图，明细不是 JSON 对象时为 null
     * @author Joker.X
     */
    fun response(raw: String): AgentDebugResponseInfo? {
        val obj = parseObject(raw) ?: return null
        return AgentDebugResponseInfo(
            stopReason = obj.string("stopReason"),
            model = obj.string("model"),
            providerType = obj.string("providerType"),
            assistant = (obj["assistant"] as? JsonObject)?.let(::message),
            raw = raw,
        )
    }

    /**
     * 解析消息对象。
     *
     * @param obj 消息 JSON 对象
     * @return 消息视图
     * @author Joker.X
     */
    private fun message(obj: JsonObject): AgentDebugMessageInfo {
        val contentElement = obj["content"]
        val contentJson = when (contentElement) {
            null, is JsonNull, is JsonPrimitive -> ""
            else -> contentElement.toString()
        }
        return AgentDebugMessageInfo(
            role = obj.string("role"),
            content = contentText(contentElement),
            contentJson = contentJson,
            reasoningContent = obj.string("reasoning_content"),
            toolCalls = toolCalls(obj["tool_calls"]),
            toolCallId = obj.string("tool_call_id"),
        )
    }

    /**
     * 折叠多模态正文为文本。
     *
     * 文本片段按行拼接，图片片段替换为占位文本，其余对象返回原始 JSON。
     *
     * @param element 正文 JSON 元素
     * @return 可读正文
     * @author Joker.X
     */
    private fun contentText(element: JsonElement?): String = when (element) {
        null, is JsonNull -> ""
        is JsonPrimitive -> element.contentOrNull.orEmpty()
        is JsonArray -> element.mapNotNull { part ->
            when (part) {
                is JsonPrimitive -> part.contentOrNull
                is JsonObject -> when (part.string("type")) {
                    "text", "input_text", "output_text" -> part.string("text")
                    "image_url", "input_image", "image" -> "[图片]"
                    else -> part.string("text").ifBlank { null }
                }
                else -> null
            }
        }.filter { text -> text.isNotEmpty() }.joinToString("\n")
        is JsonObject -> element.toString()
    }

    /**
     * 解析工具调用列表。
     *
     * @param element 工具调用 JSON 元素
     * @return 工具调用视图列表
     * @author Joker.X
     */
    private fun toolCalls(element: JsonElement?): List<AgentDebugToolCallInfo> {
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val function = obj["function"] as? JsonObject
            val name = function?.string("name") ?: obj.string("name")
            val argumentsElement = function?.get("arguments") ?: obj["arguments"]
            val arguments = when (argumentsElement) {
                null, is JsonNull -> ""
                is JsonPrimitive -> argumentsElement.contentOrNull.orEmpty()
                else -> argumentsElement.toString()
            }
            if (name.isBlank() && arguments.isBlank()) return@mapNotNull null
            AgentDebugToolCallInfo(
                id = obj.string("id"),
                name = name,
                arguments = arguments,
            )
        }
    }

    /**
     * 解析工具声明。
     *
     * 兼容 OpenAI 的 `function` 包装与扁平的函数对象。
     *
     * @param obj 工具声明 JSON 对象
     * @return 工具声明视图
     * @author Joker.X
     */
    private fun tool(obj: JsonObject): AgentDebugToolInfo {
        val function = obj["function"] as? JsonObject ?: obj
        val parameters = function["parameters"] ?: function["input_schema"]
        return AgentDebugToolInfo(
            name = function.string("name"),
            description = function.string("description"),
            parametersJson = when (parameters) {
                null, is JsonNull -> ""
                is JsonPrimitive -> parameters.contentOrNull.orEmpty()
                else -> parameters.toString()
            },
            schemaJson = function.toString(),
        )
    }

    /**
     * 解析 JSON 对象。
     *
     * @param raw 原始文本
     * @return JSON 对象，解析失败或类型不符时为 null
     * @author Joker.X
     */
    private fun parseObject(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    /**
     * 读取字符串字段。
     *
     * @param key 字段名
     * @return 字段文本，缺失或非标量时为空字符串
     * @author Joker.X
     */
    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    /**
     * 读取布尔字段。
     *
     * @param key 字段名
     * @return 字段布尔值，缺失或无法解析时为 false
     * @author Joker.X
     */
    private fun JsonObject.boolean(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

    /**
     * 读取整数字段。
     *
     * @param key 字段名
     * @return 字段整数，缺失或无法解析时为 0
     * @author Joker.X
     */
    private fun JsonObject.int(key: String): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: 0
}
