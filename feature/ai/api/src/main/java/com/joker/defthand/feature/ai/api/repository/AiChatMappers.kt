/**
 * 会话与消息的持久化形状转换。
 *
 * 数据库实体与查询投影是持久化形状，领域模型是上层使用形状；两者的转换集中在本文件，
 * 其余位置不直接接触实体字段。消息的界面模型由 impl 层按实体的显示字段还原。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import com.joker.defthand.feature.ai.api.model.AiConversation
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage

/** 会话列表预览的最大长度。 */
internal const val CONVERSATION_PREVIEW_LENGTH = 60

/**
 * 会话列表投影转领域模型。
 *
 * 预览与消息条数由投影查询按最后一条消息实时得出；预览压缩为单行并截断，
 * 避免长文本把列表项撑开。
 *
 * @return 会话模型
 * @author Joker.X
 */
internal fun AiConversationIndexRow.toModel(): AiConversation = AiConversation(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinnedAt = pinnedAt,
    parentConversationId = parentConversationId,
    status = AiChatConversationStatus.findByValue(status),
    preview = preview.orEmpty().replace('\n', ' ').trim().take(CONVERSATION_PREVIEW_LENGTH),
    messageCount = messageCount,
)

/**
 * 会话实体转领域模型。
 *
 * 实体不含预览与条数，仅在列表投影不可用时作为兜底，此时预览为空、条数按 0 处理。
 *
 * @return 会话模型
 * @author Joker.X
 */
internal fun AiConversationEntity.toModel(): AiConversation = AiConversation(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinnedAt = pinnedAt,
    parentConversationId = parentConversationId,
    status = AiChatConversationStatus.findByValue(status),
)

/**
 * 消息实体转新版对话消息模型。
 *
 * 角色由消息类型推导（见 [AiMessageTypes.roleOf]），协议字段与实体列一一对应，
 * 供上下文恢复等按模型消费的场景使用。
 *
 * @return 对话消息模型
 * @author Joker.X
 */
fun AiMessageEntity.toConversationMessage(): ConversationMessage = ConversationMessage(
    role = AiMessageTypes.roleOf(type),
    content = content,
    contentJson = contentJson,
    toolCallId = toolCallId.orEmpty(),
    reasoningContent = reasoningContent,
    toolCallsJson = toolCallsJson,
    contextSummary = contextSummary,
    compactedUserTurns = compactedUserTurns,
    summaryThroughUserTurn = summaryThroughUserTurn,
    messageId = id,
    compactionArchiveId = compactionArchiveId,
)
