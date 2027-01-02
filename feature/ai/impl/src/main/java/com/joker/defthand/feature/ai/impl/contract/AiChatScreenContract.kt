package com.joker.defthand.feature.ai.impl.contract

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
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
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 对话页契约。
 *
 * 只声明页面与组件实际读取的状态与动作；由 [AiChatScreenContractAdapter] 把对话 ViewModel 的
 * 公开状态与事件收窄为本契约，组件不接触 ViewModel 本身。
 */
internal interface AiChatScreenContract {

    /** 页面阶段：加载、成功、空内容或失败。 */
    val uiState: StateFlow<AiUiState>

    /** 会话消息列表：用户消息与助手气泡按时间排列。 */
    val messages: StateFlow<List<AiChatEntry>>

    /** 当前运行阶段，驱动停止、暂停与等待审批入口。 */
    val runPhase: StateFlow<AgentRunPhase>

    /** 等待用户审批的工具请求。 */
    val pendingApprovals: StateFlow<List<AgentPendingApproval>>

    /** 当前运行的用量统计。 */
    val runUsage: StateFlow<AgentRunUsage>

    /** 模型上下文窗口。 */
    val contextWindow: StateFlow<Int?>

    /** 最近一次上下文压缩状态。 */
    val compaction: StateFlow<AgentRunCompaction?>

    /** 会话累计统计。 */
    val sessionStats: StateFlow<AiSessionStats>

    /** 当前会话标识，切换会话时重置列表动画与朗读。 */
    val currentConversationId: StateFlow<String?>

    /** 设置状态：当前模型来源与模型标识。 */
    val settings: StateFlow<AiSettingsUiState>

    /** 当前所选端侧模型展示名。 */
    val localModelName: StateFlow<String?>

    /** 已下载到本地的端侧模型。 */
    val installedLocalModels: StateFlow<List<LocalModel>>

    /** 已配置的供应商列表。 */
    val providerConfigs: StateFlow<List<AiProviderConfig>>

    /** 当前选中的供应商配置标识。 */
    val selectedProviderConfigId: StateFlow<String>

    /** 压缩按钮是否可点。 */
    val canCompactContext: StateFlow<Boolean>

    /** 压缩是否进行中。 */
    val isCompactingNow: StateFlow<Boolean>

    /** 压缩完成或失败后的提示文案。 */
    val compactResultText: StateFlow<String?>

    /** 当前运行是否为压缩操作。 */
    val isCompactRun: StateFlow<Boolean>

    /** 最后一次运行的推荐回复。 */
    val replySuggestions: StateFlow<AiReplySuggestions>

    /** 朗读控制器：消息区逐条播放与播放条共用同一实例。 */
    val ttsController: AiTtsPlayer?

    /**
     * 提交当前草稿与附件。
     *
     * @param attachments 待随消息发送的附件
     * @return 输入是否被接受
     */
    fun onSend(attachments: List<AiComposerAttachment>): Boolean

    /** 取消当前运行。 */
    fun onCancel()

    /** 暂停当前运行。 */
    fun onPause()

    /** 继续被暂停的运行。 */
    fun onResume()

    /**
     * 允许工具调用。
     *
     * @param toolCallId 工具调用标识
     */
    fun onApprove(toolCallId: String)

    /**
     * 拒绝工具调用。
     *
     * @param toolCallId 工具调用标识
     */
    fun onReject(toolCallId: String)

    /**
     * 转存指定消息的操作。
     *
     * @param key 消息标识
     * @param action 转存类型
     */
    fun onConvertTrace(key: String, action: AiReplySuggestionAction)

    /**
     * @param entry 助手消息
     * @return 当前消息可显示的转存操作
     */
    suspend fun traceOffer(entry: AiChatEntry.Assistant): TraceOffer?

    /**
     * 回退到指定用户消息。
     *
     * @param entry 目标用户消息
     */
    fun onRewindTo(entry: AiChatEntry.User)

    /**
     * 重新生成指定助手消息。
     *
     * @param entry 目标助手消息
     */
    fun onRegenerateMessage(entry: AiChatEntry.Assistant)

    /**
     * 删除指定助手消息。
     *
     * @param entry 目标助手消息
     */
    fun onDeleteMessage(entry: AiChatEntry.Assistant)

    /**
     * 以指定助手消息为终点创建分支。
     *
     * @param entry 目标助手消息
     */
    fun onBranchMessage(entry: AiChatEntry.Assistant)

    /**
     * 解析步骤截图的相对路径。
     *
     * @param path 截图相对路径
     * @return 解析后的文件，无法解析时为空
     */
    fun resolveImage(path: String?): File?

    /**
     * 预览步骤截图。
     *
     * @param file 截图文件
     */
    fun onPreviewImage(file: File)

    /** 压缩当前上下文。 */
    fun compactCurrentContext()

    /** 生图卡片操作的一次性提示。 */
    val imageGenNotice: StateFlow<String?>

    /** 保存生成图片到系统相册。 */
    fun onSaveGeneratedImages(paths: List<String>)

    /** 分享生成图片。 */
    fun onShareGeneratedImage(path: String)

    /** 把生成图片载入输入栏继续改图。 */
    fun onEditGeneratedImage(path: String)

    /** 消费生图卡片操作提示。 */
    fun onConsumeImageGenNotice()

    /**
     * 停止单个运行中的子智能体。
     *
     * @param snapshot 时间线中的子智能体快照
     * @return 命中活跃实例并触发停止时为 true
     */
    fun onStopSubagent(snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot): Boolean

    /**
     * 读取子智能体完整详情。
     *
     * @param snapshot 时间线中的子智能体快照
     * @return 完整快照，记录不可用时为 null
     */
    suspend fun loadSubagentSnapshot(
        snapshot: com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot,
    ): com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot?
}
