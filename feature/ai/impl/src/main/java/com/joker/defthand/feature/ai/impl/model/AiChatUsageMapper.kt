package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage

/**
 * 运行用量与历史统计的映射。
 *
 * 写入方向把一次运行的累计用量挂到最后一条助手正文行，读取方向按该行还原统计；
 * 字段缺失时保持 null 或 0，由界面决定是否隐藏对应统计入口。
 *
 * @author Joker.X
 */
internal object AiChatUsageMapper {

    /**
     * 把本次运行的累计用量挂到最后一条助手正文行，历史回看时按该行还原统计。
     *
     * @param rows 消息行
     * @param usage 运行用量
     * @return 附加用量后的消息行
     * @author Joker.X
     */
    fun apply(rows: List<AiMessageEntity>, usage: AgentRunUsage): List<AiMessageEntity> {
        if (rows.isEmpty()) return rows
        // 每轮独立用量已随助手行落库时不再覆写，避免把整次运行的累计值压到最后一轮。
        if (rows.any { row -> row.type == AiMessageTypes.ASSISTANT && row.hasUsageColumns() }) return rows
        val index = rows.indexOfLast { row -> row.type == AiMessageTypes.ASSISTANT }
        if (index < 0) return rows
        return rows.toMutableList().also { list ->
            list[index] = list[index].copy(
                contextTokens = usage.contextTokens,
                inputTokens = usage.inputTokens.toPersistedToken(),
                outputTokens = usage.outputTokens.toPersistedToken(),
                reasoningTokens = usage.reasoningTokens.toPersistedToken(),
                cachedTokens = usage.cachedTokens.toPersistedToken(),
                cacheWriteTokens = usage.cacheWriteTokens.toPersistedToken(),
                llmMs = usage.llmMs.takeIf { value -> value > 0L },
                toolMs = usage.toolMs.takeIf { value -> value > 0L },
                ttftMs = usage.ttftMs.takeIf { value -> value > 0L },
                ttftSteps = usage.ttftSteps.takeIf { value -> value > 0 },
                decodeMs = usage.decodeMs.takeIf { value -> value > 0L },
                decodeTokens = usage.decodeTokens.toPersistedToken(),
            )
        }
    }

    /**
     * 把历史行的 Token 与耗时列还原为界面统计。
     *
     * @param row 消息行
     * @return 可展示的统计，整行都没有用量数据时为 null
     * @author Joker.X
     */
    fun toRunStats(row: AiMessageEntity): AiRunStats? {
        val stats = AiRunStats(
            llmMs = row.llmMs ?: 0L,
            toolMs = row.toolMs ?: 0L,
            ttftMs = row.ttftMs,
            ttftSteps = row.ttftSteps,
            decodeMs = row.decodeMs,
            decodeTokens = row.decodeTokens,
            inputTokens = (row.inputTokens ?: 0).toLong(),
            outputTokens = (row.outputTokens ?: 0).toLong(),
            reasoningTokens = (row.reasoningTokens ?: 0).toLong(),
            cachedTokens = (row.cachedTokens ?: 0).toLong(),
            cacheWriteTokens = (row.cacheWriteTokens ?: 0).toLong(),
            contextTokens = row.contextTokens,
            requestCount = if (row.inputTokens != null || row.outputTokens != null) 1 else 0,
        )
        return stats.takeIf { value -> value.hasAny }
    }

    /**
     * 判断消息行是否已带用量列。
     *
     * @return 任意用量列为非空时为 true
     * @author Joker.X
     */
    private fun AiMessageEntity.hasUsageColumns(): Boolean =
        contextTokens != null || inputTokens != null || outputTokens != null ||
            reasoningTokens != null || cachedTokens != null || cacheWriteTokens != null ||
            llmMs != null || toolMs != null || ttftMs != null || decodeMs != null
}
