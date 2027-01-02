package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.preview.AiScreenPreviewData
import com.joker.defthand.feature.ai.impl.contract.AgentToolsContract
import com.joker.defthand.feature.ai.impl.contract.AiChatScreenContract
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.contract.AiMemoryContract
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceOffer
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.state.AgentToolsUiState
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import com.joker.defthand.feature.ai.impl.state.AiUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 预览用对话页契约。
 *
 * 以静态状态满足页面渲染，动作全部为空实现，不触发任何业务请求。
 *
 * @param uiState 页面阶段
 * @param messages 消息列表
 * @param runPhase 运行阶段
 * @param runUsage 运行用量
 * @param contextWindow 上下文窗口
 * @param compaction 上下文压缩状态
 * @param replySuggestions 推荐回复
 * @param settings 设置状态
 * @param localModelName 端侧模型展示名
 * @param installedLocalModels 已下载端侧模型
 * @author Joker.X
 */
internal class AiChatPreviewScreenContract(
    uiState: AiUiState = AiUiState.Empty,
    messages: List<AiChatEntry> = emptyList(),
    runPhase: AgentRunPhase = AgentRunPhase.IDLE,
    runUsage: AgentRunUsage = AgentRunUsage(),
    contextWindow: Int? = null,
    compaction: AgentRunCompaction? = null,
    replySuggestions: AiReplySuggestions = AiReplySuggestions(),
    settings: AiSettingsUiState = AiScreenPreviewData.settings,
    localModelName: String? = AiScreenPreviewData.LOCAL_MODEL_NAME,
    installedLocalModels: List<LocalModel> = AiScreenPreviewData.localModels,
) : AiChatScreenContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AiUiState> = MutableStateFlow(uiState).asStateFlow()

    /** 会话消息列表。 */
    override val messages: StateFlow<List<AiChatEntry>> = MutableStateFlow(messages).asStateFlow()

    /** 当前运行阶段。 */
    override val runPhase: StateFlow<AgentRunPhase> = MutableStateFlow(runPhase).asStateFlow()

    /** 待审批工具请求。 */
    override val pendingApprovals: StateFlow<List<AgentPendingApproval>> =
        MutableStateFlow(emptyList<AgentPendingApproval>()).asStateFlow()

    /** 当前运行用量。 */
    override val runUsage: StateFlow<AgentRunUsage> = MutableStateFlow(runUsage).asStateFlow()

    /** 模型上下文窗口。 */
    override val contextWindow: StateFlow<Int?> = MutableStateFlow(contextWindow).asStateFlow()

    /** 最近一次上下文压缩状态。 */
    override val compaction: StateFlow<AgentRunCompaction?> = MutableStateFlow(compaction).asStateFlow()

    /** 会话累计统计。 */
    override val sessionStats: StateFlow<AiSessionStats> = MutableStateFlow(AiSessionStats()).asStateFlow()

    /** 当前会话标识。 */
    override val currentConversationId: StateFlow<String?> = MutableStateFlow("preview-conversation").asStateFlow()

    /** 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = MutableStateFlow(settings).asStateFlow()

    /** 当前端侧模型展示名。 */
    override val localModelName: StateFlow<String?> = MutableStateFlow(localModelName).asStateFlow()

    /** 已下载端侧模型。 */
    override val installedLocalModels: StateFlow<List<LocalModel>> =
        MutableStateFlow(installedLocalModels).asStateFlow()

    /** 已配置供应商列表。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> =
        MutableStateFlow(emptyList<AiProviderConfig>()).asStateFlow()

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> = MutableStateFlow("").asStateFlow()

    /** 压缩按钮是否可点。 */
    override val canCompactContext: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 压缩是否进行中。 */
    override val isCompactingNow: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 压缩结果提示文案。 */
    override val compactResultText: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()

    /** 当前运行是否为压缩操作。 */
    override val isCompactRun: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 最后一次运行的推荐回复。 */
    override val replySuggestions: StateFlow<AiReplySuggestions> =
        MutableStateFlow(replySuggestions).asStateFlow()

    /** 预览不展示朗读控制条。 */
    override val ttsController: AiTtsPlayer? = null

    /** 预览不发送消息。 */
    override fun onSend(attachments: List<AiComposerAttachment>): Boolean = false

    /** 预览不取消运行。 */
    override fun onCancel() = Unit

    /** 预览不暂停运行。 */
    override fun onPause() = Unit

    /** 预览不继续运行。 */
    override fun onResume() = Unit

    /** 预览不处理审批。 */
    override fun onApprove(toolCallId: String) = Unit

    /** 预览不处理审批。 */
    override fun onReject(toolCallId: String) = Unit

    /** 预览不发送建议。 */
    override fun onConvertTrace(key: String, action: AiReplySuggestionAction) = Unit

    /**
     * @param entry 助手消息
     * @return 当前消息可显示的转存操作
     */
    override suspend fun traceOffer(entry: AiChatEntry.Assistant): TraceOffer? = null

    /** 预览不回退消息。 */
    override fun onRewindTo(entry: AiChatEntry.User) = Unit

    /** 预览不重新生成。 */
    override fun onRegenerateMessage(entry: AiChatEntry.Assistant) = Unit

    /** 预览不删除消息。 */
    override fun onDeleteMessage(entry: AiChatEntry.Assistant) = Unit

    /** 预览不创建分支。 */
    override fun onBranchMessage(entry: AiChatEntry.Assistant) = Unit

    /** 预览不解析截图。 */
    override fun resolveImage(path: String?): File? = null

    /** 预览不打开截图。 */
    override fun onPreviewImage(file: File) = Unit

    /** 预览不压缩上下文。 */
    override fun compactCurrentContext() = Unit

    /** 预览不展示生图卡片提示。 */
    override val imageGenNotice: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()

    /** 预览不保存生成图片。 */
    override fun onSaveGeneratedImages(paths: List<String>) = Unit

    /** 预览不分享生成图片。 */
    override fun onShareGeneratedImage(path: String) = Unit

    /** 预览不改图。 */
    override fun onEditGeneratedImage(path: String) = Unit

    /** 预览不消费生图提示。 */
    override fun onConsumeImageGenNotice() = Unit

    /** 预览不停止子智能体。 */
    override fun onStopSubagent(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): Boolean = false

    /** 预览不加载子智能体完整详情。 */
    override suspend fun loadSubagentSnapshot(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot? = null
}

/**
 * 预览用输入胶囊契约。
 *
 * @param taskDraft 任务草稿
 * @param settings 设置状态
 * @param localModelName 端侧模型展示名
 * @param installedLocalModels 已下载端侧模型
 * @author Joker.X
 */
internal class AiChatPreviewComposerContract(
    taskDraft: String = "",
    settings: AiSettingsUiState = AiScreenPreviewData.settings,
    localModelName: String? = AiScreenPreviewData.LOCAL_MODEL_NAME,
    installedLocalModels: List<LocalModel> = AiScreenPreviewData.localModels,
) : AiComposerContract {

    /** 任务输入草稿。 */
    override val taskDraft: StateFlow<String> = MutableStateFlow(taskDraft).asStateFlow()

    /** 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = MutableStateFlow(settings).asStateFlow()

    /** 当前端侧模型展示名。 */
    override val localModelName: StateFlow<String?> = MutableStateFlow(localModelName).asStateFlow()

    /** 已下载端侧模型。 */
    override val installedLocalModels: StateFlow<List<LocalModel>> =
        MutableStateFlow(installedLocalModels).asStateFlow()

    /** 已配置供应商列表。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> =
        MutableStateFlow(emptyList<AiProviderConfig>()).asStateFlow()

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> = MutableStateFlow("").asStateFlow()

    /** 当前运行用量。 */
    override val runUsage: StateFlow<AgentRunUsage> = MutableStateFlow(AgentRunUsage()).asStateFlow()

    /** 模型上下文窗口。 */
    override val contextWindow: StateFlow<Int?> = MutableStateFlow<Int?>(null).asStateFlow()

    /** 最近一次上下文压缩状态。 */
    override val compaction: StateFlow<AgentRunCompaction?> =
        MutableStateFlow<AgentRunCompaction?>(null).asStateFlow()

    /** 会话累计统计。 */
    override val sessionStats: StateFlow<AiSessionStats> = MutableStateFlow(AiSessionStats()).asStateFlow()

    /** 压缩按钮是否可点。 */
    override val canCompactContext: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 预览不更新草稿。 */
    override fun onTaskChange(task: String) = Unit

    /** 预览不切换端侧模型。 */
    override fun onSelectLocalModel(modelId: String) = Unit

    /** 预览不切换供应商配置。 */
    override fun onSelectProviderConfig(configId: String) = Unit

    /** 预览不压缩上下文。 */
    override fun compactCurrentContext() = Unit
}

/**
 * 预览用记忆管理页契约。
 *
 * @param uiState 页面阶段
 * @param scopeEntries 记忆条目
 * @param selectedEntry 选中条目
 * @param draft 编辑草稿
 * @param draftByteSize 草稿字节数
 * @param hasUnsavedChanges 是否存在未保存改动
 * @param canSave 是否允许保存
 * @author Joker.X
 */
internal class AiMemoryPreviewContract(
    uiState: AiMemoryUiState = AiMemoryUiState.Success,
    scopeEntries: List<AiMemoryScopeEntry> = emptyList(),
    selectedEntry: AiMemoryScopeEntry = AiMemoryPreviewData.emptyEntry,
    draft: String = "",
    draftByteSize: Int = 0,
    hasUnsavedChanges: Boolean = false,
    canSave: Boolean = false,
) : AiMemoryContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AiMemoryUiState> = MutableStateFlow(uiState).asStateFlow()

    /** 记忆条目。 */
    override val scopeEntries: StateFlow<List<AiMemoryScopeEntry>> =
        MutableStateFlow(scopeEntries).asStateFlow()

    /** 选中条目。 */
    override val selectedEntry: StateFlow<AiMemoryScopeEntry> = MutableStateFlow(selectedEntry).asStateFlow()

    /** 编辑草稿。 */
    override val draft: StateFlow<String> = MutableStateFlow(draft).asStateFlow()

    /** 草稿字节数。 */
    override val draftByteSize: StateFlow<Int> = MutableStateFlow(draftByteSize).asStateFlow()

    /** 是否正在写入记忆。 */
    override val isSaving: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 是否存在未保存改动。 */
    override val hasUnsavedChanges: StateFlow<Boolean> = MutableStateFlow(hasUnsavedChanges).asStateFlow()

    /** 当前草稿是否允许保存。 */
    override val canSave: StateFlow<Boolean> = MutableStateFlow(canSave).asStateFlow()

    /** 关闭表单确认。 */
    override fun dismissFormConfirmation() = Unit

    /** 请求重置草稿。 */
    override fun requestReset() = Unit

    /** @return 放弃草稿后是否退出 */
    override fun confirmExit(): Boolean = false

    /** @return 是否允许直接返回 */
    override fun requestExit(): Boolean = false

    /** 当前文档错误。 */
    override val formErrors: StateFlow<Map<Unit, String>> = MutableStateFlow(emptyMap())

    /** 表单确认状态。 */
    override val formConfirmation: StateFlow<FormConfirmation> = MutableStateFlow(FormConfirmation.None)

    /** 单作用域容量上限（字节）。 */
    override val maxByteSize: Int = 64 * 1_024

    /** 待确认的删除操作。 */
    override val confirmation: StateFlow<AiMemoryConfirmation?> =
        MutableStateFlow<AiMemoryConfirmation?>(null).asStateFlow()

    /** 写入结果提示。 */
    override val notice: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()

    /** 预览不重新读取。 */
    override fun refresh() = Unit

    /** 预览不选中作用域。 */
    override fun onSelectScope(storageKey: String) = Unit

    /** 预览不更新草稿。 */
    override fun onDraftChange(value: String) = Unit

    /** 预览不放弃草稿。 */
    override fun onDiscardDraft() = Unit

    /** 预览不保存。 */
    override fun onSave() = Unit

    /** 预览不请求清空。 */
    override fun onRequestClearAll() = Unit

    /** 预览不请求删除。 */
    override fun onRequestDeleteScope(storageKey: String) = Unit

    /** 预览不确认删除。 */
    override fun onConfirmDeletion() = Unit

    /** 预览不关闭确认。 */
    override fun onDismissConfirmation() = Unit

    /** 预览不关闭提示。 */
    override fun onDismissNotice() = Unit
}

/**
 * 预览用工具列表页契约。
 *
 * @param uiState 页面阶段
 * @param showAll 是否展示全部能力
 * @param activeCategory 当前分类筛选
 * @param groups 工具分组
 * @param filterChips 筛选标签
 * @author Joker.X
 */
internal class AgentToolsPreviewContract(
    uiState: AgentToolsUiState = AgentToolsUiState.Success,
    showAll: Boolean = false,
    activeCategory: AgentToolCategory? = null,
    groups: List<AiToolGroup> = emptyList(),
    filterChips: List<AiToolFilterChip> = emptyList(),
    currentDeviceToolCount: Int = 0,
    allToolCount: Int = 0,
) : AgentToolsContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AgentToolsUiState> = MutableStateFlow(uiState).asStateFlow()

    /** 是否展示全部能力。 */
    /** 预览展示所有运行状态。 */
    override val availability = MutableStateFlow(ToolAvailabilityFilter.ALL)

    /** 当前开关未持久化。 */
    override val saveFailed = MutableStateFlow(false)

    /** 重试保存工具设置。 */
    override fun retrySave() = Unit

    /** 预览不写入筛选配置。 */
    override fun onAvailabilityChange(filter: ToolAvailabilityFilter) = Unit

    /** 预览标签页。 */
    override val showAll: StateFlow<Boolean> = MutableStateFlow(showAll).asStateFlow()

    /** 当前分类筛选。 */
    override val activeCategory: StateFlow<AgentToolCategory?> =
        MutableStateFlow(activeCategory).asStateFlow()

    /** 工具分组。 */
    override val displayGroups: StateFlow<List<AiToolGroup>> = MutableStateFlow(groups).asStateFlow()

    /** 筛选标签。 */
    override val filterChips: StateFlow<List<AiToolFilterChip>> = MutableStateFlow(filterChips).asStateFlow()

    /** 当前设备可用工具总数。 */
    override val currentDeviceToolCount: StateFlow<Int> =
        MutableStateFlow(currentDeviceToolCount).asStateFlow()

    /** 全部能力工具总数。 */
    override val allToolCount: StateFlow<Int> = MutableStateFlow(allToolCount).asStateFlow()

    /** 当前打开说明弹窗的工具。 */
    override val selectedTool: StateFlow<AiToolItem?> = MutableStateFlow<AiToolItem?>(null).asStateFlow()

    /** 精简工具模式开关。 */
    override val compactMode: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 本地模型强制精简模式。 */
    override val compactModeForced: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    /** 预览不重试。 */
    override fun onRetry() = Unit

    /** 预览不切换标签页。 */
    override fun onShowAllChange(showAll: Boolean) = Unit

    /** 预览不切换分类。 */
    override fun onCategorySelected(category: AgentToolCategory?) = Unit

    /** 预览不打开说明。 */
    override fun onToolInfoClick(tool: AiToolItem) = Unit

    /** 预览不关闭说明。 */
    override fun onInfoDismiss() = Unit

    /** 预览不切换精简模式。 */
    override fun onCompactModeChange(enabled: Boolean) = Unit

    /** 预览不切换工具开关。 */
    override fun onToolEnabledChange(name: String, enabled: Boolean) = Unit

    /** 预览不切换整组开关。 */
    override fun onGroupEnabledChange(category: AgentToolCategory, enabled: Boolean) = Unit
}