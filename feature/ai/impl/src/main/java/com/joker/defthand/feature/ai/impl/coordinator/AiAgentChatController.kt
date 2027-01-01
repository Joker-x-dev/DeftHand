package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolDispatcher
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCoordinator
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentToolApprovalPolicy
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.toModelImages
import com.joker.defthand.feature.ai.impl.model.withPrompt
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunToolRouter
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpServerManager
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentSensitiveToolPolicy
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserRunSession
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContext
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContext
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentModelCatalog
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentMemoryPromptSection
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentSkillPromptSection
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.markdown.text
import java.util.concurrent.atomic.AtomicReference

/**
 * 对话运行接入层。
 *
 * 把供应商配置、设备能力、工具执行入口与审批策略组装为 [AgentRunRequest]，并向页面暴露
 * [AgentRunCoordinator] 的快照与命令入口。页面只通过本类启动、取消、暂停、继续、补充指令与
 * 回传审批，不直接组装运行输入。
 *
 * @param coordinator Agent 运行协调器
 * @param providerConfigRepository 模型供应商配置仓库
 * @param localModelRepository 端侧模型仓库，用于读取展示名与能力声明
 * @param localModelConfigStore 端侧模型推理属性仓库，用于上下文长度与思考开关
 * @param settingsState AI 设置状态
 * @param agentDefaultsState AI 全局默认值状态，提供操作截图开关
 * @param toolExecutor 工具执行入口
 * @param requirementRegistry 工具执行条件注册表
 * @param transcriptRecorder 对话消息落库器
 * @param mcpServerManager MCP 服务器连接与外部工具登记
 * @param subagentRunContext 子代理继承上下文，受理运行时发布
 * @param subagentSettingsState 子智能体设置状态，用于控制工具发布与模型解析
 * @param subagentModelCatalog 子智能体可选模型与配置解析
 * @param subagentSessionStore 子智能体会话仓库，用于压缩时附带可续接实例索引
 * @param memoryRepository 全局记忆仓库，用于注入记忆上下文段落
 * @param skillRegistry 技能仓库，用于注入技能目录段落
 * @param screenSession 本轮屏幕目标会话，按小窗开关决定在主屏或虚拟屏执行
 * @author Joker.X
 */
@Singleton
internal class AiAgentChatController @Inject constructor(
    private val coordinator: AgentRunCoordinator,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
    private val localModelConfigStore: LocalModelConfigStoreRepository,
    private val settingsState: AiSettingsState,
    private val agentDefaultsState: AiAgentDefaultsState,
    // 工具列表页的单项开关是端侧运行目录的来源。
    private val capabilityState: AgentCapabilitySource,
    private val aiToolCatalogState: dagger.Lazy<AiToolCatalogState>,
    private val toolExecutor: ToolExecutor,
    private val requirementRegistry: AgentToolRequirementRegistry,
    private val transcriptRecorder: AiChatTranscriptRecorder,
    private val mcpServerManager: McpServerManager,
    private val subagentRunContext: SubagentRunContextHolder,
    private val subagentSettingsState: SubagentSettingsState,
    private val subagentModelCatalog: SubagentModelCatalog,
    private val subagentSessionStore: SubagentSessionStore,
    private val memoryRepository: AgentMemoryRepository,
    private val skillRegistry: SkillRegistry,
    private val screenSession: AiRunScreenSession,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    private val imageGenRunContextHolder: ImageGenRunContextHolder,
) {

    /** 当前运行快照。 */
    val snapshot: StateFlow<AgentRunSnapshot> = coordinator.snapshot

    /** 前台会话专用的权限请求，不向子任务或外部服务发布。 */
    private val authorization = ChatToolAuthorization(requirementRegistry, capabilityState) { call ->
        val dispatcher = toolExecutor as? AgentToolDispatcher
        if (dispatcher == null) "无法核对工具参数，未申请权限。" else dispatcher.authorizationFailure(call)
    }

    /** 当前等待授权的工具。 */
    val pendingAuthorization = authorization.pending

    /**
     * 最近一次受理运行使用的模型配置。
     *
     * 推荐回复等轻量增强请求复用同一模型来源，避免用户在运行后切换模型导致增强请求走到另一条通道；
     * 尚未受理过运行或运行已结束时保留最近一次取值。
     */
    @Volatile
    var lastRunConfig: ModelConfig? = null
        private set

    /** 当前模型的上下文窗口，模型未提供时为 null。 */
    val contextWindow: StateFlow<Int?> = combine(
        providerConfigRepository.config,
        settingsState.uiState,
        localModelRepository.models,
        localModelConfigStore.configs,
    ) { cloud, settings, models, configs ->
        if (!settings.useLocalModel) return@combine cloud.contextWindow
        val model = models.firstOrNull { it.id == settings.selectedLocalModelId }
            ?: return@combine null
        // 与引擎同源：Agent 模型的小窗口会被抬高到工具声明下限。
        localModelConfigStore.effective(model).maxNumTokens
    }.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = providerConfigRepository.config.value.contextWindow,
    )

    /**
     * 启动一次运行。
     *
     * 历史由调用方在主线程之外读取后传入：本方法同步执行，不在内部读库，
     * 因此不会阻塞界面线程。历史不含本轮正文，当前请求由 [prompt] 单独下发。
     *
     * @param prompt 用户请求正文
     * @param conversationId 当前会话标识，无会话时为空
     * @param history 此前会话的消息，按时间顺序排列；首轮对话传空列表
     * @param attachments 待发送附件
     * @return 受理成功时为 true，已有运行进行中或正文为空时为 false
     * @author Joker.X
     */
    suspend fun start(
        prompt: String,
        conversationId: String?,
        history: List<ConversationMessage>,
        attachments: List<AiComposerAttachment> = emptyList(),
    ): Boolean {
        // 在读取外部工具前绑定会话，跨会话返回后不重放原操作。
        val selectionValid = AiConversationState.bindSelection(conversationId)
        // 工具偏好尚未恢复时禁止按默认目录发起调用。
        val toolsAllowed = aiToolCatalogState.get().load().isSuccess
        if (!selectionValid()) return false
        val trimmed = prompt.trim()
        val text = if (trimmed.isEmpty() && attachments.isNotEmpty()) {
            attachments.withPrompt("请查看附件")
        } else {
            attachments.withPrompt(trimmed)
        }
        if (text.isBlank()) return false
        // 记录本轮的小窗设置：首次需要读取或操作设备界面时才按此建屏，
        // 纯问答运行不会建立虚拟屏，也不会弹出小窗。
        val settings = settingsState.uiState.value
        screenSession.configure(pipEnabled = settings.pipEnabled, operable = settings.pipOperable)
        // 浏览器会话按对话隔离：本轮网页工具与浏览器页面共用该键，不同对话互不可见。
        BrowserRunSession.begin(conversationId)
        // 外部工具由用户配置的 MCP 服务器提供：受理前读取并冻结本次运行的工具快照，
        // 使进程重启后的首次运行也能拿到远端工具，且运行中配置变化只影响下一次运行。
        val mcpSnapshot = if (!toolsAllowed) McpRunSnapshot.EMPTY else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { mcpServerManager.loadRunSnapshot() }.getOrElse { McpRunSnapshot.EMPTY }
        }
        val mcpExecutor = mcpServerManager.createRunExecutor(mcpSnapshot)
        val mcpRouter = McpRunToolRouter(snapshot = mcpSnapshot, mcpExecutor = mcpExecutor, local = toolExecutor)
        // 运行配置在受理时确定一次：主循环与首轮标题生成共用同一份模型配置。
        // 端侧模式使用本地推理客户端；端侧引擎只有纯文本通道，因此不下发任何工具声明。
        val modelConfig = if (settingsState.uiState.value.useLocalModel) {
            localModelConfig(settingsState.uiState.value.selectedLocalModelId)
        } else {
            providerConfigRepository.config.value.toModelConfig(defaultSystemPrompt = "")
        }
        lastRunConfig = modelConfig
        // 运行输入在受理时冻结一次，子智能体派发沿用同一份配置、能力快照与目录开关。
        val capabilities = capabilities(modelConfig)
        val catalogOptions = toolOptions(modelConfig, capabilities)
        val operationId = UUID.randomUUID().toString()
        val extensions = AgentPromptExtensions(
            memory = AgentMemoryPromptSection(
                memoryRepository = memoryRepository,
                conversationId = conversationId?.takeIf { it.isNotBlank() },
                contextWindow = contextWindow.value,
            ),
            skill = AgentSkillPromptSection(skillRegistry = skillRegistry),
        )
        val forkHistoryRef = AtomicReference<() -> List<ConversationMessage>>({ emptyList() })
        // 未落库的会话按本次运行隔离作用域，避免多次新对话共享同一个子智能体存储空间。
        val sessionScopeKey = conversationId?.trim()?.takeIf { it.isNotEmpty() } ?: operationId
        val accepted = coordinator.start { control, steering ->
            // 发布本轮用户图片与取消状态，供生图工具解析参考图和中断请求。
            imageGenRunContextHolder.publish(
                ImageGenRunContext(
                    conversationId = conversationId,
                    sessionKey = conversationId ?: UUID.randomUUID().toString(),
                    currentTurnUserImages = attachments.filterIsInstance<AiComposerAttachment.Image>()
                        .map { image -> image.dataUrl },
                    isCancelled = { control.isCancelled },
                ),
            )
            // 子智能体执行器在工具层拿不到运行输入，运行上下文在主循环启动前发布到进程级持有者。
            subagentRunContext.publish(
                SubagentRunContext(
                    parentRunId = operationId,
                    parentControl = control,
                    sessionScopeKey = sessionScopeKey,
                    conversationId = conversationId,
                    sessionId = conversationId?.takeIf { it.isNotBlank() } ?: operationId,
                    config = modelConfig,
                    capabilities = capabilities,
                    catalogOptions = catalogOptions,
                    extensions = extensions,
                    capabilitiesProvider = { capabilities(modelConfig) },
                    resolveConfig = { subagentSettings, forked ->
                        subagentModelCatalog.resolve(modelConfig, subagentSettings, forked)
                    },
                    forkHistoryProvider = { forkHistoryRef.get().invoke() },
                ),
            )
            val discovery = ChatCapabilityDiscovery(aiToolCatalogState.get(), requirementRegistry, capabilityState, authorization, selectionValid)
            AgentRunRequest(
                config = modelConfig,
                prompt = text,
                history = history,
                capabilities = capabilities,
                toolExecutor = mcpRouter,
                runControl = control,
                toolsAllowed = toolsAllowed,
                catalogOptions = catalogOptions.copy(interactiveAuthorization = toolsAllowed),
                prepareTool = if (toolsAllowed && attachments.isEmpty()) {
                    { discovery.prepare(trimmed, control) }
                } else null,
                discovery = if (toolsAllowed) { query, enable, round ->
                    discovery.discover(query, enable, control, round)
                } else null,
                discoveryHint = discoveryHints(trimmed).joinToString(),
                currentCatalog = {
                    toolOptions(modelConfig, capabilities).copy(interactiveAuthorization = toolsAllowed)
                },
                authorize = { call ->
                    authorization.check(call, control) {
                        selectionValid() &&
                            aiToolCatalogState.get().isEnabled(call.name)
                    }
                },
                executionReady = { call ->
                    toolsAllowed && !control.isCancelled &&
                        selectionValid() &&
                        (requirementRegistry.find(call.name) == null ||
                            (aiToolCatalogState.get().isEnabled(call.name) &&
                                capabilityState.snapshot().unavailableCode(call.name, requirementRegistry) == null))
                },
                approvalPolicy = approvalPolicy(),
                steering = steering,
                runDynamicTools = mcpSnapshot.descriptors(),
                onDispose = mcpExecutor::close,
                // 无视觉能力的模型不携带图片，避免协议拒绝或把图片当成文本；用户消息仍保留截图预览。
                images = if (modelConfig.supportsVision) attachments.toModelImages() else emptyList(),
                displayImages = attachments.filterIsInstance<AiComposerAttachment.Image>()
                    .map { image -> image.dataUrl },
                capabilitiesProvider = { capabilities(modelConfig) },
                operationId = operationId,
                sessionId = conversationId.orEmpty(),
                taskVerifyEnabled = settingsState.uiState.value.taskVerifyEnabled,
                extensions = extensions,
                recordScreenshots = agentDefaultsState.recordScreenshots.value,
                parallelToolCalls = true,
                onForkHistoryProviderReady = { provider -> forkHistoryRef.set(provider) },
                subagentsDigestProvider = { subagentSessionStore.formatCompactionDigest(sessionScopeKey) },
            )
        }
        if (!accepted) mcpExecutor.close()
        // 受理后立即开始落库：用户输入与每轮消息都写入当前会话。
        if (accepted) {
            transcriptRecorder.begin(
                conversationId = conversationId,
                userText = text,
                runConfig = modelConfig,
                userImages = attachments.filterIsInstance<AiComposerAttachment.Image>()
                    .map { image -> image.dataUrl },
            )
        }
        return accepted
    }

    /** 取消当前运行。 */
    fun cancel() = coordinator.cancel()

    /** 暂停当前运行。 */
    fun pause() = coordinator.pause()

    /** 继续当前运行。 */
    fun resume() = coordinator.resume()

    /**
     * 排入补充指令。
     *
     * @param text 补充指令正文
     * @return 入队成功时为 true
     * @author Joker.X
     */
    fun steer(text: String): Boolean = coordinator.steer(text)

    /**
     * 允许本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun approve(toolCallId: String): Boolean = coordinator.approve(toolCallId)

    /**
     * 拒绝本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @param reason 拒绝说明
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun reject(toolCallId: String, reason: String = ""): Boolean =
        coordinator.reject(toolCallId, reason)

    /** 结束会话并清理运行态。 */
    fun finish() {
        coordinator.finish()
        subagentRunContext.publish(null)
    }

    /**
     * 启动一次纯压缩运行。
     *
     * 不发起模型请求；加载当前会话历史后直接执行上下文压缩，压缩完成后结束运行并刷新快照。
     * 与正常对话运行的区别：prompt 为空，snapshot 保留当前会话状态，compactOnly 标志跳过主循环。
     *
     * @param conversationId 当前会话标识
     * @param history 会话消息历史（由调用方在协程中读取后传入）
     * @return 受理成功时为 true
     * @author Joker.X
     */
    fun startCompact(
        conversationId: String?,
        history: List<ConversationMessage>,
    ): Boolean {
        // 压缩运行同样按对话绑定浏览器会话键，避免沿用上一个对话的键。
        BrowserRunSession.begin(conversationId)
        val modelConfig = if (settingsState.uiState.value.useLocalModel) {
            localModelConfig(settingsState.uiState.value.selectedLocalModelId)
        } else {
            providerConfigRepository.config.value.toModelConfig(defaultSystemPrompt = "")
        }
        lastRunConfig = modelConfig
        val capabilities = capabilities(modelConfig)
        val catalogOptions = toolOptions(modelConfig, capabilities)
        val operationId = UUID.randomUUID().toString()
        // 纯压缩运行与所属对话共用作用域，压缩摘要可列出该会话已持久化的子智能体。
        val sessionScopeKey = conversationId?.trim()?.takeIf { it.isNotEmpty() } ?: operationId
        val accepted = coordinator.start { control, steering ->
            imageGenRunContextHolder.publish(
                ImageGenRunContext(
                    conversationId = conversationId,
                    sessionKey = conversationId ?: UUID.randomUUID().toString(),
                    isCancelled = { control.isCancelled },
                ),
            )
            subagentRunContext.publish(
                SubagentRunContext(
                    parentRunId = operationId,
                    parentControl = control,
                    sessionScopeKey = sessionScopeKey,
                    conversationId = conversationId,
                    sessionId = conversationId?.takeIf { it.isNotBlank() } ?: operationId,
                    config = modelConfig,
                    capabilities = capabilities,
                    catalogOptions = catalogOptions,
                    extensions = AgentPromptExtensions.EMPTY,
                    capabilitiesProvider = { capabilities(modelConfig) },
                    resolveConfig = { subagentSettings, forked ->
                        subagentModelCatalog.resolve(modelConfig, subagentSettings, forked)
                    },
                    forkHistoryProvider = { emptyList() },
                ),
            )
            AgentRunRequest(
                config = modelConfig,
                prompt = "",
                history = history,
                capabilities = capabilities,
                toolExecutor = toolExecutor,
                runControl = control,
                catalogOptions = catalogOptions,
                approvalPolicy = approvalPolicy(),
                steering = steering,
                compactOnly = true,
                operationId = operationId,
                sessionId = conversationId.orEmpty(),
                taskVerifyEnabled = settingsState.uiState.value.taskVerifyEnabled,
                subagentsDigestProvider = { subagentSessionStore.formatCompactionDigest(sessionScopeKey) },
            )
        }
        if (accepted) {
            transcriptRecorder.begin(
                conversationId = conversationId,
                userText = "",
                runConfig = modelConfig,
                userImages = emptyList(),
            )
        }
        return accepted
    }

    /** 是否存在进行中的运行。 */
    fun isActive(): Boolean = when (snapshot.value.phase) {
        AgentRunPhase.RUNNING,
        AgentRunPhase.PAUSED,
        AgentRunPhase.AWAITING_APPROVAL,
        -> true

        else -> false
    }

    /**
     * 当前设备能力快照。
     *
     * 只读取进程内已维护的状态，不主动申请授权；工具目录按同一快照裁掉不可执行的条目。
     *
     * @return 设备能力快照
     * @author Joker.X
     */
    /**
     * 构造端侧运行配置。
     *
     * 协议、上下文窗口与推理参数取自端侧模型元数据；工具分组沿用工具列表页的用户开关，
     * 未声明 Agent 能力的模型不参与任何分组，避免向模型下发其无法处理的工具声明。
     *
     * @param modelId 当前选中的端侧模型标识
     * @return 端侧运行配置
     * @author Joker.X
     */
    private fun localModelConfig(modelId: String): ModelConfig {
        // 自动压缩与系统提示沿用当前供应商配置，端侧因此与云端共用同一套运行设置。
        val base = providerConfigRepository.config.value.toModelConfig(defaultSystemPrompt = "")
        val toolSettings = aiToolCatalogState.get().currentOptions()
        val model = localModelRepository.find(modelId)
        val tuning = model?.let {
            localModelConfigStore.effective(it, agentDefaultsState.thinkingEnabled.value)
        }
        // 只有声明 Agent 能力的模型才发布工具，避免纯文本模型收到无法处理的工具声明。
        val supportsAgent = model?.supportAgent == true
        val supportsThinking = model?.supportThinking == true
        return base.copy(
            providerId = LOCAL_PROVIDER_ID,
            providerName = LOCAL_PROVIDER_NAME,
            providerType = ProviderTypes.LOCAL,
            baseUrl = "",
            apiKey = "",
            model = modelId,
            modelDisplayName = model?.displayName ?: modelId,
            contextWindow = tuning?.maxNumTokens,
            supportsVision = model?.supportVision == true,
            thinkingEnabled = supportsThinking && tuning?.thinkingEnabled == true,
            reasoningEffort = null,
            reasoningCapabilities = null,
            terminalTools = supportsAgent && toolSettings.terminalTools,
            browserTools = supportsAgent && toolSettings.browserTools,
            deviceDirectTools = supportsAgent && toolSettings.deviceDirectTools,
            deviceSensitiveReadTools = supportsAgent && toolSettings.deviceSensitiveReadTools,
            deviceSensitiveActionTools = supportsAgent && toolSettings.deviceSensitiveActionTools,
            subagentTools = supportsAgent && toolSettings.subagentTools && subagentSettingsState.settings.value.enabled,
        )
    }

    /**
     * 构造工具目录开关。
     *
     * 工具列表页保存的开关是运行期唯一来源，云端与端侧读取同一份设置；
     * 端侧额外强制精简模式，防止完整工具 Schema 超出上下文窗口。
     *
     * @param modelConfig 本次运行的模型配置
     * @param capabilities 设备能力快照
     * @return 工具目录开关
     * @author Joker.X
     */
    private fun toolOptions(
        modelConfig: ModelConfig,
        capabilities: AgentToolCapabilities,
    ): AgentToolCatalogOptions {
        val userOptions = aiToolCatalogState.get().currentOptions().let { options ->
            options.copy(subagentTools = options.subagentTools && subagentSettingsState.settings.value.enabled)
        }
        if (modelConfig.providerType != ProviderTypes.LOCAL) {
            return userOptions
        }
        val model = localModelRepository.find(modelConfig.model)
        // 旧版本导入的模型可能缺少 Agent 能力标记，仍按工具列表页提供工具。
        if (model != null && !model.supportAgent) {
            AppLogger.d("端侧模型未声明 Agent 能力，仍按工具目录提供工具：", model.id)
        }
        // 端侧固定使用精简工具模式，避免完整工具 Schema 超出上下文窗口。
        return userOptions.copy(compactMode = true)
    }

    /**
     * 按当前连接身份与模型能力生成单轮快照。
     * @param modelConfig 当前对话模型
     * @return 执行能力快照
     */
    private fun capabilities(modelConfig: ModelConfig): AgentToolCapabilities =
        capabilityState.snapshot().copy(visionAvailable = modelConfig.supportsVision)

    /**
     * 当前审批策略。
     *
     * 设置页的执行确认策略决定审批粒度：逐项确认、仅敏感工具确认或全自动。
     *
     * @return 工具审批策略
     * @author Joker.X
     */
    private fun approvalPolicy(): AgentToolApprovalPolicy {
        val policy = settingsState.uiState.value.confirmPolicy
        return AgentToolApprovalPolicy { toolCall ->
            when (policy) {
                0 -> requirementRegistry.find(toolCall.name)
                    ?: LocalToolRequirement(RootRequirement.NONE)

                1 -> requirementRegistry.find(toolCall.name)
                    ?.takeIf {
                        AgentSensitiveToolPolicy.isSensitive(toolCall.name) ||
                            AgentSensitiveToolPolicy.requiresAutomationApproval(toolCall.name, toolCall.argumentsJson)
                    }

                else -> null
            }
        }
    }

    private companion object {

        /** 端侧 Provider 标识。 */
        const val LOCAL_PROVIDER_ID = "local"

        /** 端侧 Provider 展示名。 */
        const val LOCAL_PROVIDER_NAME = "本地模型"
    }
}