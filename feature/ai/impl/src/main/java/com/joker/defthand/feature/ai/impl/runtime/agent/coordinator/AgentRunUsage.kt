package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage

/**
 * 运行用量统计。
 *
 * 服务商未上报的字段保持为 null 或 0，不做估算补齐；累计字段为本次运行内各次上报之和。
 * 每轮耗时由运行协调器实测后写入对应上报，因此同一轮多次上报只会为首次上报计时。
 *
 * 压缩相关字段只累计已完成的压缩请求：压缩用量与对话用量分开记录，避免把摘要请求计入对话成本。
 * 压缩回本所需的压缩后未命中量取压缩完成后的首次对话上报，未观测到该上报时保持 null。
 *
 * @param contextTokens 最近一次上报的上下文 Token 数
 * @param steps 已上报用量的模型请求次数，即会话步数
 * @param requestCount 已上报用量的请求次数
 * @param inputTokens 累计输入 Token 数
 * @param outputTokens 累计输出 Token 数
 * @param reasoningTokens 累计思考 Token 数
 * @param cachedTokens 累计命中缓存的输入 Token 数
 * @param cacheWriteTokens 累计写入缓存的 Token 数
 * @param llmMs 累计模型耗时
 * @param toolMs 累计工具耗时
 * @param ttftMs 累计首字延迟
 * @param ttftSteps 首字延迟采样次数
 * @param decodeMs 累计解码耗时
 * @param decodeTokens 累计解码 Token 数
 * @param compactionCount 已完成的上下文压缩次数
 * @param compactionInputTokens 压缩请求累计输入 Token 数
 * @param compactionCachedTokens 压缩请求累计命中缓存 Token 数
 * @param compactionOutputTokens 压缩请求累计输出 Token 数
 * @param compactionTokensBefore 最近一次压缩前的上下文 Token 数
 * @param compactionTokensAfter 最近一次压缩后的上下文 Token 数
 * @param compactionUsageReported 是否收到过压缩请求的用量上报
 * @param compactionSteps 最近一次压缩发生时的步数
 * @param postCompactionMissTokens 压缩后首次对话上报的未命中 Token 数
 * @param prefixMissTokens 非增量未命中 Token 合计，按运行期相邻上报判定，历史重进不恢复
 * @author Joker.X
 */
data class AgentRunUsage(
    val contextTokens: Int? = null,
    val steps: Int = 0,
    val requestCount: Int = 0,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reasoningTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val llmMs: Long = 0L,
    val toolMs: Long = 0L,
    val ttftMs: Long = 0L,
    val ttftSteps: Int = 0,
    val decodeMs: Long = 0L,
    val decodeTokens: Int = 0,
    val compactionCount: Int = 0,
    val compactionInputTokens: Long = 0L,
    val compactionCachedTokens: Long = 0L,
    val compactionOutputTokens: Long = 0L,
    val compactionTokensBefore: Int? = null,
    val compactionTokensAfter: Int? = null,
    val compactionUsageReported: Boolean = false,
    val compactionSteps: Int? = null,
    val postCompactionMissTokens: Long? = null,
    val prefixMissTokens: Long = 0L,
) {

    /**
     * 累加一次用量上报。
     *
     * 非增量未命中按相邻上报判定：上一次输入量已达到可缓存基线而本次命中缓存为零时，本次输入
     * 计为非增量未命中。该口径只依据服务商实际上报值，不做估算补齐。
     *
     * @param usage 本次上报的用量
     * @return 累加后的用量统计
     * @author Joker.X
     */
    fun plus(usage: AgentTokenUsage): AgentRunUsage = copy(
        contextTokens = usage.contextTokens ?: contextTokens,
        steps = steps + 1,
        requestCount = requestCount + 1,
        inputTokens = inputTokens + (usage.inputTokens ?: 0),
        outputTokens = outputTokens + (usage.outputTokens ?: 0),
        reasoningTokens = reasoningTokens + (usage.reasoningTokens ?: 0),
        cachedTokens = cachedTokens + (usage.cachedTokens ?: 0),
        cacheWriteTokens = cacheWriteTokens + (usage.cacheWriteTokens ?: 0),
        llmMs = llmMs + (usage.llmMs ?: 0L),
        toolMs = toolMs + (usage.toolMs ?: 0L),
        ttftMs = ttftMs + (usage.ttftMs ?: 0L),
        ttftSteps = ttftSteps + (usage.ttftSteps ?: 0),
        decodeMs = decodeMs + (usage.decodeMs ?: 0L),
        decodeTokens = decodeTokens + (usage.decodeTokens ?: 0),
        postCompactionMissTokens = postCompactionMissTokens
            ?: postCompactionMissTokensOf(usage),
        prefixMissTokens = prefixMissTokens + prefixMissTokensOf(usage),
    )

    /**
     * 记入一次已完成的上下文压缩。
     *
     * @param usage 压缩请求用量，未上报时为 null
     * @param tokensBefore 压缩前上下文 Token 数
     * @param tokensAfter 压缩后上下文 Token 数
     * @return 记入后的用量统计
     * @author Joker.X
     */
    fun incorporatingCompaction(
        usage: AgentTokenUsage?,
        tokensBefore: Int?,
        tokensAfter: Int?,
    ): AgentRunUsage = copy(
        compactionCount = compactionCount + 1,
        compactionInputTokens = compactionInputTokens + (usage?.inputTokens ?: 0),
        compactionCachedTokens = compactionCachedTokens + (usage?.cachedTokens ?: 0),
        compactionOutputTokens = compactionOutputTokens + (usage?.outputTokens ?: 0),
        compactionTokensBefore = tokensBefore ?: compactionTokensBefore,
        compactionTokensAfter = tokensAfter ?: compactionTokensAfter,
        compactionUsageReported = compactionUsageReported || usage != null,
        compactionSteps = steps,
        postCompactionMissTokens = null,
    )

    /**
     * 压缩完成后首次对话上报的未命中量。
     *
     * @param usage 本次上报用量
     * @return 未命中 Token 数，压缩未发生或本次上报缺少 Token 值时为 null
     * @author Joker.X
     */
    private fun postCompactionMissTokensOf(usage: AgentTokenUsage): Long? {
        if (compactionSteps == null || postCompactionMissTokens != null) return null
        val input = usage.inputTokens ?: return null
        return (input - (usage.cachedTokens ?: 0)).coerceAtLeast(0).toLong()
    }

    /**
     * 判定本次上报是否为非增量未命中。
     *
     * @param usage 本次上报用量
     * @return 未命中 Token 数，不构成非增量未命中时为 0
     * @author Joker.X
     */
    private fun prefixMissTokensOf(usage: AgentTokenUsage): Long {
        val input = usage.inputTokens ?: return 0L
        if ((usage.cachedTokens ?: 0) > 0) return 0L
        if (inputTokens < PREFIX_MISS_BASELINE) return 0L
        return input.toLong()
    }

    companion object {

        /** 可缓存基线，低于该输入量不判定非增量未命中。 */
        const val PREFIX_MISS_BASELINE = 1_024L
    }
}

/**
 * 合并两次属于同一轮的用量上报。
 *
 * 字段为 null 表示服务商未上报，合并时保持未知；已知值按请求次数累加，上下文占用取最新值。
 *
 * @param later 后一次上报
 * @return 合并后的用量
 * @author Joker.X
 */
internal fun AgentTokenUsage?.mergedWith(later: AgentTokenUsage): AgentTokenUsage = AgentTokenUsage(
    contextTokens = later.contextTokens ?: this?.contextTokens,
    inputTokens = sumOrNull(this?.inputTokens, later.inputTokens),
    outputTokens = sumOrNull(this?.outputTokens, later.outputTokens),
    reasoningTokens = sumOrNull(this?.reasoningTokens, later.reasoningTokens),
    cachedTokens = sumOrNull(this?.cachedTokens, later.cachedTokens),
    cacheWriteTokens = sumOrNull(this?.cacheWriteTokens, later.cacheWriteTokens),
    requestKind = later.requestKind ?: this?.requestKind,
    stepCount = sumOrNull(this?.stepCount, later.stepCount),
    llmMs = sumOrNull(this?.llmMs, later.llmMs),
    toolMs = sumOrNull(this?.toolMs, later.toolMs),
    ttftMs = sumOrNull(this?.ttftMs, later.ttftMs),
    ttftSteps = sumOrNull(this?.ttftSteps, later.ttftSteps),
    decodeMs = sumOrNull(this?.decodeMs, later.decodeMs),
    decodeTokens = sumOrNull(this?.decodeTokens, later.decodeTokens),
)

/**
 * 累加两个可选数值。
 *
 * @param first 前一个值
 * @param second 后一个值
 * @return 两者都未知时为 null，否则为已知值之和
 * @author Joker.X
 */
private fun sumOrNull(first: Int?, second: Int?): Int? =
    if (first == null && second == null) null else (first ?: 0) + (second ?: 0)

/**
 * 累加两个可选数值。
 *
 * @param first 前一个值
 * @param second 后一个值
 * @return 两者都未知时为 null，否则为已知值之和
 * @author Joker.X
 */
private fun sumOrNull(first: Long?, second: Long?): Long? =
    if (first == null && second == null) null else (first ?: 0L) + (second ?: 0L)
