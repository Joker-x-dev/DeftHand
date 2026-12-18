package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable

/**
 * Agent 推理链路的共享数据契约。
 *
 * 集中定义模型配置、对话消息、工具调用、工具结果与模型响应的稳定结构，供 Provider 协议、
 * Agent 主循环、上下文压缩与持久化层共同引用，字段语义保持稳定，供各协议实现与上层循环共享。
 *
 * 本项目所有 JSON 处理统一使用 kotlinx.serialization，禁止引入 org.json 等其他 JSON 库。
 *
 * 单次 Agent 运行的模型配置是 Provider 请求、工具目录构建、上下文压缩与设置页编辑的共同输入；
 * 推理相关字段由 [thinkingEnabled]、[reasoningEffort] 与 [reasoningCapabilities] 组成，
 * 用于驱动思考开关、思考深度与服务商能力约束。
 *
 * @param providerId 服务商标识，内置服务商使用固定 ID
 * @param configId 所属供应商连接标识，用于绑定订阅凭据会话
 * @param providerName 服务商显示名称
 * @param providerType 服务商协议类型，取值见 [ProviderTypes]
 * @param providerSourceType 服务商来源类型，取值见 [ProviderSourceTypes]，空字符串表示待解析
 * @param baseUrl 服务商接口基础地址
 * @param apiKey API Key，账号登录模式下为空
 * @param model 模型标识
 * @param modelDisplayName 模型显示名称
 * @param contextWindow 模型上下文窗口，未知时为 null
 * @param systemPrompt 系统提示
 * @param anthropicVersion Anthropic 协议版本
 * @param openAiEndpointMode OpenAI 兼容协议的端点形态，取值见 [OpenAiEndpointMode]
 * @param geminiEndpointMode Gemini 协议族的端点形态，取值见 [GeminiEndpointMode]
 * @param vertexProject Vertex AI 的 Google Cloud 项目标识
 * @param vertexLocation Vertex AI 的地域，空字符串表示 global
 * @param hostedWebSearchEnabled 是否启用服务商托管的联网搜索
 * @param supportsSearchSuggestions 是否支持服务端返回搜索建议
 * @param terminalTools 是否发布文件与终端类工具
 * @param browserTools 是否发布网页与浏览器类工具
 * @param deviceDirectTools 是否发布设备直接控制类工具
 * @param deviceSensitiveReadTools 是否发布设备敏感读取类工具
 * @param deviceSensitiveActionTools 是否发布设备敏感操作类工具
 * @param thinkingEnabled 是否启用思考输出；与 [reasoningEffort] 二选一描述思考强度
 * @param reasoningEffort 思考强度；为空时按 [thinkingEnabled] 回落
 * @param reasoningCapabilities 模型思考能力约束；为空表示服务商未声明
 * @param extraBodyJson 合并进请求体的额外 JSON 文本
 * @param customHeaders 合并进请求头的自定义 Header
 * @param customBody 合并进请求体的自定义字段，模型级覆盖服务商级
 * @param autoCompactionEnabled 是否启用上下文自动压缩
 * @param subagentTools 是否发布子代理工具
 * @param authMode 服务商认证方式，取值见 [ProviderAuthModes]
 * @author Joker.X
 */
@Serializable
data class ModelConfig(
    val providerId: String = "",
    val configId: String = "",
    val providerName: String = "",
    val providerType: String = ProviderTypes.OPENAI_COMPATIBLE,
    val providerSourceType: String = "",
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val modelDisplayName: String = "",
    val contextWindow: Int? = null,
    /** 当前模型是否具备图片输入能力；关闭后 Provider 不得携带图片。 */
    val supportsVision: Boolean = true,
    val systemPrompt: String,
    val anthropicVersion: String = DEFAULT_ANTHROPIC_VERSION,
    val openAiEndpointMode: String = OpenAiEndpointMode.CHAT_COMPLETIONS,
    val geminiEndpointMode: String = GeminiEndpointMode.AI_STUDIO,
    val vertexProject: String = "",
    val vertexLocation: String = "global",
    val hostedWebSearchEnabled: Boolean = false,
    val supportsSearchSuggestions: Boolean = false,
    val terminalTools: Boolean = false,
    val browserTools: Boolean = true,
    val deviceDirectTools: Boolean = true,
    val deviceSensitiveReadTools: Boolean = false,
    val deviceSensitiveActionTools: Boolean = false,
    val thinkingEnabled: Boolean = false,
    val reasoningEffort: ReasoningEffort? = null,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val extraBodyJson: String = "",
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val customBody: List<ProviderCustomBody> = emptyList(),
    val autoCompactionEnabled: Boolean = true,
    val subagentTools: Boolean = true,
    val authMode: String = ProviderAuthModes.API_KEY,
) {

    /**
     * 实际生效的思考强度。
     *
     * 未显式配置 [reasoningEffort] 时按 [thinkingEnabled] 回落，兼容只提供思考开关的旧配置。
     */
    val effectiveReasoningEffort: ReasoningEffort
        get() = reasoningEffort ?: ReasoningEffort.fromLegacy(thinkingEnabled)

    /** 订阅凭据会话键：按连接配置隔离账号，无配置实例的调用回落到服务商标识。 */
    val credentialKey: String
        get() = configId.ifBlank { providerId }

    /**
     * 实际生效的线协议。
     *
     * 存量配置只保存协议族与端点形态，统一由 [ApiProtocol.fromStorage] 解析为六种线协议之一。
     */
    val apiProtocol: ApiProtocol
        get() = ApiProtocol.fromStorage(providerType, openAiEndpointMode, geminiEndpointMode)

    /**
     * 是否允许把工具结果附带的图片回传给模型。
     *
     * 仅在模型支持图片输入且协议实现声明支持工具结果图片时生效。
     */
    val toolResultImages: Boolean
        get() = supportsVision && apiProtocol in TOOL_RESULT_IMAGE_PROTOCOLS

    /**
     * 已知的上下文窗口。
     *
     * 未知窗口不阻断对话，仅关闭依赖窗口的自动压缩。
     */
    val knownContextWindow: Int?
        get() = contextWindow?.takeIf { it > 0 }

    companion object {

        /** 支持工具结果图片的协议集合。 */
        private val TOOL_RESULT_IMAGE_PROTOCOLS: Set<ApiProtocol> = setOf(
            ApiProtocol.GEMINI_GENERATE_CONTENT,
            ApiProtocol.GEMINI_VERTEX_AI,
        )

        /** Anthropic 协议的默认版本。 */
        const val DEFAULT_ANTHROPIC_VERSION = "2023-06-01"
    }
}

/**
 * 对话角色常量。
 *
 * 取值与模型协议一致，持久化与请求构造共用同一组字符串，避免各层重复书写角色字面量。
 *
 * @author Joker.X
 */
object AgentMessageRoles {

    /** 系统提示角色。 */
    const val SYSTEM = "system"

    /** 用户输入角色。 */
    const val USER = "user"

    /** 模型输出角色。 */
    const val ASSISTANT = "assistant"

    /** 工具执行结果角色。 */
    const val TOOL = "tool"
}

/**
 * 一条对话消息。
 *
 * 承担模型上下文、持久会话与工具调用链三者的统一表示：[toolCallId] 关联工具结果消息，
 * [toolCallsJson] 保存模型发起的一批工具调用，[compactionArchiveId] 标记压缩摘要对应的归档。
 *
 * @param role 对话角色，取值见 [AgentMessageRoles]
 * @param content 文本正文
 * @param contentJson 多模态内容 JSON，非空时优先于 [content]
 * @param toolCallId 工具结果所关联的调用 ID
 * @param reasoningContent 模型的思考内容
 * @param toolCallsJson 模型发起的工具调用列表 JSON
 * @param contextSummary 是否为上下文压缩摘要消息
 * @param compactedUserTurns 被本条摘要覆盖的用户轮数
 * @param summaryThroughUserTurn 摘要覆盖到的用户轮次序号
 * @param messageId 消息稳定标识
 * @param compactionArchiveId 压缩归档标识
 * @author Joker.X
 */
@Serializable
data class ConversationMessage(
    val role: String,
    val content: String = "",
    val contentJson: String = "",
    val toolCallId: String = "",
    val reasoningContent: String = "",
    val toolCallsJson: String = "",
    val contextSummary: Boolean = false,
    val compactedUserTurns: Int = 0,
    val summaryThroughUserTurn: Int = 0,
    val messageId: String = "",
    val compactionArchiveId: String = "",
)

/**
 * 一次工具调用请求。
 *
 * @param id 调用标识，用于关联工具结果
 * @param name 工具名
 * @param argumentsJson 参数 JSON 文本
 * @param round 产生本次调用的模型轮次
 * @author Joker.X
 */
@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val round: Int = 1,
)

/**
 * 一次工具调用的执行结果。
 *
 * 敏感结果仍供当前 Agent 循环继续推理，但工具参数与原始结果不进入持久会话；
 * [sensitive] 是跨层共享的脱敏依据，由工具策略统一判定。
 *
 * @param content 结果文本
 * @param images 结果携带的图片
 * @param sensitive 是否为敏感结果，true 时原始参数与结果不写入持久会话
 * @param command 结果对应的可展示命令，无命令时为 null
 * @author Joker.X
 */
data class ToolResult(
    val content: String,
    val images: List<ModelImage> = emptyList(),
    val sensitive: Boolean = false,
    val command: String? = null,
    /** 执行后保存的操作截图相对路径，未截图时为 null；不参与模型回填。 */
    val screenshotPath: String? = null,
    /** 工具执行耗时（毫秒），截图与结果格式化不计入。 */
    val elapsedMs: Long = 0L,
)

/**
 * Agent 链路中的图片引用。
 *
 * 入口侧可以是本地 URI、路径或已编码数据；进入模型协议前统一解析为远程 URL 或 data URL。
 *
 * @param reference 图片来源引用
 * @param mimeType 图片 MIME 类型
 * @param bytes 图片字节数
 * @param width 图片宽度，未知时为 null
 * @param height 图片高度，未知时为 null
 * @param source 图片来源标记
 * @param preserveOriginal 是否保留原始编码，true 时不走附件转码
 * @author Joker.X
 */
data class ModelImage(
    val reference: String,
    val mimeType: String,
    val bytes: Int,
    val width: Int? = null,
    val height: Int? = null,
    val source: String = "unknown",
    val preserveOriginal: Boolean = false,
)

/**
 * Agent 一次模型调用的 Token 用量。
 *
 * 服务商未上报的字段保持为 null，上层按未知处理，不做估算补齐。
 *
 * @param contextTokens 当前上下文 Token 数
 * @param inputTokens 输入 Token 数
 * @param outputTokens 输出 Token 数
 * @param reasoningTokens 思考 Token 数
 * @param cachedTokens 命中缓存的输入 Token 数
 * @param cacheWriteTokens 写入缓存的 Token 数
 * @param requestKind 请求用途，取值见伴随常量
 * @param stepCount 请求覆盖的步骤数
 * @param llmMs 模型耗时
 * @param toolMs 工具耗时
 * @param ttftMs 首字延迟
 * @param ttftSteps 首字对应的步骤数
 * @param decodeMs 解码耗时
 * @param decodeTokens 解码 Token 数
 * @author Joker.X
 */
@Serializable
data class AgentTokenUsage(
    val contextTokens: Int? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val reasoningTokens: Int? = null,
    val cachedTokens: Int? = null,
    val cacheWriteTokens: Int? = null,
    val requestKind: String? = null,
    val stepCount: Int? = null,
    val llmMs: Long? = null,
    val toolMs: Long? = null,
    val ttftMs: Long? = null,
    val ttftSteps: Int? = null,
    val decodeMs: Long? = null,
    val decodeTokens: Int? = null,
) {

    /** 用量是否全部未知。 */
    val isEmpty: Boolean
        get() = contextTokens == null &&
            inputTokens == null &&
            outputTokens == null &&
            reasoningTokens == null &&
            cachedTokens == null &&
            cacheWriteTokens == null &&
            stepCount == null &&
            llmMs == null &&
            toolMs == null &&
            ttftMs == null &&
            ttftSteps == null &&
            decodeMs == null &&
            decodeTokens == null

    companion object {

        /** 普通对话请求。 */
        const val REQUEST_KIND_CHAT = "chat"

        /** 上下文压缩请求。 */
        const val REQUEST_KIND_COMPACTION = "compaction"

        /** 子代理请求。 */
        const val REQUEST_KIND_SUBAGENT = "subagent"
    }
}

/**
 * Agent 一次运行的模型响应。
 *
 * 失败通过异常上抛而非响应分支表达，成功时只返回文本型响应。
 *
 * @author Joker.X
 */
sealed interface ModelResponse {

    /**
     * 文本型响应。
     *
     * @param content 最终正文
     * @param reasoningContent 思考内容
     * @param transcript 本次运行产生的持久会话消息
     * @param contextSnapshot 运行结束时的上下文快照
     * @author Joker.X
     */
    data class Text(
        val content: String,
        val reasoningContent: String = "",
        val transcript: List<ConversationMessage> = emptyList(),
        val contextSnapshot: AgentContextSnapshot? = null,
    ) : ModelResponse
}

/**
 * 工具执行入口。
 *
 * Agent 循环通过本契约执行模型发起的工具调用，不感知具体工具实现与设备访问方式。
 *
 * @author Joker.X
 */
fun interface ToolExecutor {

    /**
     * 执行一次工具调用。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    fun execute(toolCall: ToolCall): ToolResult

    /**
     * 在调用方协程内执行一次工具调用。
     *
     * 需要协程上下文的执行器覆盖本方法以避免阻塞式桥接；默认实现直接委托 [execute]。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     */
    suspend fun executeSuspend(toolCall: ToolCall): ToolResult = execute(toolCall)
}
