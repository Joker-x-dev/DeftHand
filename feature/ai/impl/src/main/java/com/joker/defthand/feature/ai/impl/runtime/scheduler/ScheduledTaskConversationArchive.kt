package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 定时任务归档会话实现。
 *
 * 独立会话模式每次运行新建会话，主对话列表不被刷屏；专属频道模式复用同一会话并按时间续写每轮记录。
 * 会话正文写入用户指令、模型最终结果与异常说明，会话状态随运行终态更新。
 */
@Singleton
internal class ScheduledTaskConversationArchive @Inject constructor(
    private val conversationRepository: AiConversationRepository,
    private val messageRepository: AiConversationMessageRepository,
    private val taskRepository: ScheduledTaskRepository,
) : ScheduledTaskArchive {

    override suspend fun open(task: ScheduledTask, runId: String, startedAt: Long): ScheduledTaskArchiveSession {
        val localTime = Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER)
        val conversationId = if (task.sessionMode == ScheduledTaskSessionMode.DEDICATED) {
            val existingKey = task.dedicatedConversationKey?.takeIf { it.isNotBlank() }
            if (existingKey != null && conversationRepository.findConversation(existingKey) != null) {
                existingKey
            } else {
                val created = conversationRepository.createConversation(title = task.name.take(MAX_TITLE_CHARS))
                runCatching { taskRepository.updateDedicatedConversationKey(task.id, created, startedAt) }
                created
            }
        } else {
            conversationRepository.createConversation(title = task.name.take(MAX_TITLE_CHARS) + " · " + localTime)
        }
        val history = if (task.sessionMode == ScheduledTaskSessionMode.DEDICATED) {
            messageRepository
                .conversationMessages(conversationId)
                .filter { it.role == "user" || it.role == "assistant" }
                .filter { it.content.isNotBlank() }
                .takeLast(DEDICATED_HISTORY_LIMIT)
        } else {
            emptyList()
        }
        runCatching { conversationRepository.updateStatus(conversationId, AiChatConversationStatus.RUNNING) }
        runCatching {
            messageRepository.appendUserMessage(
                conversationId,
                if (task.sessionMode == ScheduledTaskSessionMode.DEDICATED) {
                    "【定时任务 · " + localTime + "】\n" + task.prompt
                } else {
                    task.prompt
                },
            )
        }
        return ScheduledTaskArchiveSession(conversationId, history)
    }

    override suspend fun close(
        session: ScheduledTaskArchiveSession,
        task: ScheduledTask,
        status: ScheduledTaskRunStatus,
        assistantText: String,
        summary: String,
    ) {
        val conversationId = session.conversationId
        if (status.isSuccess) {
            runCatching { messageRepository.appendAssistantMessage(conversationId, assistantText.ifBlank { summary }) }
            runCatching { conversationRepository.updateStatus(conversationId, AiChatConversationStatus.DONE) }
        } else if (status == ScheduledTaskRunStatus.CANCELLED) {
            runCatching { messageRepository.appendSystemNotice(conversationId, "scheduled_cancelled", summary) }
            runCatching { conversationRepository.updateStatus(conversationId, AiChatConversationStatus.DONE) }
        } else {
            runCatching { messageRepository.appendSystemNotice(conversationId, "scheduled_failed", summary) }
            runCatching { conversationRepository.updateStatus(conversationId, AiChatConversationStatus.FAILED) }
        }
    }

    private companion object {
        /** 会话标题长度上限。 */
        const val MAX_TITLE_CHARS = 60
        /** 专属频道带入模型的历史消息条数上限。 */
        const val DEDICATED_HISTORY_LIMIT = 30
        /** 归档时间标记格式。 */
        val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())
    }
}
