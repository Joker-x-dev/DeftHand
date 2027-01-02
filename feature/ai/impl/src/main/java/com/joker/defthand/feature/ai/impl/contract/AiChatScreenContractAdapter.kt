package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.component.stepImagePreview
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceOffer
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.state.AiUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import com.joker.defthand.feature.ai.impl.viewmodel.AiViewModel
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 对话页契约适配器。
 *
 * 把 [AiViewModel] 的公开状态与事件原样转发给 [AiChatScreenContract]，不承载业务判断。
 *
 * @param viewModel 对话页 ViewModel
 */
internal class AiChatScreenContractAdapter(
    private val viewModel: AiViewModel,
) : AiChatScreenContract {

    /** 页面阶段。 */
    override val uiState: StateFlow<AiUiState> = viewModel.uiState

    /** 会话消息列表。 */
    override val messages: StateFlow<List<AiChatEntry>> = viewModel.messages

    /** 当前运行阶段。 */
    override val runPhase: StateFlow<AgentRunPhase> = viewModel.runPhase

    /** 待审批工具请求。 */
    override val pendingApprovals: StateFlow<List<AgentPendingApproval>> = viewModel.pendingApprovals

    /** 当前运行用量。 */
    override val runUsage: StateFlow<AgentRunUsage> = viewModel.runUsage

    /** 模型上下文窗口。 */
    override val contextWindow: StateFlow<Int?> = viewModel.contextWindow

    /** 最近一次上下文压缩状态。 */
    override val compaction: StateFlow<AgentRunCompaction?> = viewModel.compaction

    /** 会话累计统计。 */
    override val sessionStats: StateFlow<AiSessionStats> = viewModel.sessionStats

    /** 当前会话标识。 */
    override val currentConversationId: StateFlow<String?> = viewModel.currentConversationId

    /** 设置状态。 */
    override val settings: StateFlow<AiSettingsUiState> = viewModel.settings

    /** 当前端侧模型展示名。 */
    override val localModelName: StateFlow<String?> = viewModel.localModelName

    /** 已下载的端侧模型。 */
    override val installedLocalModels: StateFlow<List<LocalModel>> = viewModel.installedLocalModels

    /** 已配置的供应商列表。 */
    override val providerConfigs: StateFlow<List<AiProviderConfig>> = viewModel.providerConfigs

    /** 当前选中的供应商配置标识。 */
    override val selectedProviderConfigId: StateFlow<String> = viewModel.selectedProviderConfigId

    /** 压缩按钮是否可点。 */
    override val canCompactContext: StateFlow<Boolean> = viewModel.canCompactContext

    /** 压缩是否进行中。 */
    override val isCompactingNow: StateFlow<Boolean> = viewModel.isCompactingNow

    /** 压缩结果提示文案。 */
    override val compactResultText: StateFlow<String?> = viewModel.compactResultText

    /** 当前运行是否为压缩操作。 */
    override val isCompactRun: StateFlow<Boolean> = viewModel.isCompactRun

    /** 最后一次运行的推荐回复。 */
    override val replySuggestions: StateFlow<AiReplySuggestions> = viewModel.replySuggestions

    /** 朗读控制器。 */
    override val ttsController: AiTtsPlayer? get() = viewModel.ttsController

    /** 提交草稿与附件。 */
    override fun onSend(attachments: List<AiComposerAttachment>): Boolean = viewModel.onSend(attachments)

    /** 取消当前运行。 */
    override fun onCancel() = viewModel.onCancel()

    /** 暂停当前运行。 */
    override fun onPause() = viewModel.onPause()

    /** 继续被暂停的运行。 */
    override fun onResume() = viewModel.onResume()

    /** 允许工具调用。 */
    override fun onApprove(toolCallId: String) {
        viewModel.onApprove(toolCallId)
    }

    /** 拒绝工具调用。 */
    override fun onReject(toolCallId: String) {
        viewModel.onReject(toolCallId)
    }

    /** 转存指定消息的操作。 */
    override fun onConvertTrace(key: String, action: AiReplySuggestionAction) = viewModel.onConvertTrace(key, action)

    /**
     * @param entry 助手消息
     * @return 当前消息可显示的转存操作
     */
    override suspend fun traceOffer(entry: AiChatEntry.Assistant): TraceOffer? = viewModel.traceOffer(entry)

    /** 回退到指定用户消息。 */
    override fun onRewindTo(entry: AiChatEntry.User) = viewModel.onRewindTo(entry)

    /** 重新生成指定助手消息。 */
    override fun onRegenerateMessage(entry: AiChatEntry.Assistant) =
        viewModel.onRegenerateMessage(entry)

    /** 删除指定助手消息。 */
    override fun onDeleteMessage(entry: AiChatEntry.Assistant) = viewModel.onDeleteMessage(entry)

    /** 以指定助手消息为终点创建分支。 */
    override fun onBranchMessage(entry: AiChatEntry.Assistant) = viewModel.onBranchMessage(entry)

    /** 解析步骤截图路径。 */
    override fun resolveImage(path: String?): File? = viewModel.resolveImage(path)

    /** 预览步骤截图：交给公共图片查看页展示。 */
    override fun onPreviewImage(file: File) = stepImagePreview(file).open()

    /** 压缩当前上下文。 */
    override fun compactCurrentContext() = viewModel.compactCurrentContext()

    /** 生图卡片操作的一次性提示。 */
    override val imageGenNotice: StateFlow<String?> = viewModel.imageGenNotice

    /** 保存生成图片到系统相册。 */
    override fun onSaveGeneratedImages(paths: List<String>) = viewModel.onSaveGeneratedImages(paths)

    /** 分享生成图片。 */
    override fun onShareGeneratedImage(path: String) = viewModel.onShareGeneratedImage(path)

    /** 把生成图片载入输入栏继续改图。 */
    override fun onEditGeneratedImage(path: String) = viewModel.onEditGeneratedImage(path)

    /** 消费生图卡片操作提示。 */
    override fun onConsumeImageGenNotice() = viewModel.consumeImageGenNotice()

    /** 停止单个运行中的子智能体。 */
    override fun onStopSubagent(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): Boolean = viewModel.onStopSubagent(snapshot)

    /** 读取子智能体完整详情。 */
    override suspend fun loadSubagentSnapshot(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot? =
        viewModel.loadSubagentSnapshot(snapshot)
}
