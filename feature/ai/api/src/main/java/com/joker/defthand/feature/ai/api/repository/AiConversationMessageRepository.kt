package com.joker.defthand.feature.ai.api.repository

import android.graphics.Bitmap
import com.joker.defthand.feature.ai.api.database.AiConversationDataSource
import com.joker.defthand.feature.ai.api.database.AiMessageDataSource
import com.joker.defthand.feature.ai.api.database.AiStepDataSource
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.runtime.AiRole
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock

/**
 * 会话消息与转录仓库。
 *
 * 负责消息行的观察与读取、用户与助手消息的追加、流式消息更新、转录整体替换、按顺序号或轮次
 * 回退、按会话标记流式失败，以及旧运行层的步骤记录兼容写入。会话条目的创建、重命名、置顶与
 * 删除见 [AiConversationRepository]。
 *
 * 所有消息写入与 [AiConversationRepository] 共享 [AiConversationWriteLock]：同一会话内的
 * 顺序号由本仓库统一分配，会话级删除不会与消息写入交错。读方法不加锁，直接走数据源。
 *
 * @param messageDataSource 消息数据源
 * @param conversationDataSource 会话数据源，用于刷新更新时间与运行状态
 * @param aiStepDataSource 旧运行层的步骤记录数据源
 * @param imageStore 截图仓库
 * @param writeLock 会话与消息共用的写入互斥锁
 * @author Joker.X
 */
@Singleton
class AiConversationMessageRepository @Inject constructor(
    private val messageDataSource: AiMessageDataSource,
    private val conversationDataSource: AiConversationDataSource,
    private val aiStepDataSource: AiStepDataSource,
    private val imageStore: AiImageDataSource,
    private val writeLock: AiConversationWriteLock,
) {

    /**
     * 读取会话消息条数。
     *
     * 用于判断这段对话是否已有内容：空会话不需要铺骨架，也不该被重复新建。
     *
     * @param conversationId 会话标识
     * @return 消息条数
     * @author Joker.X
     */
    suspend fun messageCount(conversationId: String): Int =
        messageDataSource.countByConversation(conversationId)

    /**
     * 观察指定会话的消息。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息流
     * @author Joker.X
     */
    fun observeMessages(conversationId: String): Flow<List<AiMessageEntity>> =
        messageDataSource.observeByConversation(conversationId)

    /**
     * 读取指定会话的消息快照。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息列表
     * @author Joker.X
     */
    suspend fun messages(conversationId: String): List<AiMessageEntity> =
        readOrFallback(emptyList()) { messageDataSource.listByConversation(conversationId) }

    /**
     * 读取单条消息。
     *
     * @param id 消息标识
     * @return 消息，不存在时为 null
     * @author Joker.X
     */
    suspend fun findMessage(id: String): AiMessageEntity? =
        readOrFallback(null) { messageDataSource.findById(id) }

    /**
     * 读取指定会话的消息，并转换为新版对话消息模型。
     *
     * 适合按模型协议消费历史的场景（如上下文恢复），界面渲染使用 [messages] 的实体字段。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的对话消息
     * @author Joker.X
     */
    suspend fun conversationMessages(conversationId: String): List<ConversationMessage> =
        messages(conversationId).map { row -> row.toConversationMessage() }

    /**
     * 读取会话内下一个可用的顺序号。
     *
     * 运行开始前取一次，运行期间按该值累加，保证一次运行的消息连续且可覆盖写入。
     *
     * @param conversationId 会话标识
     * @return 下一个顺序号
     * @author Joker.X
     */
    suspend fun nextSortIndex(conversationId: String): Int =
        readOrFallback(0) { messageDataSource.nextSortIndex(conversationId) }

    /**
     * 追加一条用户输入。
     *
     * 会话还没有实质标题时用首条用户输入替换占位标题，并刷新更新时间。
     *
     * @param conversationId 会话标识
     * @param text 用户输入
     * @return 消息标识
     * @author Joker.X
     */
    suspend fun appendUserMessage(conversationId: String, text: String): String =
        writeLock.mutex.withLock {
            val id = appendLocked(
                conversationId = conversationId,
                type = AiMessageTypes.USER,
                content = text,
            )
            val conversation = conversationDataSource.findById(conversationId)
            if (conversation != null && conversation.title == AiConversationTitles.DEFAULT) {
                conversationDataSource.updateTitle(conversationId, AiConversationTitles.from(text))
            }
            id
        }

    /**
     * 开始一条流式助手正文。
     *
     * @param conversationId 会话标识
     * @return 消息标识
     * @author Joker.X
     */
    suspend fun beginAssistantMessage(conversationId: String): String = writeLock.mutex.withLock {
        appendLocked(
            conversationId = conversationId,
            type = AiMessageTypes.ASSISTANT,
            content = "",
            status = AiMessageStatuses.STREAMING,
        )
    }

    /**
     * 更新流式消息的正文与思考内容。
     *
     * @param messageId 消息标识
     * @param content 当前完整正文
     * @param reasoningContent 当前完整思考正文
     * @author Joker.X
     */
    suspend fun updateStreamingMessage(
        messageId: String,
        content: String,
        reasoningContent: String = "",
    ) {
        runCatching {
            messageDataSource.updateContent(
                id = messageId,
                content = content,
                reasoningContent = reasoningContent,
                status = AiMessageStatuses.STREAMING,
            )
        }
    }

    /**
     * 结束一条流式消息。
     *
     * @param messageId 消息标识
     * @param content 最终正文
     * @param reasoningContent 最终思考正文
     * @param failed 是否因失败结束
     * @author Joker.X
     */
    suspend fun finishAssistantMessage(
        messageId: String,
        content: String,
        reasoningContent: String = "",
        failed: Boolean = false,
    ) = writeLock.mutex.withLock {
        messageDataSource.updateContent(
            id = messageId,
            content = content,
            reasoningContent = reasoningContent,
            status = if (failed) AiMessageStatuses.FAILED else AiMessageStatuses.DONE,
        )
    }

    /**
     * 用一批消息替换会话尾部。
     *
     * 运行层按内存快照生成消息行后整体写入：起始顺序号之前的消息保持不变，
     * 写入范围之后的多余行被删除。运行中断时已写入的行仍然保留。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 本次写入的起始顺序号
     * @param rows 待写入的消息行
     * @author Joker.X
     */
    suspend fun replaceTranscript(
        conversationId: String,
        fromSortIndex: Int,
        rows: List<AiMessageEntity>,
    ) = writeLock.mutex.withLock {
        messageDataSource.replaceFrom(conversationId, fromSortIndex, rows)
        conversationDataSource.updateUpdatedAt(conversationId, System.currentTimeMillis())
    }

    /**
     * 追加一条已完成的助手正文。
     *
     * @param conversationId 会话标识
     * @param text 正文
     * @return 消息标识
     * @author Joker.X
     */
    suspend fun appendAssistantMessage(conversationId: String, text: String): String =
        writeLock.mutex.withLock {
            appendLocked(
                conversationId = conversationId,
                type = AiMessageTypes.ASSISTANT,
                content = text,
            )
        }

    /**
     * 追加一条系统提示或运行结论。
     *
     * 提示码写入 [AiMessageEntity.content]，展示文案写入 [AiMessageEntity.resultSummary]，
     * 与 Eta 的 `system_notice` 存法一致。
     *
     * @param conversationId 会话标识
     * @param code 提示码
     * @param detail 展示文案
     * @return 消息标识
     * @author Joker.X
     */
    suspend fun appendSystemNotice(
        conversationId: String,
        code: String,
        detail: String,
    ): String = writeLock.mutex.withLock {
        appendLocked(
            conversationId = conversationId,
            type = AiMessageTypes.SYSTEM_NOTICE,
            content = code,
            resultSummary = detail,
        )
    }

    /**
     * 回退到指定顺序号之前。
     *
     * 撤回该顺序号起的全部消息，会话从该位置继续；界面模型与消息表因此保持一致。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 起始顺序号（含）
     * @author Joker.X
     */
    suspend fun rewindTo(conversationId: String, fromSortIndex: Int) = writeLock.mutex.withLock {
        messageDataSource.deleteFromSortIndex(conversationId, fromSortIndex)
        conversationDataSource.updateUpdatedAt(conversationId, System.currentTimeMillis())
    }

    /**
     * 回退到指定轮次用户消息之前。
     *
     * 界面列表与消息表的用户消息同序，按轮次序号删除即可让两边保持一致；
     * 轮次不存在时不产生写操作。
     *
     * @param conversationId 会话标识
     * @param turnIndex 用户消息轮次序号，从 0 开始
     * @return 命中该轮次并完成删除时为 true
     * @author Joker.X
     */
    suspend fun rewindToUserTurn(conversationId: String, turnIndex: Int): Boolean =
        writeLock.mutex.withLock {
            if (turnIndex < 0) return@withLock false
            val sortIndex = messageDataSource.userSortIndex(conversationId, turnIndex)
                ?: return@withLock false
            messageDataSource.deleteFromSortIndex(conversationId, sortIndex)
            conversationDataSource.updateUpdatedAt(conversationId, System.currentTimeMillis())
            true
        }

    /**
     * 把会话内仍在流式的消息收口为失败态。
     *
     * 用户中途停止生成时，流式消息不会走到正常收尾；不收口会让历史消息一直带生成中标记。
     *
     * @param conversationId 会话标识，可为空
     * @author Joker.X
     */
    suspend fun failStreamingMessages(conversationId: String?) {
        if (conversationId.isNullOrBlank()) return
        runCatching {
            messageDataSource.updateStatusByConversation(
                conversationId = conversationId,
                from = AiMessageStatuses.STREAMING,
                to = AiMessageStatuses.FAILED,
            )
        }
    }

    /**
     * 读取最近若干轮对话，用于旧运行层的多轮上下文。
     *
     * 只保留用户输入与助手正文；思考、工具与系统提示不进入对话上下文。
     *
     * @param conversationId 会话标识，可为空
     * @param limit 最多保留的条数
     * @param excludeLastUser 是否排除末尾的本轮用户输入
     * @return 按时间升序的角色与正文
     * @author Joker.X
     */
    suspend fun recentHistory(
        conversationId: String?,
        limit: Int = 20,
        excludeLastUser: Boolean = false,
    ): List<Pair<AiRole, String>> {
        if (conversationId.isNullOrBlank()) return emptyList()
        return runCatching {
            conversationMessages(conversationId)
                .filter { message ->
                    message.role == AgentMessageRoles.USER || message.role == AgentMessageRoles.ASSISTANT
                }
                .filter { message -> message.content.isNotBlank() }
                .let { rows ->
                    if (excludeLastUser && rows.lastOrNull()?.role == AgentMessageRoles.USER) {
                        rows.dropLast(1)
                    } else {
                        rows
                    }
                }
                .takeLast(limit)
                .map { message ->
                    val role = if (message.role == AgentMessageRoles.USER) AiRole.User else AiRole.Assistant
                    role to message.content
                }
        }.getOrDefault(emptyList())
    }

    /**
     * 读取会话最近一次执行的旧步骤记录。
     *
     * @param conversationId 会话标识
     * @return 步骤记录列表，读取失败时为空列表
     * @author Joker.X
     */
    suspend fun latestSteps(conversationId: String): List<AiStepEntity> =
        runCatching { aiStepDataSource.latestByConversation(conversationId) }
            .getOrDefault(emptyList())

    /**
     * 删除除指定会话外的全部旧步骤记录。
     *
     * @param sessionId 保留的会话标识
     * @author Joker.X
     */
    suspend fun deleteOtherStepSessions(sessionId: Long) {
        runCatching { aiStepDataSource.deleteOtherSessions(sessionId) }
    }

    /**
     * 写入一条旧步骤记录。
     *
     * @param entity 步骤记录
     * @return 新增记录主键
     * @author Joker.X
     */
    suspend fun insertStep(entity: AiStepEntity): Long = aiStepDataSource.insert(entity)

    // ---------------------------------------------------------------------
    // 旧运行层兼容写入：会话/消息模型改造后保留原方法，供 runtime/run 逐步退役。
    // ---------------------------------------------------------------------

    /**
     * 写入一轮用户输入并把会话标记为运行中。
     *
     * @param conversationId 会话标识，可为空
     * @param text 用户输入
     * @author Joker.X
     */
    suspend fun writeUserTurn(conversationId: String?, text: String) {
        if (conversationId.isNullOrBlank()) return
        runCatching {
            appendUserMessage(conversationId, text)
            updateConversationStatus(conversationId, AiChatConversationStatus.RUNNING)
        }
    }

    /**
     * 写入一条执行计划。
     *
     * 计划以单条系统提示保存，步骤按行拼接；执行进度由运行态渲染，不逐条落库。
     *
     * @param conversationId 会话标识，可为空
     * @param steps 计划步骤
     * @param launchApp 首个要打开的应用名
     * @author Joker.X
     */
    suspend fun writePlan(conversationId: String?, steps: List<String>, launchApp: String) {
        if (conversationId.isNullOrBlank() || steps.isEmpty()) return
        runCatching {
            val detail = buildString {
                if (launchApp.isNotBlank()) {
                    append(launchApp)
                    append('\n')
                }
                append(steps.joinToString("\n"))
            }
            appendSystemNotice(conversationId, NOTICE_PLAN, detail)
        }
    }

    /**
     * 开始一条流式助手正文。
     *
     * @param conversationId 会话标识，可为空
     * @return 消息标识，未落库时为 null
     * @author Joker.X
     */
    suspend fun beginAssistantStream(conversationId: String?): String? {
        if (conversationId.isNullOrBlank()) return null
        return runCatching { beginAssistantMessage(conversationId) }.getOrNull()
    }

    /**
     * 结束一条流式助手正文。
     *
     * @param messageId 消息标识，为空时不写
     * @param content 最终正文
     * @param durationMs 本轮耗时
     * @param failed 是否因失败结束
     * @author Joker.X
     */
    suspend fun finishAssistantStream(
        messageId: String?,
        content: String,
        durationMs: Long,
        failed: Boolean = false,
    ) {
        if (messageId.isNullOrBlank()) return
        runCatching { finishAssistantMessage(messageId, content, failed = failed) }
    }

    /**
     * 开始一条流式思考消息。
     *
     * @param conversationId 会话标识，可为空
     * @return 消息标识，未落库时为 null
     * @author Joker.X
     */
    suspend fun beginThinking(conversationId: String?): String? {
        if (conversationId.isNullOrBlank()) return null
        return runCatching {
            writeLock.mutex.withLock {
                appendLocked(
                    conversationId = conversationId,
                    type = AiMessageTypes.THINKING,
                    content = "",
                    status = AiMessageStatuses.STREAMING,
                )
            }
        }.getOrNull()
    }

    /**
     * 更新流式思考正文。
     *
     * @param messageId 消息标识，为空时不写
     * @param content 当前完整思考内容
     * @author Joker.X
     */
    suspend fun updateThinking(messageId: String?, content: String) {
        if (messageId.isNullOrBlank()) return
        runCatching { updateStreamingMessage(messageId, content) }
    }

    /**
     * 结束一条思考消息。
     *
     * @param messageId 消息标识，为空时不写
     * @param content 最终思考内容
     * @param durationMs 这段思考的耗时
     * @author Joker.X
     */
    suspend fun finishThinking(messageId: String?, content: String, durationMs: Long = 0L) {
        if (messageId.isNullOrBlank()) return
        runCatching { finishAssistantMessage(messageId, content) }
    }

    /**
     * 写入一条执行步骤并保存截图。
     *
     * @param conversationId 会话标识，可为空
     * @param stepIndex 步骤序号
     * @param action 动作描述
     * @param result 执行结果
     * @param success 是否成功
     * @param durationMs 耗时
     * @param screenshot 本步画面，为空时不保存截图
     * @param modelMs 模型耗时
     * @param actionMs 动作耗时
     * @param inputTokens 输入 Token
     * @param outputTokens 输出 Token
     * @param cachedTokens 命中缓存 Token
     * @author Joker.X
     */
    suspend fun writeStep(
        conversationId: String?,
        stepIndex: Int,
        action: String,
        result: String,
        success: Boolean,
        durationMs: Long,
        screenshot: Bitmap? = null,
        modelMs: Long = 0L,
        actionMs: Long = 0L,
        inputTokens: Int = 0,
        outputTokens: Int = 0,
        cachedTokens: Int = 0,
    ) {
        if (conversationId.isNullOrBlank()) return
        runCatching {
            val messageId = imageStore.newId()
            // 截图先落文件再写相对路径：数据库只存路径，界面按需读取。
            val imagePath = screenshot?.let { bitmap -> imageStore.save(conversationId, messageId, bitmap) }
            writeLock.mutex.withLock {
                appendLocked(
                    conversationId = conversationId,
                    type = AiMessageTypes.TOOL,
                    content = action,
                    id = messageId,
                    imagePath = imagePath,
                    toolName = action,
                    toolStatus = if (success) TOOL_SUCCEEDED else TOOL_FAILED,
                    resultSummary = result,
                    stepCount = stepIndex,
                    llmMs = modelMs.takeIf { value -> value > 0L },
                    toolMs = actionMs.takeIf { value -> value > 0L },
                    inputTokens = inputTokens.takeIf { value -> value > 0 },
                    outputTokens = outputTokens.takeIf { value -> value > 0 },
                    cachedTokens = cachedTokens.takeIf { value -> value > 0 },
                )
            }
        }
        // 位图由调用方负责回收，方法内不持有引用，避免界面仍在绘制时被释放。
    }

    /**
     * 写入一次运行的终态结论。
     *
     * 成功写一条助手正文，失败写一条系统提示，并同步会话状态。
     *
     * @param conversationId 会话标识，可为空
     * @param outcome 终态，null 表示未结束
     * @param message 结论文本
     * @param durationMs 本轮耗时
     * @author Joker.X
     */
    suspend fun writeOutcome(
        conversationId: String?,
        outcome: AiRunOutcome?,
        message: String?,
        durationMs: Long = 0L,
    ) {
        if (conversationId.isNullOrBlank() || outcome == null) return
        runCatching {
            when (outcome) {
                AiRunOutcome.SUCCESS -> {
                    appendAssistantMessage(conversationId, message.orEmpty())
                    updateConversationStatus(conversationId, AiChatConversationStatus.DONE)
                }

                AiRunOutcome.FAILURE -> {
                    appendSystemNotice(conversationId, NOTICE_RUN_FAILED, message.orEmpty())
                    updateConversationStatus(conversationId, AiChatConversationStatus.FAILED)
                }
            }
        }
    }

    /**
     * 把会话标记为已完成。
     *
     * @param conversationId 会话标识，可为空
     * @author Joker.X
     */
    suspend fun statusDone(conversationId: String?) {
        if (conversationId.isNullOrBlank()) return
        runCatching { updateConversationStatus(conversationId, AiChatConversationStatus.DONE) }
    }

    /**
     * 记录一次被用户结束的运行。
     *
     * @param conversationId 会话标识，可为空
     * @author Joker.X
     */
    suspend fun statusCancelled(conversationId: String?) {
        if (conversationId.isNullOrBlank()) return
        runCatching { updateConversationStatus(conversationId, AiChatConversationStatus.IDLE) }
    }

    /**
     * 更新会话运行状态，调用方不得持有写入锁。
     *
     * @param conversationId 会话标识
     * @param status 状态
     * @author Joker.X
     */
    private suspend fun updateConversationStatus(
        conversationId: String,
        status: AiChatConversationStatus,
    ) {
        conversationDataSource.updateStatus(conversationId, status.value, System.currentTimeMillis())
    }

    /**
     * 执行读取并为失败提供兜底值。
     *
     * 协程取消继续上抛：吞掉取消会让调用方协程无法结束。其余异常按兜底值处理，
     * 读取失败不阻断页面渲染。
     *
     * @param fallback 失败时的兜底值
     * @param block 读取逻辑
     * @return 读取结果或兜底值
     * @author Joker.X
     */
    private inline fun <T> readOrFallback(fallback: T, block: () -> T): T = try {
        block()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Throwable) {
        fallback
    }

    /**
     * 在写锁内追加一条消息并刷新会话更新时间。
     *
     * @param conversationId 会话标识
     * @param type 消息类型
     * @param content 正文
     * @param id 消息标识，默认新生成
     * @param imagePath 截图相对路径
     * @param status 消息状态
     * @param toolCallId 工具调用标识
     * @param toolName 工具名
     * @param toolStatus 工具状态
     * @param argumentsSummary 参数摘要
     * @param resultSummary 结果摘要
     * @param stepCount 步骤序号
     * @param llmMs 模型耗时
     * @param toolMs 工具耗时
     * @param inputTokens 输入 Token
     * @param outputTokens 输出 Token
     * @param cachedTokens 命中缓存 Token
     * @return 消息标识
     * @author Joker.X
     */
    private suspend fun appendLocked(
        conversationId: String,
        type: String,
        content: String,
        id: String = imageStore.newId(),
        imagePath: String? = null,
        status: String = AiMessageStatuses.DONE,
        toolCallId: String? = null,
        toolName: String? = null,
        toolStatus: String? = null,
        argumentsSummary: String? = null,
        resultSummary: String? = null,
        stepCount: Int? = null,
        llmMs: Long? = null,
        toolMs: Long? = null,
        inputTokens: Int? = null,
        outputTokens: Int? = null,
        cachedTokens: Int? = null,
    ): String {
        // 顺序号由数据源统一分配，写入后会话按最新时间排到列表首位。
        val sortIndex = messageDataSource.nextSortIndex(conversationId)
        messageDataSource.upsert(
            AiMessageEntity(
                id = id,
                conversationId = conversationId,
                sortIndex = sortIndex,
                type = type,
                content = content,
                status = status,
                imagePath = imagePath,
                toolCallId = toolCallId,
                toolName = toolName,
                toolStatus = toolStatus,
                argumentsSummary = argumentsSummary,
                resultSummary = resultSummary,
                stepCount = stepCount,
                llmMs = llmMs,
                toolMs = toolMs,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                cachedTokens = cachedTokens,
                createdAt = System.currentTimeMillis(),
            ),
        )
        conversationDataSource.updateUpdatedAt(conversationId, System.currentTimeMillis())
        return id
    }

    private companion object {

        /** 计划提示码。 */
        const val NOTICE_PLAN = "plan"

        /** 运行失败提示码。 */
        const val NOTICE_RUN_FAILED = "run_failed"

        /** 工具执行成功状态。 */
        const val TOOL_SUCCEEDED = "succeeded"

        /** 工具执行失败状态。 */
        const val TOOL_FAILED = "failed"
    }
}
