package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage

/**
 * AI 消息表。
 *
 * 表结构以 Eta 的 `conversation_messages` 表为基准：一行对应会话里的一条可渲染消息，
 * 由 [type] 区分用户输入、助手正文、思考、工具活动、工具汇总与系统提示；工具调用链通过
 * [toolCallId] 与 [toolCallsJson] 关联，Token 与耗时按行列保存，供历史会话回看统计。
 *
 * 同时承载新版 [com.joker.defthand.feature.ai.api.model.agent.ConversationMessage] 的协议字段
 * （正文、多模态 JSON、思考、工具调用协调信息、上下文压缩摘要标记），历史消息既可用于界面还原，
 * 也可用于上下文恢复。列名沿用本项目的驼峰命名约定。
 *
 * 消息顺序由 [sortIndex] 保证：同一会话内唯一且从 0 递增，续写、回退与历史加载都按该列排序。
 *
 * @param id 消息标识（UUID）
 * @param conversationId 所属会话标识，会话删除时级联删除
 * @param sortIndex 会话内顺序号，从 0 开始连续递增
 * @param type 消息类型，取值见 [AiMessageTypes]
 * @param content 文本框正文；工具消息存放可展示命令
 * @param reasoningContent 模型思考正文
 * @param contentJson 多模态内容 JSON，非空时优先于 [content]
 * @param toolCallId 工具结果关联的调用标识
 * @param toolCallsJson 模型发起的工具调用列表 JSON
 * @param contextSummary 是否为上下文压缩摘要消息
 * @param compactedUserTurns 该摘要覆盖的用户轮数
 * @param summaryThroughUserTurn 摘要覆盖到的用户轮次序号
 * @param compactionArchiveId 压缩归档标识，空字符串表示无归档
 * @param status 消息状态，取值见 [AiMessageStatuses]
 * @param isEdited 用户是否编辑过该条消息
 * @param imagesJson 附件图片 JSON 数组
 * @param imagePath 步骤截图相对路径，非截图消息为 null
 * @param imageCount 结果附带图片数量
 * @param toolName 工具名，仅工具消息使用
 * @param toolStatus 工具执行状态，仅工具消息使用
 * @param argumentsSummary 工具参数摘要，仅工具消息使用
 * @param resultSummary 工具结果摘要或系统提示正文
 * @param toolsJson 工具汇总列表 JSON，仅工具汇总消息使用
 * @param contextTokens 上下文占用 Token 数，未上报为 null
 * @param inputTokens 输入 Token 数，未上报为 null
 * @param outputTokens 输出 Token 数，未上报为 null
 * @param reasoningTokens 思考 Token 数，未上报为 null
 * @param cachedTokens 命中缓存的输入 Token 数，未上报为 null
 * @param cacheWriteTokens 写入缓存的 Token 数，未上报为 null
 * @param stepCount 该条消息覆盖的步骤数，未上报为 null
 * @param llmMs 模型耗时，未上报为 null
 * @param toolMs 工具耗时，未上报为 null
 * @param ttftMs 首字延迟，未上报为 null
 * @param ttftSteps 首字延迟采样次数，未上报为 null
 * @param decodeMs 解码耗时，未上报为 null
 * @param decodeTokens 解码 Token 数，未上报为 null
 * @param elapsedSeconds 思考耗时秒数，未上报为 null
 * @param createdAt 创建时间戳
 * @author Joker.X
 */
@Entity(
    tableName = "ai_messages",
    foreignKeys = [
        ForeignKey(
            entity = AiConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("conversationId"),
        Index(value = ["conversationId", "sortIndex"], unique = true),
    ],
)
data class AiMessageEntity(
    @PrimaryKey
    val id: String,
    val conversationId: String,
    val sortIndex: Int,
    val type: String,
    val content: String = "",
    val reasoningContent: String = "",
    val contentJson: String = "",
    val toolCallId: String? = null,
    val toolCallsJson: String = "",
    val contextSummary: Boolean = false,
    val compactedUserTurns: Int = 0,
    val summaryThroughUserTurn: Int = 0,
    val compactionArchiveId: String = "",
    val status: String = AiMessageStatuses.DONE,
    val isEdited: Boolean = false,
    val imagesJson: String = "[]",
    val imagePath: String? = null,
    val imageCount: Int = 0,
    val toolName: String? = null,
    val toolStatus: String? = null,
    val argumentsSummary: String? = null,
    val resultSummary: String? = null,
    val toolsJson: String = "[]",
    val contextTokens: Int? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val reasoningTokens: Int? = null,
    val cachedTokens: Int? = null,
    val cacheWriteTokens: Int? = null,
    val stepCount: Int? = null,
    val llmMs: Long? = null,
    val toolMs: Long? = null,
    val ttftMs: Long? = null,
    val ttftSteps: Int? = null,
    val decodeMs: Long? = null,
    val decodeTokens: Int? = null,
    val elapsedSeconds: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * 消息类型取值。
 *
 * 与 Eta 的 `conversation_messages.type` 使用同一套字面量，便于两侧表结构与渲染逻辑对齐；
 * 角色由类型推导（见 [roleOf]），不单独建列，避免两套字段不同步。
 *
 * @author Joker.X
 */
object AiMessageTypes {

    /** 用户输入。 */
    const val USER = "user"

    /** 助手正文。 */
    const val ASSISTANT = "assistant"

    /** 模型思考。 */
    const val THINKING = "thinking"

    /** 工具活动。 */
    const val TOOL = "tool"

    /** 工具汇总。 */
    const val TOOL_SUMMARY = "tool_summary"

    /** 系统提示或运行失败说明。 */
    const val SYSTEM_NOTICE = "system_notice"

    /**
     * 按消息类型推导模型协议角色。
     *
     * @param type 消息类型
     * @return 角色取值，见 `AgentMessageRoles`
     * @author Joker.X
     */
    fun roleOf(type: String): String = when (type) {
        USER -> "user"
        TOOL -> "tool"
        SYSTEM_NOTICE -> "system"
        else -> "assistant"
    }

    /**
     * 按模型协议角色推导界面消息类型。
     *
     * @param role 角色取值，见 `AgentMessageRoles`
     * @return 消息类型
     * @author Joker.X
     */
    fun typeOf(role: String): String = when (role) {
        "user" -> USER
        "tool" -> TOOL
        "system" -> SYSTEM_NOTICE
        else -> ASSISTANT
    }
}

/**
 * 消息状态取值。
 *
 * @author Joker.X
 */
object AiMessageStatuses {

    /** 输出结束。 */
    const val DONE = "done"

    /** 仍在流式输出。 */
    const val STREAMING = "streaming"

    /** 输出失败或被中断。 */
    const val FAILED = "failed"
}
