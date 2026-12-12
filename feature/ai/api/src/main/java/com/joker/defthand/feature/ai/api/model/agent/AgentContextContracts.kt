package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable

/**
 * 上下文会话契约。
 *
 * [AgentContextSnapshot] 是可替换模型上下文的持久快照，运行 transcript 始终追加；
 * [AgentContextCompactionOutcome] 是一次上下文压缩的完整结果，携带归档标识以支持按需恢复
 * 压缩前的原文。两者与 Eta 的 `AgentContextSnapshot` 与 `AgentContextCompactor.CompactionOutcome`
 * 字段一致。
 *
 * 快照中的摘要正文只存在于 [messages] 的上下文摘要消息中，不进入事件流；快照版本用于拒绝
 * 结构不兼容的历史数据。
 *
 * @param version 快照结构版本
 * @param operationId 运行操作标识
 * @param messages 持久会话消息
 * @param coveredUserTurns 快照中已被摘要覆盖的用户轮数
 * @param consumedUserTurns 已消费的用户轮数
 * @param consumedSupplementCount 已消费的补充指令数量
 * @param consumedTranscriptMessages 已消费的 transcript 消息数量，未知时为 null
 * @author Joker.X
 */
@Serializable
data class AgentContextSnapshot(
    val version: Int = CONTEXT_SNAPSHOT_VERSION,
    val operationId: String,
    val messages: List<ConversationMessage>,
    val coveredUserTurns: Int = 0,
    val consumedUserTurns: Int = 0,
    val consumedSupplementCount: Int = 0,
    val consumedTranscriptMessages: Int? = null,
) {

    companion object {

        /** 当前快照结构版本。 */
        const val CONTEXT_SNAPSHOT_VERSION = 1
    }
}

/**
 * 一次上下文压缩的完整结果。
 *
 * 压缩只在完整工具交换之间生成候选摘要，全部校验通过后由会话一次性提交；
 * [archiveId] 标识本次归档，供按需检索或恢复压缩前的原文。
 *
 * @param messages 压缩后的上下文消息
 * @param archiveId 压缩归档标识
 * @param coveredUserTurns 本次压缩覆盖的用户轮数
 * @param usage 摘要请求的用量
 * @param llmMs 摘要请求耗时
 * @author Joker.X
 */
data class AgentContextCompactionOutcome(
    val messages: List<ConversationMessage>,
    val archiveId: String,
    val coveredUserTurns: Int,
    val usage: AgentTokenUsage? = null,
    val llmMs: Long = 0L,
)
