package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * AI 会话表。
 *
 * 表结构以 Eta 的 `conversations` 表为基准：会话只保存元信息，消息正文存于
 * [AiMessageEntity]；列表预览与消息条数在查询时按最后一条消息实时计算，不再冗余存储，
 * 避免预览字段与消息表不同步。列名沿用本项目的驼峰命名约定。
 *
 * 与 Eta 的差异：Eta 的角色扮演、修订版本、上下文历史与思考开关列在本项目不适用
 * （角色系统已取消、上下文按消息持久化、思考强度由全局模型配置决定），因此不建列。
 *
 * @param id 会话标识（UUID）
 * @param title 标题，用户可修改，未修改时由首条用户消息截断生成
 * @param createdAt 创建时间戳
 * @param updatedAt 最后更新时间戳，会话列表按该列倒序
 * @param pinnedAt 置顶时间戳，未置顶为 null；比 Eta 的布尔标记多保留置顶顺序
 * @param parentConversationId 分支来源会话标识，普通会话为 null
 * @param status 最近一次运行状态：0 空闲 / 1 运行中 / 2 已完成 / 3 失败
 * @author Joker.X
 */
@Entity(tableName = "ai_conversations")
data class AiConversationEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long? = null,
    val parentConversationId: String? = null,
    val status: Int = 0,
)
