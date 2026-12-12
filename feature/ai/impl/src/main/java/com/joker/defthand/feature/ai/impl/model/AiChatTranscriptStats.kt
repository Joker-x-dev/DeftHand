package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity

/**
 * 重建工具汇总。
 *
 * @param key 汇总稳定键
 * @param tools 工具活动
 * @param stats 运行统计，无用量时为 null
 * @return 工具汇总
 * @author Joker.X
 */
internal fun buildToolSummary(
    key: String,
    tools: List<AiToolActivity>,
    stats: AiRunStats?,
): AiToolSummary = AiToolSummary(
    key = key,
    total = tools.size,
    succeeded = tools.count { tool -> tool.state == AiToolState.SUCCEEDED },
    failed = tools.count { tool -> tool.state == AiToolState.FAILED },
    running = 0,
    waitingApproval = 0,
    inputTokens = stats?.inputTokens?.toInt() ?: 0,
    outputTokens = stats?.outputTokens?.toInt() ?: 0,
    reasoningTokens = stats?.reasoningTokens?.toInt() ?: 0,
    cachedTokens = stats?.cachedTokens?.toInt() ?: 0,
    modelMs = stats?.llmMs ?: 0L,
    toolMs = stats?.toolMs ?: 0L,
)

/**
 * 拼接正文片段。
 *
 * @param target 目标缓冲
 * @param segment 新片段
 * @author Joker.X
 */
internal fun appendSegment(target: StringBuilder, segment: String): Boolean {
    if (segment.isBlank()) return false
    if (target.isNotEmpty()) target.append("\n\n")
    target.append(segment)
    return true
}

/**
 * 累计 Token 转持久化列。
 *
 * @return 大于 0 的 Int 值，否则为 null
 * @author Joker.X
 */
internal fun Long.toPersistedToken(): Int? =
    takeIf { value -> value > 0L }
        ?.coerceAtMost(Int.MAX_VALUE.toLong())
        ?.toInt()

/**
 * 单次 Token 数转持久化列。
 *
 * @return 大于 0 的 Int 值，否则为 null
 * @author Joker.X
 */
internal fun Int.toPersistedToken(): Int? = takeIf { value -> value > 0 }

/**
 * 生成行标识。
 *
 * @param conversationId 会话标识
 * @param sortIndex 顺序号
 * @return 行标识
 * @author Joker.X
 */
internal fun rowId(conversationId: String, sortIndex: Int): String =
    conversationId + "#" + sortIndex
