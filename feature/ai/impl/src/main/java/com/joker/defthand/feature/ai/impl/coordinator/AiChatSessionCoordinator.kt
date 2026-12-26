package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiChatSnapshotMapper
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * AI 对话会话协调器。
 *
 * 持有会话级状态：已完成与当前轮次的消息、历史读取标记、输入草稿、运行序号与上一阶段。
 * 运行快照在这里转换为消息模型，会话切换在这里收口本轮状态并重新读取历史；
 * 回退、删除与分支等会话内结构变更也在此统一执行，界面只消费只读状态流。
 *
 * @param scope 视图模型协程作用域
 * @param chatController 对话运行接入层
 * @param transcriptRecorder 对话消息落库器
 * @param imageRepository 会话截图仓库
 * @param subagentSessionStore 子智能体会话仓库，会话删除时同步清理所属子智能体
 * @author Joker.X
 */
internal class AiChatSessionCoordinator(
    private val scope: CoroutineScope,
    private val chatController: AiAgentChatController,
    private val transcriptRecorder: AiChatTranscriptRecorder,
    private val imageRepository: AiImageRepository,
    private val subagentSessionStore: SubagentSessionStore,
) {

    /** 已完成轮次的消息，连续运行之间保留。 */
    private val settledEntries = MutableStateFlow<List<AiChatEntry>>(emptyList())

    /** 当前运行轮次的消息。 */
    private val currentEntries = MutableStateFlow<List<AiChatEntry>>(emptyList())

    /** 历史消息是否仍在读取，用于首屏直接铺聊天骨架。 */
    private val historyLoadingInternal = MutableStateFlow(false)

    /** 任务输入草稿可变状态源。 */
    private val draftInternal = MutableStateFlow("")

    /** 运行序号，用于区分连续运行的列表项键。 */
    private var runToken = 0L

    /** 上一次收集到的运行阶段，用于识别新一轮运行的开始。 */
    private var previousPhase = AgentRunPhase.IDLE

    /** 提交中标记：历史读取与运行启动在协程内完成，阻止同一帧重复提交。 */
    internal var sending = false

    /** 当前会话的消息列表：历史消息之后跟随本轮运行产生的消息。 */
    val messages: StateFlow<List<AiChatEntry>> = combine(settledEntries, currentEntries) { settled, current ->
        settled + current
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** 历史消息读取状态。 */
    val historyLoading: StateFlow<Boolean> = historyLoadingInternal.asStateFlow()

    /** 任务输入草稿只读状态流，供页面收集展示。 */
    val draft: StateFlow<String> = draftInternal.asStateFlow()

    /** 当前运行轮次的消息快照。 */
    val currentEntriesSnapshot: List<AiChatEntry> get() = currentEntries.value

    /** 当前运行序号，用于丢弃上一轮产生的异步结果。 */
    val currentRunToken: Long get() = runToken

    /**
     * 读取本轮最后一条助手回复。
     *
     * @return 最后一条助手回复，未产生时为 null
     * @author Joker.X
     */
    fun lastAssistant(): AiChatEntry.Assistant? =
        currentEntries.value.filterIsInstance<AiChatEntry.Assistant>().lastOrNull()

    /**
     * 更新任务输入草稿。
     *
     * @param value 草稿内容
     * @author Joker.X
     */
    fun updateDraft(value: String) {
        draftInternal.value = value
    }

    /** 清空任务输入草稿。 */
    fun clearDraft() {
        draftInternal.value = ""
    }

    /**
     * 采集运行快照并驱动消息流转。
     *
     * 新一轮开始时把上一轮收口为历史消息；进入终态时分别触发自动朗读与推荐回复生成，
     * 页面重新打开不会重放历史回复，也不会重复请求推荐。
     *
     * @param onRunStarted 新一轮运行的附加处理，用于丢弃上一轮推荐
     * @param onRunCompleted 本轮运行从非终态进入完成时的附加处理
     * @param onTerminal 本轮运行进入终态时的附加处理
     * @author Joker.X
     */
    suspend fun observeRuns(
        onRunStarted: () -> Unit,
        onRunCompleted: () -> Unit,
        onTerminal: (AgentRunPhase) -> Unit,
    ) {
        chatController.snapshot.collect { snapshot ->
            // 只有从空闲或终态进入运行才算新一轮；暂停恢复与审批解除属于同一轮的阶段回退，
            // 收口本轮会产生重复消息，也会让上一轮的状态行残留到下一轮。
            val startsRun = snapshot.phase == AgentRunPhase.RUNNING &&
                (previousPhase == AgentRunPhase.IDLE || previousPhase.isTerminal) &&
                snapshot.messages.isNotEmpty()
            if (startsRun) {
                commitCurrentEntries()
                runToken++
                // 新一轮运行开始时清掉上一轮的推荐，避免旧建议挂在新回复下方。
                onRunStarted()
            }
            if (snapshot.phase == AgentRunPhase.IDLE) {
                // 历史消息由会话切换负责加载，本分支仅清空本轮运行态。
                currentEntries.value = emptyList()
            } else if (snapshot.messages.isNotEmpty()) {
                // 历史轮次占用会话内序号，本轮轮次序号需要整体后移，动作才能定位到正确轮次。
                val turnOffset = settledEntries.value.count { entry -> entry is AiChatEntry.User }
                currentEntries.value = AiChatSnapshotMapper.map(
                    snapshot = snapshot,
                    runToken = runToken,
                    turnOffset = turnOffset,
                    userImages = snapshot.userImages,
                )
            }
            // 仅在本轮运行从非终态进入完成时触发自动朗读，页面重新打开不会重播历史回复。
            val previousRunning = previousPhase == AgentRunPhase.RUNNING ||
                previousPhase == AgentRunPhase.PAUSED ||
                previousPhase == AgentRunPhase.AWAITING_APPROVAL
            if (snapshot.phase == AgentRunPhase.COMPLETED && previousRunning) {
                onRunCompleted()
            }
            // 只在进入终态的那一次快照上生成推荐：工具活动此时已定格，后续状态更新不再重复请求。
            if (snapshot.phase.isTerminal && !previousPhase.isTerminal && !snapshot.isCompactRun) {
                onTerminal(snapshot.phase)
            }
            previousPhase = snapshot.phase
        }
    }

    /**
     * 采集会话切换事件。
     *
     * 切换时终止当前运行、清空本轮消息并读取目标会话的历史消息；推荐等上一轮产物由调用方清理。
     *
     * @param selections 首页选中的会话标识流
     * @param onSwitched 会话切换后的附加处理，用于丢弃上一轮推荐
     * @author Joker.X
     */
    suspend fun observeConversations(
        selections: StateFlow<String?> = AiConversationState.currentConversationId,
        onSwitched: () -> Unit,
    ) {
        // 快速连续切换时取消旧查询，避免过期历史覆盖目标会话。
        selections.collectLatest { id ->
            draftInternal.value = ""
            chatController.finish()
            currentEntries.value = emptyList()
            previousPhase = AgentRunPhase.IDLE
            // 推荐属于上一次运行，切换会话后必须丢弃。
            onSwitched()
            historyLoadingInternal.value = true
            // 历史来自消息表，界面只接收还原后的消息模型。
            settledEntries.value = transcriptRecorder.load(id)
            historyLoadingInternal.value = false
        }
    }

    /**
     * 清空本轮运行消息。
     *
     * @author Joker.X
     */
    fun clearCurrentEntries() {
        currentEntries.value = emptyList()
    }

    /**
     * 重新读取指定会话的历史消息。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    suspend fun reloadHistory(conversationId: String?) {
        settledEntries.value = transcriptRecorder.load(conversationId)
    }

    /** 把当前轮次收口为历史消息。 */
    private fun commitCurrentEntries() {
        val current = currentEntries.value
        if (current.isEmpty()) return
        settledEntries.value = settledEntries.value + current
        currentEntries.value = emptyList()
    }

    /**
     * 执行回退：撤回该轮问答并把原文放回输入框。
     *
     * @param entry 要回退到的用户消息
     * @author Joker.X
     */
    fun rewindTo(entry: AiChatEntry.User) {
        draftInternal.value = entry.text
        val list = messages.value
        val entryIndex = list.indexOfFirst { item -> item.key == entry.key }
        if (entryIndex < 0) return
        // 界面列表与消息表的用户轮次同序，回退按轮次序号在两边同时生效。
        val turnIndex = list.take(entryIndex + 1).count { item -> item is AiChatEntry.User } - 1
        val settled = settledEntries.value
        val settledIndex = settled.indexOfFirst { item -> item.key == entry.key }
        if (settledIndex >= 0) {
            settledEntries.value = settled.take(settledIndex)
            currentEntries.value = emptyList()
        } else {
            val current = currentEntries.value
            val currentIndex = current.indexOfFirst { item -> item.key == entry.key }
            if (currentIndex >= 0) {
                currentEntries.value = current.take(currentIndex)
            }
        }
        // 消息表同步删除该轮次起的全部消息，重新进入会话不会看到已撤回内容。
        val conversationId = AiConversationState.currentConversationId.value
        scope.launch { transcriptRecorder.rewindTo(conversationId, turnIndex) }
    }

    /**
     * 执行删除：移除该轮全部消息并重新读取剩余历史。
     *
     * @param turnIndex 轮次序号
     * @author Joker.X
     */
    fun deleteTurn(turnIndex: Int) {
        scope.launch {
            val conversationId = AiConversationState.currentConversationId.value
            if (!transcriptRecorder.deleteTurn(conversationId, turnIndex)) return@launch
            settledEntries.value = transcriptRecorder.load(conversationId)
            currentEntries.value = emptyList()
        }
    }

    /**
     * 以指定轮次为终点创建分支会话并切换过去。
     *
     * @param turnIndex 轮次序号
     * @author Joker.X
     */
    fun branchFromTurn(turnIndex: Int) {
        scope.launch {
            val conversationId = AiConversationState.currentConversationId.value
            val newConversationId = transcriptRecorder.branchFromTurn(conversationId, turnIndex)
            if (newConversationId == null) {
                AppSnackbar.show(ImplRes.string.ai_chat_branch_failed)
                return@launch
            }
            AiConversationState.selectConversation(newConversationId)
            AppSnackbar.show(ImplRes.string.ai_chat_branch_done)
        }
    }

    /** 新建会话并切换过去。 */
    fun newConversation() {
        // 空会话不重复创建，避免侧边栏一路点出一堆空对话。
        AiConversationState.newConversationIfNeeded(onBlocked = {})
    }

    /**
     * 切换当前会话。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    fun selectConversation(id: String) {
        AiConversationState.selectConversation(id)
    }

    /**
     * 重命名会话。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    fun renameConversation(id: String, title: String) {
        AiConversationState.renameConversation(id, title)
    }

    /**
     * 设置或取消会话置顶。
     *
     * @param id 会话标识
     * @param pinned 是否置顶
     * @author Joker.X
     */
    fun setPinned(id: String, pinned: Boolean) {
        AiConversationState.setPinned(id, pinned)
    }

    /**
     * 删除会话及消息与截图。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    fun deleteConversation(id: String) {
        AiConversationState.deleteConversation(id)
        // 会话删除时同步清理该会话的步骤截图与子智能体会话，避免私有目录与数据库残留。
        scope.launch {
            imageRepository.deleteConversation(id)
            subagentSessionStore.clearConversation(id)
        }
    }
}
