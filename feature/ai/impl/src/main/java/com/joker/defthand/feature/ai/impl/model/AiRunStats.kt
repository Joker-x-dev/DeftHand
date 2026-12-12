package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable

/**
 * 一轮运行的用量统计。
 *
 * 字段直接取自 [AgentRunUsage] 与服务商上报的补充用量，不在界面层重复累加。服务商未上报的
 * 字段保持 null 或 0，统计入口据此隐藏对应行或整个入口。
 *
 * @param llmMs 模型耗时
 * @param toolMs 工具耗时
 * @param ttftMs 首字延迟合计，未上报时为 null
 * @param ttftSteps 首字延迟采样次数，未上报时为 null
 * @param decodeMs 解码耗时，未上报时为 null
 * @param decodeTokens 解码 Token 数，未上报时为 null
 * @param inputTokens 输入 Token 数
 * @param outputTokens 输出 Token 数
 * @param reasoningTokens 推理 Token 数
 * @param cachedTokens 缓存读取 Token 数
 * @param cacheWriteTokens 缓存写入 Token 数
 * @param contextTokens 最近一次上下文占用 Token 数
 * @param requestCount 用量上报次数
 * @author Joker.X
 */
@Immutable
internal data class AiRunStats(
    val llmMs: Long = 0L,
    val toolMs: Long = 0L,
    val ttftMs: Long? = null,
    val ttftSteps: Int? = null,
    val decodeMs: Long? = null,
    val decodeTokens: Int? = null,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reasoningTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val contextTokens: Int? = null,
    val requestCount: Int = 0,
) {

    /** 是否存在任何可展示的统计。 */
    val hasAny: Boolean
        get() = llmMs > 0L ||
            toolMs > 0L ||
            ttftMs != null ||
            decodeTokens != null ||
            inputTokens > 0L ||
            outputTokens > 0L ||
            reasoningTokens > 0L ||
            cachedTokens > 0L ||
            cacheWriteTokens > 0L ||
            contextTokens != null

    /** 是否存在可展示的 Token 用量。 */
    val hasTokenUsage: Boolean
        get() = inputTokens > 0L || outputTokens > 0L

    /** 是否存在耗时类性能统计。 */
    val hasPerformanceStats: Boolean
        get() = llmMs > 0L || toolMs > 0L || ttftMs != null || decodeMs != null

    /**
     * 是否存在可展示的耗时。
     *
     * 耗时来自协调器实测：模型耗时、工具耗时、首字延迟与解码耗时任一有值即可展示统计胶囊，
     * 与 Token 是否上报无关。
     */
    val hasDuration: Boolean
        get() = llmMs > 0L || toolMs > 0L || ttftMs != null || decodeMs != null

    /** 平均首字延迟，无采样时为 null。 */
    val averageTtftMs: Long?
        get() {
            val total = ttftMs ?: return null
            val steps = ttftSteps?.takeIf { it > 0 } ?: 1
            return total / steps
        }

    /** 输出速度，缺少解码用量时为 null。 */
    val tokensPerSecond: Double?
        get() {
            val milliseconds = decodeMs?.takeIf { it > 0L } ?: return null
            val tokens = decodeTokens?.takeIf { it > 0 } ?: return null
            return tokens.toDouble() / (milliseconds.toDouble() / 1_000.0)
        }
}

/**
 * 合并同一轮的两次统计。
 *
 * 已知值累加、上下文占用取最新一次；未知字段保持未知，不用 0 填补。
 *
 * @param later 后一次统计
 * @return 合并后的统计
 * @author Joker.X
 */
internal fun AiRunStats.mergedWith(later: AiRunStats): AiRunStats = AiRunStats(
    llmMs = llmMs + later.llmMs,
    toolMs = toolMs + later.toolMs,
    ttftMs = sumOrNull(ttftMs, later.ttftMs),
    ttftSteps = sumOrNull(ttftSteps, later.ttftSteps),
    decodeMs = sumOrNull(decodeMs, later.decodeMs),
    decodeTokens = sumOrNull(decodeTokens, later.decodeTokens),
    inputTokens = inputTokens + later.inputTokens,
    outputTokens = outputTokens + later.outputTokens,
    reasoningTokens = reasoningTokens + later.reasoningTokens,
    cachedTokens = cachedTokens + later.cachedTokens,
    cacheWriteTokens = cacheWriteTokens + later.cacheWriteTokens,
    contextTokens = later.contextTokens ?: contextTokens,
    requestCount = requestCount + later.requestCount,
)

/**
 * 累加两个可选整数值。
 *
 * @param first 前一个值
 * @param second 后一个值
 * @return 两者都未知时为 null，否则为已知值之和
 * @author Joker.X
 */
private fun sumOrNull(first: Int?, second: Int?): Int? =
    if (first == null && second == null) null else (first ?: 0) + (second ?: 0)

/**
 * 累加两个可选长整数值。
 *
 * @param first 前一个值
 * @param second 后一个值
 * @return 两者都未知时为 null，否则为已知值之和
 * @author Joker.X
 */
private fun sumOrNull(first: Long?, second: Long?): Long? =
    if (first == null && second == null) null else (first ?: 0L) + (second ?: 0L)
