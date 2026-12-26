/**
 * AI 多对话领域模型。
 *
 * 会话与消息的纯 Kotlin 表示，与数据库实体分离：上层只依赖这里的类型，
 * 实体到模型的转换集中在 `AiChatMappers`。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.ai.api.model

/**
 * 消息角色。
 *
 * @param value 持久化数值
 * @author Joker.X
 */
enum class AiChatRole(val value: Int) {
    /** 用户发出的内容。 */
    USER(0),

    /** 助手产生的内容。 */
    ASSISTANT(1),

    /** 系统提示或分隔。 */
    SYSTEM(2);

    companion object {
        /**
         * 按持久化数值查找角色。
         *
         * @param value 持久化数值
         * @return 匹配角色，未匹配时返回 [SYSTEM]
         * @author Joker.X
         */
        fun findByValue(value: Int): AiChatRole = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

/**
 * 消息种类，决定气泡的渲染方式。
 *
 * @param value 持久化数值
 * @author Joker.X
 */
enum class AiChatKind(val value: Int) {
    /** 用户文本。 */
    USER_TEXT(0),

    /** 助手正文，支持流式与 Markdown。 */
    ASSISTANT_TEXT(1),

    /** 模型思考过程，默认折叠。 */
    THINKING(2),

    /** 执行计划卡片。 */
    PLAN(3),

    /** 单个执行步骤。 */
    STEP(4),

    /** 截图。 */
    IMAGE(5),

    /** 错误提示。 */
    ERROR(6),

    /** 居中系统提示。 */
    SYSTEM(7);

    companion object {
        /**
         * 按持久化数值查找种类。
         *
         * @param value 持久化数值
         * @return 匹配种类，未匹配时返回 [SYSTEM]
         * @author Joker.X
         */
        fun findByValue(value: Int): AiChatKind = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

/**
 * 消息状态。
 *
 * @param value 持久化数值
 * @author Joker.X
 */
enum class AiChatMessageStatus(val value: Int) {
    /** 已完成。 */
    DONE(0),

    /** 正在流式输出。 */
    STREAMING(1),

    /** 失败或中断。 */
    FAILED(2);

    companion object {
        /**
         * 按持久化数值查找状态。
         *
         * @param value 持久化数值
         * @return 匹配状态，未匹配时返回 [DONE]
         * @author Joker.X
         */
        fun findByValue(value: Int): AiChatMessageStatus = entries.firstOrNull { it.value == value } ?: DONE
    }
}

/**
 * 会话状态。
 *
 * @param value 持久化数值
 * @author Joker.X
 */
enum class AiChatConversationStatus(val value: Int) {
    /** 空闲。 */
    IDLE(0),

    /** 有任务正在执行。 */
    RUNNING(1),

    /** 上一轮已完成。 */
    DONE(2),

    /** 上一轮失败。 */
    FAILED(3);

    companion object {
        /**
         * 按持久化数值查找状态。
         *
         * @param value 持久化数值
         * @return 匹配状态，未匹配时返回 [IDLE]
         * @author Joker.X
         */
        fun findByValue(value: Int): AiChatConversationStatus = entries.firstOrNull { it.value == value } ?: IDLE
    }
}

/**
 * 会话摘要。
 *
 * @param id 会话标识
 * @param title 标题，用户可修改
 * @param createdAt 创建时间
 * @param updatedAt 最后更新时间
 * @param pinnedAt 置顶时间，未置顶为 null
 * @param parentConversationId 分支来源会话标识，普通会话为 null
 * @param status 会话状态
 * @param preview 最后一条消息摘要
 * @param messageCount 消息条数
 * @author Joker.X
 */
data class AiConversation(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long? = null,
    val parentConversationId: String? = null,
    val status: AiChatConversationStatus = AiChatConversationStatus.IDLE,
    val preview: String = "",
    val messageCount: Int = 0,
)

/**
 * 一条消息。
 *
 * @param id 消息标识
 * @param conversationId 所属会话标识
 * @param seq 会话内序号，用于稳定排序
 * @param role 角色
 * @param kind 种类
 * @param content 正文
 * @param reasoning 思考过程
 * @param status 消息状态
 * @param createdAt 创建时间
 * @param stepIndex 步骤序号，仅步骤消息使用
 * @param action 动作描述，仅步骤消息使用
 * @param result 执行结果，仅步骤消息使用
 * @param success 是否成功，仅步骤消息使用
 * @param imagePath 截图相对路径，仅图片与步骤消息使用
 * @param tokenCount 该条消息消耗的输出 token
 * @param durationMs 该条消息的耗时
 * @author Joker.X
 */
data class AiMessage(
    val id: String,
    val conversationId: String,
    val seq: Int,
    val role: AiChatRole,
    val kind: AiChatKind,
    val content: String = "",
    val reasoning: String? = null,
    val status: AiChatMessageStatus = AiChatMessageStatus.DONE,
    val createdAt: Long = System.currentTimeMillis(),
    val stepIndex: Int? = null,
    val action: String? = null,
    /** 原始工具名，过程弹层据此选择图标与中文化格式化。 */
    val toolName: String? = null,
    val result: String? = null,
    val success: Boolean? = null,
    val imagePath: String? = null,
    val tokenCount: Int = 0,
    val durationMs: Long = 0L,
    /** 本步模型思考耗时；非步骤消息为 0。 */
    val modelMs: Long = 0L,
    /** 本步动作执行耗时；非步骤消息为 0。 */
    val actionMs: Long = 0L,
    /** 本步模型调用的输入 Token；未上报时为 0。 */
    val inputTokens: Int = 0,
    /** 本步模型调用的输出 Token；未上报时为 0。 */
    val outputTokens: Int = 0,
    /** 本步命中缓存的输入 Token；未上报时为 0。 */
    val cachedTokens: Int = 0,
    /** 子代理或嵌套步骤的层级；顶层为 0，界面按层级缩进。 */
    val depth: Int = 0,
)
