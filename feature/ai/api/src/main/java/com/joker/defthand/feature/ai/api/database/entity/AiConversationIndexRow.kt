package com.joker.defthand.feature.ai.api.database.entity

/**
 * 会话列表查询投影。
 *
 * 会话侧栏只读取标题、时间、预览与消息条数，不读取消息正文。预览与条数由查询按最后一条消息
 * 实时计算（与 Eta 的 `ConversationIndexRow` 同一口径），会话表因此不需要冗余列。
 *
 * @param id 会话标识
 * @param title 标题
 * @param createdAt 创建时间戳
 * @param updatedAt 最后更新时间戳
 * @param pinnedAt 置顶时间戳，未置顶为 null
 * @param parentConversationId 分支来源会话标识，普通会话为 null
 * @param status 最近一次运行状态
 * @param messageCount 消息条数
 * @param preview 最后一条消息的预览文本，无消息时为 null
 * @author Joker.X
 */
data class AiConversationIndexRow(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long?,
    val status: Int,
    val messageCount: Int,
    val preview: String?,
    val parentConversationId: String? = null,
)
