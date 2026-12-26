package com.joker.defthand.feature.ai.impl.runtime.chat

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiChatTranscriptMapper
import com.joker.defthand.feature.ai.impl.model.rowId
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCoordinator
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 对话消息落库器。
 *
 * 观察运行快照并把消息写入仓库：用户输入在运行开始时立即落库，之后每轮结束、阶段变化与
 * 终止状态各同步一次，运行被取消或应用被杀时已产生的消息仍在库里。落库范围从本次运行的
 * 起始顺序号开始，重复同步是覆盖写入，不会产生重复行。
 *
 * 历史读取同样收敛到本类：页面只拿界面消息模型，不接触消息行与仓库细节。
 *
 * @param messageRepository 会话消息与转录仓库
 * @param conversationRepository 会话元信息仓库，用于同步运行状态
 * @param coordinator 运行协调器
 * @param titleGenerator 会话标题生成器，首轮结束后触发一次
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiChatTranscriptRecorder @Inject constructor(
    private val messageRepository: AiConversationMessageRepository,
    private val conversationRepository: AiConversationRepository,
    private val coordinator: AgentRunCoordinator,
    private val titleGenerator: AiConversationTitleGenerator,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 当前运行的落库任务，新运行开始时替换。 */
    private var job: Job? = null

    /**
     * 开始记录一次运行。
     *
     * @param conversationId 会话标识，为空时不落库
     * @param userText 本轮用户输入
     * @param runConfig 本次运行使用的模型配置，用于首轮标题生成
     * @param userImages 本轮用户消息携带的图片 data URL
     * @author Joker.X
     */
    fun begin(
        conversationId: String?,
        userText: String,
        runConfig: ModelConfig,
        userImages: List<String> = emptyList(),
    ) {
        if (conversationId.isNullOrBlank() || userText.isBlank()) return
        job?.cancel()
        job = applicationScope.launch {
            // 起始顺序号取一次，本次运行的消息以它为起点连续写入。
            val fromSortIndex = messageRepository.nextSortIndex(conversationId)
            // 用户输入先落库：模型还没有输出也能保住本轮提问，并据此生成会话标题。
            runCatching { messageRepository.appendUserMessage(conversationId, userText) }
            var persistedRound = NOT_PERSISTED
            var persistedPhase = AgentRunPhase.IDLE
            var titleScheduled = false
            // 首轮运行的起始顺序号固定为 0，只在正常结束时触发一次标题生成。
            val firstTurn = fromSortIndex == 0
            coordinator.snapshot.collect { snapshot ->
                if (snapshot.phase == AgentRunPhase.IDLE) return@collect
                val terminal = snapshot.phase.isTerminal
                val roundChanged = snapshot.round != persistedRound
                val phaseChanged = snapshot.phase != persistedPhase
                if (roundChanged || phaseChanged || terminal) {
                    sync(conversationId, fromSortIndex, snapshot, userImages)
                    persistedRound = snapshot.round
                    persistedPhase = snapshot.phase
                    if (snapshot.phase == AgentRunPhase.COMPLETED && !titleScheduled) {
                        titleScheduled = true
                        titleGenerator.schedule(
                            conversationId = conversationId,
                            userText = userText,
                            assistantText = snapshot.lastAssistantText(),
                            runConfig = runConfig,
                            firstTurn = firstTurn,
                        )
                    }
                }
            }
        }
    }

    /**
     * 读取会话历史并还原为界面消息模型。
     *
     * @param conversationId 会话标识，为空时返回空列表
     * @return 历史消息列表
     * @author Joker.X
     */
    suspend fun load(conversationId: String?): List<AiChatEntry> {
        if (conversationId.isNullOrBlank()) return emptyList()
        return try {
            // 历史记录的反序列化与轮次合并不占用侧栏动画的主线程。
            withContext(Dispatchers.Default) {
                AiChatTranscriptMapper.toEntries(
                    conversationId = conversationId,
                    rows = messageRepository.messages(conversationId),
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            emptyList()
        }
    }

    /**
     * 读取会话的多轮上下文历史。
     *
     * 只取用户输入与助手正文：思考、工具活动与系统提示不属于对话内容，混入会干扰模型；
     * 工具调用链在消息表里只保存了结果行，重放会给服务商留下没有发起方的工具消息。
     *
     * @param conversationId 会话标识，为空时没有历史
     * @param prompt 本轮即将发送的用户输入
     * @return 按时间顺序排列的历史消息，最新的在最后
     * @author Joker.X
     */
    suspend fun loadContextHistory(conversationId: String?, prompt: String): List<ConversationMessage> {
        if (conversationId.isNullOrBlank()) return emptyList()
        val rows = try {
            messageRepository.messages(conversationId)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            return emptyList()
        }
        val messages = rows.mapNotNull { row ->
            if (row.type != AiMessageTypes.USER && row.type != AiMessageTypes.ASSISTANT) {
                return@mapNotNull null
            }
            row.content.takeIf { content -> content.isNotBlank() }?.let { content ->
                ConversationMessage(
                    role = AiMessageTypes.roleOf(row.type),
                    content = content,
                    messageId = row.id,
                )
            }
        }
        // 本轮输入由运行入口单独下发；末条与它相同时说明异步落库已先写入，去掉以免重复。
        val last = messages.lastOrNull()
        val duplicated = last != null && last.role == AgentMessageRoles.USER && last.content == prompt.trim()
        return if (duplicated) messages.dropLast(1) else messages
    }

    /**
     * 回退到指定轮次用户消息之前。
     *
     * @param conversationId 会话标识，为空时不处理
     * @param turnIndex 用户消息轮次序号，从 0 开始
     * @return 命中并删除成功时为 true
     * @author Joker.X
     */
    suspend fun rewindTo(conversationId: String?, turnIndex: Int): Boolean {
        if (conversationId.isNullOrBlank() || turnIndex < 0) return false
        return try {
            messageRepository.rewindToUserTurn(conversationId, turnIndex)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            false
        }
    }

    /**
     * 删除指定轮次的全部消息。
     *
     * 先删除该轮起始顺序号之后的内容，再把后续轮次重新编号写回，保证顺序号连续、行标识
     * 与会话内位置一致；删除后重新进入会话看不到已删除内容。
     *
     * @param conversationId 会话标识，为空时不处理
     * @param turnIndex 用户消息轮次序号，从 0 开始
     * @return 命中并删除成功时为 true
     * @author Joker.X
     */
    suspend fun deleteTurn(conversationId: String?, turnIndex: Int): Boolean {
        if (conversationId.isNullOrBlank() || turnIndex < 0) return false
        return try {
            val rows = messageRepository.messages(conversationId)
            val turnStarts = rows.indices.filter { index -> rows[index].type == AiMessageTypes.USER }
            val startIndex = turnStarts.getOrNull(turnIndex) ?: return false
            val endIndex = turnStarts.getOrNull(turnIndex + 1) ?: rows.size
            val startSortIndex = rows[startIndex].sortIndex
            val tail = rows.subList(endIndex, rows.size).mapIndexed { offset, row ->
                val sortIndex = startSortIndex + offset
                row.copy(
                    id = rowId(conversationId, sortIndex),
                    conversationId = conversationId,
                    sortIndex = sortIndex,
                )
            }
            messageRepository.rewindTo(conversationId, startSortIndex)
            if (tail.isNotEmpty()) {
                messageRepository.replaceTranscript(conversationId, startSortIndex, tail)
            }
            true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            false
        }
    }

    /**
     * 以指定轮次为终点创建分支会话。
     *
     * 分支会话复制该轮及之前的全部消息并重新编号，标题沿用原会话，便于在原会话与分支之间对照。
     *
     * @param conversationId 会话标识，为空时不处理
     * @param turnIndex 作为终点的用户消息轮次序号，从 0 开始
     * @return 新会话标识，创建失败时为 null
     * @author Joker.X
     */
    suspend fun branchFromTurn(conversationId: String?, turnIndex: Int): String? {
        if (conversationId.isNullOrBlank() || turnIndex < 0) return null
        return try {
            val rows = messageRepository.messages(conversationId)
            val turnStarts = rows.indices.filter { index -> rows[index].type == AiMessageTypes.USER }
            turnStarts.getOrNull(turnIndex) ?: return null
            val endIndex = turnStarts.getOrNull(turnIndex + 1) ?: rows.size
            val selected = rows.subList(0, endIndex)
            if (selected.isEmpty()) return null
            val title = conversationRepository.findConversation(conversationId)?.title
            val newConversationId = conversationRepository.createConversation(
                title = title,
                parentConversationId = conversationId,
            )
            messageRepository.replaceTranscript(
                conversationId = newConversationId,
                fromSortIndex = 0,
                rows = selected.mapIndexed { offset, row ->
                    row.copy(
                        id = rowId(newConversationId, offset),
                        conversationId = newConversationId,
                        sortIndex = offset,
                    )
                },
            )
            newConversationId
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            null
        }
    }

    /**
     * 生成消息行标识。
     *
     * @param conversationId 会话标识
     * @param sortIndex 顺序号
     * @return 行标识
     * @author Joker.X
     */
    private fun rowId(conversationId: String, sortIndex: Int): String =
        conversationId + "#" + sortIndex

    /**
     * 同步一次运行快照。
     *
     * 落库失败不中断运行：界面渲染不依赖落库结果，写入失败只影响历史回看。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 本次运行的起始顺序号
     * @param snapshot 运行快照
     * @param userImages 本轮用户消息携带的图片 data URL
     * @author Joker.X
     */
    private suspend fun sync(
        conversationId: String,
        fromSortIndex: Int,
        snapshot: AgentRunSnapshot,
        userImages: List<String>,
    ) {
        runCatching {
            messageRepository.replaceTranscript(
                conversationId = conversationId,
                fromSortIndex = fromSortIndex,
                rows = AiChatTranscriptMapper.toRows(
                    conversationId = conversationId,
                    fromSortIndex = fromSortIndex,
                    snapshot = snapshot,
                    userImages = userImages,
                ),
            )
            conversationRepository.updateStatus(conversationId, snapshot.phase.toConversationStatus())
        }
    }

    /**
     * 读取快照中最后一条助手正文。
     *
     * 标题生成只使用首轮最终回复；没有正文时返回空字符串，由生成器退回首条用户输入。
     *
     * @return 最后一条助手正文
     * @author Joker.X
     */
    private fun AgentRunSnapshot.lastAssistantText(): String =
        messages.filterIsInstance<AgentRunMessage.Assistant>().lastOrNull()?.text.orEmpty()

    /**
     * 运行阶段转会话状态。
     *
     * @return 会话状态
     * @author Joker.X
     */
    private fun AgentRunPhase.toConversationStatus(): AiChatConversationStatus = when (this) {
        AgentRunPhase.COMPLETED -> AiChatConversationStatus.DONE
        AgentRunPhase.FAILED -> AiChatConversationStatus.FAILED
        AgentRunPhase.CANCELLED, AgentRunPhase.IDLE -> AiChatConversationStatus.IDLE
        else -> AiChatConversationStatus.RUNNING
    }

    private companion object {

        /** 尚未落库过的轮次。 */
        const val NOT_PERSISTED = -1
    }
}
