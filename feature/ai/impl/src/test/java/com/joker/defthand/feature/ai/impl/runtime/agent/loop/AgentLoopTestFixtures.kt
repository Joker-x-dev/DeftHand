package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextCompactor
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSession
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSnapshotCodec
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSummarizer
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextTokenEstimator
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptTemplate
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AgentModelRetry
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCatalogSection
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.agentToolDescriptor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentScreenCapture
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentScreenObservationRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentScreenObservationSource
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolObservationStore
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolScreenshotRecorder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.cancelled
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.paused
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * Agent 主循环测试替身与数据构造。
 *
 * 模型请求以本地假实现替换，测试不访问网络；重试等待被替换为空实现，测试不引入退避延时。
 *
 * @author Joker.X
 */

/** 测试用系统提示模板，占位符与真实资源保持同一套规则。 */
internal const val LOOP_TEST_TEMPLATE =
    "模型={{model}}\n工具：\n{{tools}}{{#root_available}}\nroot=yes{{/root_available}}" +
        "{{#root_unavailable}}\nroot=no{{/root_unavailable}}"

/**
 * 构造模型配置。
 *
 * @param contextWindow 上下文窗口，未知时为 null
 * @param autoCompactionEnabled 是否启用自动压缩
 * @param systemPrompt 自定义系统提示
 * @return 模型配置
 * @author Joker.X
 */
internal fun loopConfig(
    contextWindow: Int? = null,
    autoCompactionEnabled: Boolean = false,
    systemPrompt: String = "",
): ModelConfig = ModelConfig(
    baseUrl = "https://api.example.com",
    apiKey = "sk-test",
    model = "test-model",
    systemPrompt = systemPrompt,
    contextWindow = contextWindow,
    autoCompactionEnabled = autoCompactionEnabled,
)

/**
 * 构建设备能力快照。
 *
 * @param rootAvailable Root 授权是否可用
 * @return 设备能力快照
 * @author Joker.X
 */
internal fun loopCapabilities(rootAvailable: Boolean = false): AgentToolCapabilities =
    AgentToolCapabilities(rootAvailable = rootAvailable)

/**
 * 构造工具条目。
 *
 * @param name 工具名
 * @return 工具条目
 * @author Joker.X
 */
internal fun loopTool(name: String): AgentToolDescriptor =
    agentToolDescriptor(name = name, description = "测试工具 " + name)

/**
 * 构造除执行器外全部依赖已就绪的运行输入。
 *
 * @param control 运行控制
 * @param executor 工具执行入口
 * @param prompt 用户请求
 * @param history 既有会话消息
 * @param config 模型配置
 * @param maxRounds 轮次上限
 * @param parallelToolCalls 是否允许并行工具调用
 * @param steering 补充指令读取入口
 * @param approvalPolicy 工具审批策略
 * @param onCompleted 完成回调
 * @return 运行输入
 * @author Joker.X
 */
internal fun loopRequest(
    control: AgentRunControl = TestRunControl(),
    executor: ToolExecutor = ToolExecutor { ToolResult("ok") },
    prompt: String = "打开设置",
    history: List<ConversationMessage> = emptyList(),
    config: ModelConfig = loopConfig(),
    maxRounds: Int = AgentRunRequest.DEFAULT_MAX_ROUNDS,
    parallelToolCalls: Boolean = false,
    steering: AgentSteeringSource? = null,
    approvalPolicy: AgentToolApprovalPolicy = AgentToolApprovalPolicy.NO_APPROVAL,
    onCompleted: (ModelResponse.Text) -> Unit = {},
): AgentRunRequest = AgentRunRequest(
    config = config,
    prompt = prompt,
    capabilities = loopCapabilities(),
    toolExecutor = executor,
    runControl = control,
    history = history,
    maxRounds = maxRounds,
    parallelToolCalls = parallelToolCalls,
    steering = steering,
    approvalPolicy = approvalPolicy,
    onCompleted = onCompleted,
)

/**
 * 构造主循环。
 *
 * @param client 协议客户端
 * @param tools 参与发布的工具条目
 * @return 主循环
 * @author Joker.X
 */
internal fun newAgentLoop(
    client: AgentProviderClient,
    vararg tools: AgentToolDescriptor,
): AgentLoop {
    val registry = FakeAgentProviderRegistry(client)
    val factory = ProviderClientFactory(registry)
    val estimator = AgentContextTokenEstimator()
    val summarizer = AgentContextSummarizer(factory)
    val compactor = AgentContextCompactor(summarizer, estimator)
    val catalog = DefaultAgentToolCatalog(
        registry = LoopToolRequirementRegistry(tools.map { descriptor -> descriptor.name }.toSet()),
        sections = listOf(LoopToolCatalogSection(tools.toList())),
    )
    return AgentLoop(
        providerClientFactory = factory,
        toolCatalog = catalog,
        contextSession = AgentContextSession(compactor, AgentContextSnapshotCodec(), estimator),
        promptBuilder = AgentPromptBuilder(AgentPromptTemplate { LOOP_TEST_TEMPLATE }),
        modelRetry = AgentModelRetry(waitBeforeRetry = { _, _ -> }),
        screenshots = testScreenshotRecorder(),
    )
}

/**
 * 构造不采集、不落盘的截图器。
 *
 * 主循环测试只验证工具结果与事件，截图由独立测试覆盖。
 *
 * @return 截图器
 * @author Joker.X
 */
private fun testScreenshotRecorder(): AgentToolScreenshotRecorder = AgentToolScreenshotRecorder(
    observations = AgentToolObservationStore(),
    screenSource = object : AgentScreenObservationSource {
        override fun accessibilityConnected(): Boolean = false

        override suspend fun capture(request: AgentScreenObservationRequest): AgentScreenCapture =
            AgentScreenCapture.AccessibilityUnavailable
    },
    images = AiImageRepository(
        object : AiImageDataSource {
            override suspend fun save(
                conversationId: String,
                messageId: String,
                bitmap: android.graphics.Bitmap,
            ): String? = null

            override suspend fun saveJpeg(
                conversationId: String,
                messageId: String,
                jpeg: ByteArray,
            ): String? = null

            override fun resolve(path: String?): java.io.File? = null

            override suspend fun deleteConversation(conversationId: String) = Unit

            override suspend fun delete(path: String?) = Unit

            override fun newId(): String = "test"
        },
    ),
)

/**
 * 构造只读工具需求注册表。
 *
 * @param names 已登记的工具名
 * @author Joker.X
 */
internal class LoopToolRequirementRegistry(
    private val names: Set<String>,
) : AgentToolRequirementRegistry {

    /** 已登记的工具名集合。 */
    override val toolNames: Set<String>
        get() = names

    /** 查询执行条件声明。 */
    override fun find(name: String): LocalToolRequirement? =
        if (name in names) LocalToolRequirement(RootRequirement.NONE) else null

    /** 查询 Root 权限要求等级。 */
    override fun rootRequirement(name: String): RootRequirement = RootRequirement.NONE

    /** 判断是否依赖无障碍服务。 */
    override fun requiresAccessibility(name: String): Boolean = false

    /** 判断是否占用 GUI 控制权。 */
    override fun requiresGuiControl(name: String?): Boolean = false

    /** 判断是否需要新的屏幕观察。 */
    override fun requiresFreshObservation(name: String): Boolean = false
}

/**
 * 构造测试工具目录分区。
 *
 * @param entries 分区内的工具条目
 * @author Joker.X
 */
internal class LoopToolCatalogSection(
    private val entries: List<AgentToolDescriptor>,
) : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.GESTURE

    /** 列出分区内的工具条目。 */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = entries
}

/**
 * 返回固定客户端的 Provider 注册表替身。
 *
 * @param client 固定客户端
 * @author Joker.X
 */
internal class FakeAgentProviderRegistry(
    private val client: AgentProviderClient,
) : AgentProviderRegistry {

    /** 注册工厂不参与循环测试。 */
    override fun register(providerType: String, factory: AgentProviderFactory) = Unit

    /** 注销工厂不参与循环测试。 */
    override fun unregister(providerType: String): Boolean = false

    /** 返回固定客户端。 */
    override fun createClient(config: ModelConfig): AgentProviderClient = client

    /** 返回协议类型集合。 */
    override fun registeredProviderTypes(): Set<String> = setOf(client.providerType)
}

/**
 * 运行控制替身。
 *
 * @param cancelled 初始取消状态
 * @param paused 初始暂停状态
 * @param approvalDecision 审批决策
 * @author Joker.X
 */
internal class TestRunControl(
    var cancelled: Boolean = false,
    var paused: Boolean = false,
    var approvalDecision: AgentApprovalDecision = AgentApprovalDecision.Approve,
) : AgentRunControl {

    /** 收到的审批请求。 */
    val approvalRequests: MutableList<AgentApprovalRequest> = mutableListOf()

    /** 运行是否已取消。 */
    override val isCancelled: Boolean
        get() = cancelled

    /** 运行是否已暂停。 */
    override val isPaused: Boolean
        get() = paused

    /** 是否存在等待审批。 */
    override val isAwaitingApproval: Boolean
        get() = false

    /** 是否存在未消费的补充指令。 */
    override val hasPendingSteering: Boolean
        get() = false

    /** 取消运行。 */
    override fun cancel() {
        cancelled = true
    }

    /** 暂停运行。 */
    override fun pause() {
        paused = true
    }

    /** 恢复运行。 */
    override fun resume() {
        paused = false
    }

    /** 补充指令通过独立来源读取。 */
    override fun steer(text: String): Boolean = false

    /** 记录审批请求并返回预设决策。 */
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision {
        approvalRequests += request
        return approvalDecision
    }

    /** 审批回传不参与循环测试。 */
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false
}

/**
 * 脚本化协议客户端。
 *
 * @param responder 按请求生成响应的回调，可同时推送流式事件
 * @author Joker.X
 */
internal class ScriptedAgentProviderClient(
    private val responder: (ProviderRequest, (ProviderEvent) -> Unit) -> ProviderResponse,
) : AgentProviderClient {

    /** 收到的请求，按调用顺序排列。 */
    val requests: MutableList<ProviderRequest> = mutableListOf()

    /** 协议类型。 */
    override val providerType: String = "fake"

    /** 协议能力。 */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
        streamingText = true,
        streamingToolCalls = true,
        parallelToolCalls = true,
    )

    /** 执行一次脚本化请求。 */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        requests += request
        return responder(request, onEvent)
    }
}

/**
 * 构造正文响应。
 *
 * @param text 助手正文
 * @param reasoning 思考内容
 * @return 模型响应
 * @author Joker.X
 */
internal fun assistantText(
    text: String,
    reasoning: String = "",
): ProviderResponse = ProviderResponse(
    assistantMessage = buildJsonObject {
        put("role", "assistant")
        put("content", text)
        put("finish_reason", "stop")
        if (reasoning.isNotBlank()) put("reasoning_content", reasoning)
    },
)

/**
 * 构造工具调用响应。
 *
 * @param text 助手正文
 * @param calls 工具调用
 * @return 模型响应
 * @author Joker.X
 */
internal fun assistantToolCalls(
    vararg calls: ToolCall,
    text: String = "",
): ProviderResponse = ProviderResponse(
    assistantMessage = buildJsonObject {
        put("role", "assistant")
        put("content", text)
        put("finish_reason", "tool_calls")
        put(
            "tool_calls",
            buildJsonArray {
                calls.forEach { call ->
                    add(
                        buildJsonObject {
                            put("id", call.id)
                            put("type", "function")
                            put(
                                "function",
                                buildJsonObject {
                                    put("name", call.name)
                                    put("arguments", call.argumentsJson)
                                },
                            )
                        },
                    )
                }
            },
        )
    },
)

/**
 * 构造上下文摘要响应。
 *
 * @param summary 摘要正文
 * @return 模型响应
 * @author Joker.X
 */
internal fun summaryResponse(summary: String = "历史摘要"): ProviderResponse = assistantText(summary)

/**
 * 读取请求中工具结果关联的调用标识。
 *
 * @param request 模型请求
 * @return 工具结果消息的调用标识列表
 * @author Joker.X
 */
internal fun ProviderRequest.toolResultIds(): List<String> = messages.mapNotNull { message ->
    val item = message as JsonObject
    if (item["role"].toString().trim('"') != "tool") return@mapNotNull null
    item["tool_call_id"]?.toString()?.trim('"')
}

/**
 * 读取请求中全部正文文本。
 *
 * @param request 模型请求
 * @return 消息正文拼接结果
 * @author Joker.X
 */
internal fun ProviderRequest.allText(): String = messages.joinToString(separator = "\n") { message ->
    (message as JsonObject)["content"]?.toString().orEmpty()
}
