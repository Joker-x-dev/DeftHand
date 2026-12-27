package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.CompositionLocalContext
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiChatRole
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.model.AiRunSummary
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.model.AiToolTraceFormatter
import com.joker.defthand.feature.ai.api.model.AiMessage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot

/**
 * 气泡工具详情到过程弹层的适配。
 *
 * 思考过程已经内嵌在气泡里，不再进入弹层；本适配层只把工具活动转换成过程消息，
 * 沿用旧的过程消息与运行汇总模型，不改变弹层的交互与视觉。
 *
 * @author Joker.X
 */
internal object AiChatProcessAdapter {

    /**
     * 打开助手气泡的工具详情。
     *
     * 没有工具记录时不打开弹层。
     *
     * @param pageContext 消息页组合环境
     * @param entry 助手消息
     * @param resolveImage 相对路径到文件的解析器
     * @param onPreviewImage 查看大图回调
     * @author Joker.X
     */
    fun show(
        pageContext: CompositionLocalContext,
        entry: AiChatEntry.Assistant,
        resolveImage: (String?) -> java.io.File? = { null },
        onPreviewImage: (java.io.File) -> Unit = {},
    ) {
        val messages = entry.toProcessMessages()
        if (messages.isEmpty()) return
        AiProcessSheet.show(
            pageContext = pageContext,
            messages = messages,
            run = AiRunSnapshot(
                summary = entry.toRunSummary(),
                outcome = entry.toRunOutcome(),
            ),
            resolveImage = resolveImage,
            onPreviewImage = onPreviewImage,
        )
    }

    /**
     * 转换为过程消息。
     *
     * @return 工具步骤消息，按发生顺序排列
     * @author Joker.X
     */
    private fun AiChatEntry.Assistant.toProcessMessages(): List<AiMessage> = buildList {
        tools.forEachIndexed { index, activity ->
            val subagent = subagentSnapshotOf(activity)
            if (subagent != null) {
                // 子智能体以状态与汇报摘要进入过程弹层，原始事件载荷不直接展示给用户。
                add(
                    AiMessage(
                        id = activity.key,
                        conversationId = PREVIEW_CONVERSATION_ID,
                        seq = size + 1,
                        role = AiChatRole.ASSISTANT,
                        kind = AiChatKind.STEP,
                        content = subagent.description,
                        action = "子智能体 · " + subagent.subagentType,
                        toolName = activity.toolName,
                        result = subagent.error ?: subagent.output.ifBlank { subagent.currentAction },
                        success = when (subagent.status) {
                            SubagentActivitySnapshot.STATUS_COMPLETED -> true
                            SubagentActivitySnapshot.STATUS_FAILED,
                            SubagentActivitySnapshot.STATUS_CANCELLED,
                            -> false

                            else -> null
                        },
                        stepIndex = index + 1,
                        actionMs = activity.elapsedMs,
                    ),
                )
                return@forEachIndexed
            }
            add(
                AiMessage(
                    id = activity.key,
                    conversationId = PREVIEW_CONVERSATION_ID,
                    seq = size + 1,
                    role = AiChatRole.ASSISTANT,
                    kind = AiChatKind.STEP,
                    content = activity.argsPreview,
                    action = AiToolTraceFormatter.actionLabel(activity.toolName, activity.argsPreview),
                    toolName = activity.toolName,
                    result = activity.rawResult.ifBlank { activity.summary },
                    success = activity.success,
                    stepIndex = index + 1,
                    imagePath = activity.imagePath,
                    actionMs = activity.elapsedMs,
                ),
            )
        }
    }

    /**
     * 读取助手消息的运行汇总。
     *
     * @param entry 助手消息
     * @return 运行汇总
     * @author Joker.X
     */
    internal fun summaryOf(entry: AiChatEntry.Assistant): AiRunSummary = entry.toRunSummary()

    /**
     * 转换为过程弹层的运行汇总。
     *
     * @return 运行汇总
     * @author Joker.X
     */
    private fun AiChatEntry.Assistant.toRunSummary(): AiRunSummary {
        val summary = toolSummary
        val totalMs = (summary?.modelMs ?: 0L) + (summary?.toolMs ?: 0L)
        return AiRunSummary(
            totalMs = totalMs,
            modelMs = summary?.modelMs ?: 0L,
            actionMs = summary?.toolMs ?: 0L,
            stepCount = tools.size,
            actionCalls = tools.count { activity ->
                activity.state == AiToolState.SUCCEEDED || activity.state == AiToolState.FAILED
            },
            inputTokens = summary?.inputTokens ?: 0,
            outputTokens = summary?.outputTokens ?: 0,
            reasoningTokens = summary?.reasoningTokens ?: 0,
            cachedTokens = summary?.cachedTokens ?: 0,
        )
    }

    /**
     * 转换为过程弹层的结局。
     *
     * @return 成功或失败，运行未结束时为 null
     * @author Joker.X
     */
    private fun AiChatEntry.Assistant.toRunOutcome(): AiRunOutcome? {
        // 只有思考没有工具时不展示运行汇总，避免出现 0 步的汇总卡片。
        if (tools.isEmpty()) return null
        return when (status.phase) {
            AiAssistantPhase.COMPLETED -> AiRunOutcome.SUCCESS
            AiAssistantPhase.FAILED,
            AiAssistantPhase.CANCELLED,
            -> AiRunOutcome.FAILURE

            else -> null
        }
    }

    /** 适配层消息所属会话标识，不参与持久化。 */
    private const val PREVIEW_CONVERSATION_ID = "chat-process-detail"
}
