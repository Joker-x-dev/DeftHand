package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse

/**
 * 建立新一次运行的起始快照。
 *
 * 事件流不携带用户请求正文，用户请求由启动入口写入。其余字段全部重置，连续运行的快照互不继承。
 *
 * @param prompt 用户请求正文
 * @param isCompactRun 是否为纯压缩运行
 * @param userImages 本轮用户消息展示用的图片 data URL
 * @return 起始快照
 * @author Joker.X
 */
internal fun AgentRunSnapshot.launching(
    prompt: String,
    isCompactRun: Boolean = false,
    userImages: List<String> = emptyList(),
): AgentRunSnapshot = AgentRunSnapshot(
    phase = AgentRunPhase.RUNNING,
    isCompactRun = isCompactRun,
    userImages = userImages,
    messages = if (prompt.isBlank()) emptyList() else listOf(AgentRunMessage.User(prompt)),
)

/**
 * 标记运行已暂停。
 *
 * @return 暂停后的快照，非活动阶段返回当前实例
 * @author Joker.X
 */
internal fun AgentRunSnapshot.paused(): AgentRunSnapshot =
    if (phase == AgentRunPhase.RUNNING || phase == AgentRunPhase.AWAITING_APPROVAL) {
        copy(phase = AgentRunPhase.PAUSED)
    } else {
        this
    }

/**
 * 标记运行已恢复。
 *
 * @return 恢复后的快照，非暂停阶段返回当前实例
 * @author Joker.X
 */
internal fun AgentRunSnapshot.resumed(): AgentRunSnapshot =
    if (phase == AgentRunPhase.PAUSED) copy(phase = AgentRunPhase.RUNNING) else this

/**
 * 清除已回传决策的审批请求。
 *
 * 审批决策由协调器回传，事件流不再产生对应事件，因此在回传时同步移除请求；
 * 工具开始与结束事件同样会清除同标识的请求，构成双重保险。
 *
 * @param toolCallId 工具调用标识
 * @return 清除后的快照，未找到对应请求时返回当前实例
 * @author Joker.X
 */
internal fun AgentRunSnapshot.approvalResolved(toolCallId: String): AgentRunSnapshot {
    val remaining = pendingApprovals.filterNot { approval -> approval.toolCallId == toolCallId }
    if (remaining.size == pendingApprovals.size) return this
    return copy(
        pendingApprovals = remaining,
        phase = if (remaining.isEmpty() && phase == AgentRunPhase.AWAITING_APPROVAL) {
            AgentRunPhase.RUNNING
        } else {
            phase
        },
    )
}

/**
 * 标记运行已被取消。
 *
 * @return 取消后的快照，终态阶段返回当前实例
 * @author Joker.X
 */
internal fun AgentRunSnapshot.cancelled(): AgentRunSnapshot {
    if (phase.isTerminal) return this
    return copy(
        phase = AgentRunPhase.CANCELLED,
        runningTools = emptyList(),
        pendingApprovals = emptyList(),
        retry = null,
        messages = messages.settled(),
    )
}

/**
 * 写入运行结束时的最终正文。
 *
 * 以 [com.joker.defthand.feature.ai.api.model.agent.ModelResponse.Text] 的正文覆盖当前轮次的助手消息，
 * 使协议不流式下发正文时快照仍能展示完整回答。
 *
 * @param content 最终正文
 * @return 写入后的快照，正文为空或已取消时返回当前实例
 * @author Joker.X
 */
internal fun AgentRunSnapshot.completed(content: String): AgentRunSnapshot {
    if (phase == AgentRunPhase.CANCELLED || content.isBlank()) return this
    return upsertAssistant(round) { message -> message.copy(text = content, streaming = false) }
}

/**
 * 更新当前轮次已存在的助手消息。
 *
 * 仅工具调用的轮次没有正文与思考输出，不产生助手消息；轮次尚无助手消息时保持快照不变。
 *
 * @param round 轮次序号
 * @param transform 消息变换
 * @return 更新后的快照
 * @author Joker.X
 */
internal fun AgentRunSnapshot.updateAssistant(
    round: Int,
    transform: (AgentRunMessage.Assistant) -> AgentRunMessage.Assistant,
): AgentRunSnapshot {
    val index = messages.indexOfLast { message ->
        message is AgentRunMessage.Assistant && message.round == round
    }
    if (index < 0) return this
    return copy(
        messages = messages.toMutableList().also { list ->
            list[index] = transform(list[index] as AgentRunMessage.Assistant)
        },
        phase = phase.continueRunning(),
    )
}

/**
 * 写入当前轮次的助手消息。
 *
 * 同一轮次的正文与思考写入同一条消息；轮次尚无助手消息时追加新消息。
 *
 * @param round 轮次序号
 * @param transform 消息变换
 * @return 写入后的快照
 * @author Joker.X
 */
internal fun AgentRunSnapshot.upsertAssistant(
    round: Int,
    transform: (AgentRunMessage.Assistant) -> AgentRunMessage.Assistant,
): AgentRunSnapshot {
    val index = messages.indexOfLast { message ->
        message is AgentRunMessage.Assistant && message.round == round
    }
    val updated = if (index < 0) {
        messages + transform(
            AgentRunMessage.Assistant(round = round, text = "", thinking = "", streaming = true),
        )
    } else {
        messages.toMutableList().also { list ->
            list[index] = transform(list[index] as AgentRunMessage.Assistant)
        }
    }
    return copy(messages = updated, phase = phase.continueRunning())
}

/**
 * 清除全部流式标记。
 *
 * @return 已结束输出的消息序列
 * @author Joker.X
 */
internal fun List<AgentRunMessage>.settled(): List<AgentRunMessage> = map { message ->
    if (message is AgentRunMessage.Assistant && message.streaming) {
        message.copy(
            streaming = false,
            thinkingBlocks = message.thinkingBlocks.map { block -> block.copy(streaming = false) },
        )
    } else {
        message
    }
}

/**
 * 计算事件发生后的运行阶段。
 *
 * 暂停阶段由显式恢复解除，事件不会把暂停改回运行中；终态阶段保持原值。
 *
 * @return 事件发生后的阶段
 * @author Joker.X
 */
internal fun AgentRunPhase.continueRunning(): AgentRunPhase = when (this) {
    AgentRunPhase.PAUSED,
    AgentRunPhase.COMPLETED,
    AgentRunPhase.FAILED,
    AgentRunPhase.CANCELLED,
    -> this

    AgentRunPhase.IDLE,
    AgentRunPhase.RUNNING,
    AgentRunPhase.AWAITING_APPROVAL,
    -> AgentRunPhase.RUNNING
}
