package com.joker.defthand.feature.ai.api.database.entity

import androidx.room.Entity

/**
 * 子智能体会话持久化实体。
 *
 * 以会话作用域与子智能体标识作为联合主键：同一会话内同名实例只有一条记录，续接时覆盖更新，
 * 不同会话互不可见。记录保存续接所需的完整历史转写、未折叠步骤、最终汇报与用量，
 * 空闲期历史只驻留在数据库，不占用进程内存。
 *
 * @param sessionScopeKey 会话作用域键，与父运行的浏览器会话键一致
 * @param subagentId 子智能体标识，在作用域内唯一
 * @param conversationId 所属对话标识，可为空
 * @param parentToolCallId 最近一次派发的父工具调用标识
 * @param description 最近一次任务标题
 * @param prompt 最近一次派发指令
 * @param readonlyMode 是否处于只读沙箱
 * @param forkedContext 是否继承父已完成历史
 * @param modelId 实际使用的模型标识
 * @param modelDisplayName 实际使用的模型展示名
 * @param status 最近一次运行状态
 * @param stopReason 最近一次结束原因
 * @param transcriptJson 续接用的历史转写 JSON
 * @param stepsJson 完整步骤列表 JSON
 * @param outputText 最终汇报或部分输出
 * @param errorText 失败或停止说明
 * @param usageJson 累计用量 JSON
 * @param totalToolSteps 累计工具调用次数
 * @param hasSensitiveReads 历史中是否包含敏感读取结果
 * @param createdAt 首次创建时间戳
 * @param updatedAt 最近结算时间戳
 */
@Entity(
    tableName = "subagent_sessions",
    primaryKeys = ["sessionScopeKey", "subagentId"],
)
data class SubagentSessionEntity(
    val sessionScopeKey: String,
    val subagentId: String,
    val conversationId: String? = null,
    val parentToolCallId: String = "",
    val description: String = "",
    val prompt: String = "",
    val readonlyMode: Boolean = false,
    val forkedContext: Boolean = false,
    val modelId: String = "",
    val modelDisplayName: String = "",
    val status: String = "",
    val stopReason: String = "",
    val transcriptJson: String = "",
    val stepsJson: String = "",
    val outputText: String = "",
    val errorText: String? = null,
    val usageJson: String = "",
    val totalToolSteps: Int = 0,
    val hasSensitiveReads: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
