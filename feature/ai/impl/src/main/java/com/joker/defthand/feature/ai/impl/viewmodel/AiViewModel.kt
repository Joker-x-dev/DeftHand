package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceSelection
import com.joker.defthand.feature.ai.impl.view.showTraceSelectionSheet
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.runtime.convert.AiToolTraceConverter
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import com.joker.defthand.feature.ai.impl.runtime.chat.AiReplySuggestionGenerator
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmEngine
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import com.joker.defthand.feature.ai.impl.state.AiReplySuggestionSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.state.AiUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import com.joker.defthand.feature.ai.impl.component.AiComposerPendingAttachments
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.coordinator.AiAgentChatController
import com.joker.defthand.feature.ai.impl.coordinator.AiChatSessionCoordinator
import com.joker.defthand.feature.ai.impl.coordinator.AiChatTurnCoordinator
import com.joker.defthand.feature.ai.impl.coordinator.AiChatTurnStarter
import com.joker.defthand.feature.ai.impl.coordinator.AiModelConfigCoordinator
import com.joker.defthand.feature.ai.impl.coordinator.AiReplySuggestionCoordinator
import com.joker.defthand.feature.ai.impl.coordinator.AiRunControlCoordinator
import com.joker.defthand.feature.ai.impl.coordinator.AiSpeechCoordinator
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 模式页面 ViewModel。
 *
 * 对话数据由 [AiAgentChatController] 持有的运行快照派生：消息列表、运行阶段与待审批请求分别
 * 以只读状态流暴露，页面阶段只表达加载、成功、空内容与失败。用户取消、暂停、继续、补充指令与
 * 审批决策统一转发到协调器命令入口。
 *
 * 状态与行为按职责分布在 [AiChatSessionCoordinator]（会话与消息）、[AiChatTurnCoordinator]（轮次提交）、
 * [AiModelConfigCoordinator]（模型与配置）、[AiReplySuggestionCoordinator]（推荐回复）与
 * [AiRunControlCoordinator]（运行控制），本类只保留注入、状态暴露与启动编排。
 *
 * @param mindSettings 后台感知与通知设置
 * @param chatController 对话运行接入层
 * @param settingsState AI 设置状态
 * @param localModelRepository 端侧模型仓库
 * @param localLlmEngine 端侧模型引擎
 * @param providerConfigRepository 供应商配置仓库，输入栏模型标签与运行入口共用
 * @param imageRepository 会话截图仓库
 * @param transcriptRecorder 对话消息落库器
 * @param speechSettingsState 语音设置状态，决定回复完成后是否自动朗读
 * @param ttsController 消息朗读控制器
 * @param replySuggestionGenerator 推荐回复生成器，运行结束后生成对话建议
 * @param replySuggestionSettingsState 推荐回复开关状态
 * @param turnStarter 对话轮次启动器
 * @author Joker.X
 */
@HiltViewModel
internal class AiViewModel @Inject constructor(
    private val mindSettings: com.joker.defthand.feature.ai.impl.runtime.chat.MindSettingsRepository,
    private val chatController: AiAgentChatController,
    private val settingsState: AiSettingsState,
    private val localModelRepository: LocalModelRepository,
    private val localLlmEngine: LocalLlmEngine,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val imageRepository: AiImageRepository,
    private val transcriptRecorder: AiChatTranscriptRecorder,
    private val speechSettingsState: AiSpeechSettingsState,
    /** 消息朗读控制器，页面据此展示喇叭与播放条。 */
    val ttsController: AiTtsPlayer,
    private val replySuggestionGenerator: AiReplySuggestionGenerator,
    private val replySuggestionSettingsState: AiReplySuggestionSettingsState,
    private val aiToolCatalogState: AiToolCatalogState,
    private val subscriptionRepository: SubscriptionRepository,
    private val turnStarter: AiChatTurnStarter,
    private val generatedImageRepository: GeneratedImageRepository,
    @param:ApplicationContext private val appContext: Context,
    private val subagentSessionStore: com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore,
) : BaseViewModel() {
    /** 各会话的阅读锚点，随页面 ViewModel 释放。 */
    val readingPositions = AiChatReadingPositions()


    /** 生图卡片操作的一次性提示。 */
    private val _imageGenNotice = MutableStateFlow<String?>(null)

    /** 对外暴露的生图卡片操作提示，消费后清空。 */
    val imageGenNotice: StateFlow<String?> = _imageGenNotice.asStateFlow()

    /** 会话与消息状态。 */
    private val session = AiChatSessionCoordinator(
        viewModelScope,
        chatController,
        transcriptRecorder,
        imageRepository,
        subagentSessionStore,
    )

    /** 轮次提交与消息动作。 */
    private val turns = AiChatTurnCoordinator(viewModelScope, session, chatController, transcriptRecorder, turnStarter)

    /** 模型与配置状态。 */
    private val models = AiModelConfigCoordinator(
        viewModelScope,
        settingsState,
        localModelRepository,
        localLlmEngine,
        providerConfigRepository,
        aiToolCatalogState,
    )

    /** 运行控制与统计状态。 */
    private val runControl = AiRunControlCoordinator(viewModelScope, chatController, transcriptRecorder, session.messages)

    /** 语音朗读。 */
    private val speech = AiSpeechCoordinator(speechSettingsState, session, ttsController)

    /** 推荐回复状态。 */
    private val suggestions = AiReplySuggestionCoordinator(
        viewModelScope,
        session,
        chatController,
        replySuggestionGenerator,
        replySuggestionSettingsState,
    )

    /** 推荐回复只读状态流，页面收集后展示在列表尾部。 */
    val replySuggestions: StateFlow<AiReplySuggestions> = suggestions.replySuggestions


    /**
     * 保存生成图片到系统相册并给出结果提示。
     *
     * @param paths 受管图片绝对路径列表
     * @author Joker.X
     */
    fun onSaveGeneratedImages(paths: List<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val savedCount = withContext(Dispatchers.IO) {
                paths.count { path -> generatedImageRepository.saveToSystemGallery(path).isSuccess }
            }
            _imageGenNotice.value = when {
                savedCount <= 0 -> appContext.getString(ImplRes.string.imagegen_card_save_failed)
                savedCount == 1 -> appContext.getString(ImplRes.string.imagegen_card_saved_single)
                else -> appContext.getString(ImplRes.string.imagegen_card_saved_multiple, savedCount)
            }
        }
    }

    /**
     * 分享生成图片并给出失败提示。
     *
     * @param path 受管图片绝对路径
     * @author Joker.X
     */
    fun onShareGeneratedImage(path: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { generatedImageRepository.shareImage(path) }
            if (result.isFailure) _imageGenNotice.value = appContext.getString(ImplRes.string.imagegen_card_share_failed)
        }
    }

    /**
     * 把生成图片载入输入栏作为下一轮改图参考图。
     *
     * @param path 受管图片绝对路径
     * @author Joker.X
     */
    fun onEditGeneratedImage(path: String) {
        viewModelScope.launch {
            val attachment = withContext(Dispatchers.IO) {
                generatedImageRepository.listRecords().firstOrNull { record -> record.filePath == path }
                    ?.let { record -> generatedImageRepository.toComposerAttachment(record) }
            }
            if (attachment == null) {
                _imageGenNotice.value = appContext.getString(ImplRes.string.imagegen_card_image_missing)
                return@launch
            }
            AiComposerPendingAttachments.post(attachment)
            _imageGenNotice.value = appContext.getString(ImplRes.string.imagegen_card_edit_loaded_hint)
        }
    }

    /** 消费生图卡片操作提示。 */
    fun consumeImageGenNotice() {
        _imageGenNotice.value = null
    }

    /** 当前会话的消息列表：历史消息之后跟随本轮运行产生的消息。 */
    val messages: StateFlow<List<AiChatEntry>> = session.messages

    /** 当前运行阶段。 */
    val runPhase: StateFlow<AgentRunPhase> = runControl.runPhase

    /** 等待用户审批的工具请求。 */
    val pendingApprovals = runControl.pendingApprovals

    /** 当前运行的用量统计。 */
    val runUsage: StateFlow<AgentRunUsage> = runControl.runUsage

    /** 最近一次上下文压缩状态。 */
    val compaction: StateFlow<AgentRunCompaction?> = runControl.compaction

    /** 当前或最近一次运行是否为压缩操作：覆盖层与任务控制据此过滤。 */
    val isCompactRun: StateFlow<Boolean> = runControl.isCompactRun

    /** 压缩运行状态：STARTED 时为 true，其他阶段为 false。 */
    val isCompactingNow: StateFlow<Boolean> = runControl.isCompactingNow

    /** 压缩结束后的提示文案；进行中时为 null，由界面展示进行态。 */
    val compactResultText: StateFlow<String?> = runControl.compactResultText

    /** 会话累计统计：按轮汇总历史与本轮用量。 */
    val sessionStats: StateFlow<AiSessionStats> = runControl.sessionStats

    /** 当前模型的上下文窗口。 */
    val contextWindow: StateFlow<Int?> = runControl.contextWindow

    /** 云模型配置与执行策略。 */
    val settings = models.settings

    /** 当前所选端侧模型的展示名，未选择或不存在时为 null。 */
    val localModelName: StateFlow<String?> = models.localModelName

    /** 已下载到本地的端侧模型，供首页模型选择弹窗展示。 */
    val installedLocalModels: StateFlow<List<LocalModel>> = models.installedLocalModels

    /** 全局执行通道状态，用于展示无障碍与特权服务是否就绪。 */
    val privilege: StateFlow<PrivilegeUiState> = PrivilegeState.uiState

    /** 已启用的供应商配置，输入栏模型菜单只展示可被选中的配置。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>> = models.providerConfigs

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String> = models.selectedProviderConfigId

    /** 压缩上下文按钮是否可点：存在可折叠的助手历史且当前没有活动运行。 */
    val canCompactContext: StateFlow<Boolean> = runControl.canCompactContext

    /** 会话列表：与首页侧边抽屉共享同一份进程级状态。 */
    val conversations: StateFlow<List<AiConversation>> = AiConversationState.conversations

    /** 当前会话标识：与首页侧边抽屉共享同一份进程级状态。 */
    val currentConversationId: StateFlow<String?> = AiConversationState.currentConversationId

    /** 任务输入草稿只读状态流，供页面收集展示。 */
    val taskDraft: StateFlow<String> = session.draft

    /** 页面阶段：由消息列表与运行快照共同推导。 */
    val uiState: StateFlow<AiUiState> = combine(
        messages,
        chatController.snapshot,
        session.historyLoading,
    ) { entries, snapshot, loadingHistory ->
        when {
            // 历史消息读取中先铺骨架，避免空态引导一闪而过。
            loadingHistory && entries.isEmpty() -> AiUiState.Loading
            snapshot.phase == AgentRunPhase.FAILED && entries.isEmpty() -> AiUiState.Error(
                snapshot.error?.message.orEmpty(),
            )

            snapshot.phase == AgentRunPhase.RUNNING && entries.isEmpty() -> AiUiState.Loading
            entries.isEmpty() -> AiUiState.Empty
            else -> AiUiState.Success
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiUiState.Empty)

    init {
        // 云端配置首屏也要主动重读，避免仓库初始化时序导致模型菜单只显示端侧模型。
        viewModelScope.launch { providerConfigRepository.reload() }
        // 端侧模型列表由下载记录表 Flow 自动刷新，无需手动扫描。
        // 端侧引擎在发送消息时按需初始化，界面可先展示初始化状态。
        // 端侧运行目录读取工具列表页的开关，进入对话前完成水合。
        viewModelScope.launch { aiToolCatalogState.load() }
        // 运行快照逐条转换为消息模型：新一轮开始时把上一轮收口为历史消息。
        viewModelScope.launch {
            session.observeRuns(
                onRunStarted = { suggestions.clear() },
                onRunCompleted = {
                    mindSettings.afterChat()
                    speech.speakLatestReply()
                },
                onTerminal = { phase -> suggestions.refresh(phase) },
            )
        }
        // 关闭推荐回复时立即收起已展示的入口，不等下一次运行。
        viewModelScope.launch {
            replySuggestionSettingsState.enabled.collect { enabled ->
                if (!enabled) suggestions.clear()
            }
        }
        // 会话切换时终止当前运行、清空本轮消息并读取目标会话的历史消息。
        viewModelScope.launch {
            session.observeConversations(onSwitched = { suggestions.clear() })
        }
    }

    /**
     * 解析步骤截图的绝对文件，缺失时返回空。
     *
     * @param path 数据库中的相对路径
     * @return 可读文件，缺失时为空
     * @author Joker.X
     */
    fun resolveImage(path: String?): java.io.File? = imageRepository.resolve(path)

    /**
     * 更新任务输入草稿。
     *
     * @param value 任务描述
     * @author Joker.X
     */
    fun onTaskChange(value: String) = session.updateDraft(value)

    /** 清空任务输入草稿。 */
    fun clearDraft() = session.clearDraft()

    /**
     * 提交任务并启动一次 Agent 运行。
     *
     * @param attachments 待发送附件
     * @return 提交或补充指令被受理时为 true
     * @author Joker.X
     */
    fun onSend(attachments: List<AiComposerAttachment> = emptyList()): Boolean = turns.send(attachments)

    /**
     * 按消息标识打开转存表单，避免误用其他轮次的操作。
     * @param key 助手消息标识
     * @param action 转存类型
     */
    fun onConvertTrace(key: String, action: AiReplySuggestionAction) {
        val entries = messages.value
        val index = entries.indexOfFirst { it.key == key }
        val assistant = entries.getOrNull(index) as? AiChatEntry.Assistant
        if (assistant == null || assistant.status.phase != AiAssistantPhase.COMPLETED || assistant.body.failed) {
            AppSnackbar.show("请选择已完成的操作")
            return
        }
        val macro = action == AiReplySuggestionAction.CONVERT_TO_MACRO
        val task = entries.take(index).filterIsInstance<AiChatEntry.User>().lastOrNull()?.text.orEmpty()
        viewModelScope.launch {
            val rows = withContext(Dispatchers.Default) { TraceSelection.prepare(assistant.tools, macro) }
            if (rows.isEmpty()) {
                AppSnackbar.show("本轮没有可转存的步骤")
                return@launch
            }
            showTraceSelectionSheet(rows, macro) { selected -> saveSelection(task, macro, selected) }
        }
    }

    /**
     * @param task 原始任务名称
     * @param macro 是否保存为录制
     * @param selected 用户确认的步骤
     */
    private fun saveSelection(task: String, macro: Boolean, selected: List<TraceSelection>) {
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    val tools = selected.flatMap { it.materialize() }
                    if (macro) {
                        val result = AiToolTraceConverter.toMacro(task, tools)
                        val draft = result.value ?: return@withContext result.skipped.first()
                        if (RecordMacroState.saveDraft(draft)) "已保存录制，请从操作起始页回放" else "录制保存失败"
                    } else {
                        val result = AiToolTraceConverter.toRule(task, tools)
                        val draft = result.value ?: return@withContext result.skipped.first()
                        when (subscriptionRepository.addLocalSubscription(draft)) {
                            is SubscriptionImportResult.Success -> "已保存本地规则，请核对后启用"
                            is SubscriptionImportResult.Failure -> "规则保存失败"
                        }
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "转存失败，请检查快照和存储空间"
            }
            AppSnackbar.show(message)
        }
    }

    /** 启动一次纯压缩运行。 */
    fun compactCurrentContext() = runControl.compactCurrentContext()

    /** 取消当前运行。 */
    fun onCancel() = runControl.cancel()

    /**
     * 停止单个运行中的子智能体，不影响父运行及同轮其他子智能体。
     *
     * @param snapshot 时间线中的子智能体快照
     * @return 命中活跃实例并触发停止时为 true
     */
    fun onStopSubagent(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): Boolean = subagentSessionStore.cancelSubagentByUser(
        parentRunId = snapshot.parentRunId,
        toolCallId = snapshot.parentToolCallId,
        subagentId = snapshot.subagentId,
    )

    /**
     * 从会话存储读取子智能体未折叠的完整步骤与汇报。
     *
     * @param snapshot 时间线中的子智能体快照
     * @return 完整快照，记录不可用时为 null
     */
    suspend fun loadSubagentSnapshot(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot? {
        if (snapshot.sessionScopeKey.isBlank() || snapshot.subagentId.isBlank()) return null
        return subagentSessionStore.loadFullSnapshot(
            sessionScopeKey = snapshot.sessionScopeKey,
            subagentId = snapshot.subagentId,
        )
    }

    /** 暂停当前运行。 */
    fun onPause() = runControl.pause()

    /** 继续当前运行。 */
    fun onResume() = runControl.resume()

    /**
     * 排入补充指令。
     *
     * @param text 补充指令正文
     * @return 入队成功时为 true
     * @author Joker.X
     */
    fun onSteer(text: String): Boolean = runControl.steer(text)

    /**
     * 允许本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun onApprove(toolCallId: String): Boolean = runControl.approve(toolCallId)

    /**
     * 拒绝本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @param reason 拒绝说明
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun onReject(toolCallId: String, reason: String = ""): Boolean = runControl.reject(toolCallId, reason)

    /**
     * 回退到指定用户消息：撤回该轮及其后的问答，并把原文放回输入框。
     *
     * @param entry 要回退到的用户消息
     * @author Joker.X
     */
    fun onRewindTo(entry: AiChatEntry.User) = turns.onRewindTo(entry)

    /**
     * 重新生成本轮回复。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onRegenerateMessage(entry: AiChatEntry.Assistant) = turns.onRegenerateMessage(entry)

    /**
     * 删除本轮问答。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onDeleteMessage(entry: AiChatEntry.Assistant) = turns.onDeleteMessage(entry)

    /**
     * 以本轮为终点创建分支会话并切换过去。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onBranchMessage(entry: AiChatEntry.Assistant) = turns.onBranchMessage(entry)

    /** 新建会话并切换过去，空会话不重复创建。 */
    fun newConversation() = session.newConversation()

    /**
     * 切换当前会话。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    fun selectConversation(id: String) = session.selectConversation(id)

    /**
     * 重命名会话。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    fun renameConversation(id: String, title: String) = session.renameConversation(id, title)

    /**
     * 设置或取消会话置顶。
     *
     * @param id 会话标识
     * @param pinned 是否置顶
     * @author Joker.X
     */
    fun setPinned(id: String, pinned: Boolean) = session.setPinned(id, pinned)

    /**
     * 删除会话及消息与截图。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    fun deleteConversation(id: String) = session.deleteConversation(id)

    /**
     * 选择端侧模型并预热引擎。
     *
     * @param id 端侧模型标识
     * @author Joker.X
     */
    fun onSelectLocalModel(id: String) = models.selectLocalModel(id)

    /**
     * 切换当前供应商配置，同时退出端侧模型模式。
     *
     * @param configId 供应商配置标识
     * @author Joker.X
     */
    fun onSelectProviderConfig(configId: String) = models.selectProviderConfig(configId)
}