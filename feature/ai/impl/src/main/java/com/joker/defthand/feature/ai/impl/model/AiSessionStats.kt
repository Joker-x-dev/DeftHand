package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import kotlin.math.ceil
import kotlin.math.max

/**
 * 会话累计统计。
 *
 * 由历史消息与当前运行的用量共同汇总：Token 与耗时按轮累加，压缩数据取自运行期已完成的压缩请求。
 * 服务商未上报的字段保持 0 或 null，界面据此隐藏对应行，不用 0 冒充未知值。
 *
 * 轮次与步数口径：一轮对应用户的一次输入；一步对应一次模型请求，包含每轮首次请求与每次工具调用
 * 之后的后续请求，因此会话步数为轮数加工具调用总数。
 *
 * @param turns 会话用户轮数
 * @param steps 会话模型请求步数
 * @param usageSteps 运行期用量上报次数，用于计算压缩后的步数
 * @param llmMs 模型耗时合计
 * @param toolMs 工具调用耗时合计
 * @param ttftMs 首字延迟合计
 * @param ttftSteps 首字延迟采样次数
 * @param decodeMs 解码耗时合计
 * @param decodeTokens 解码 Token 合计
 * @param inputTokens 输入 Token 合计
 * @param cachedTokens 命中缓存的输入 Token 合计
 * @param cacheWriteTokens 写入缓存的 Token 合计
 * @param outputTokens 输出 Token 合计
 * @param reasoningTokens 推理 Token 合计
 * @param compactionCount 已完成的压缩次数
 * @param compactionSteps 最近一次压缩发生时的运行步数
 * @param compactionInputTokens 压缩请求输入 Token 合计
 * @param compactionCachedTokens 压缩请求命中缓存 Token 合计
 * @param compactionOutputTokens 压缩请求输出 Token 合计
 * @param compactionTokensBefore 最近一次压缩前上下文 Token 数
 * @param compactionTokensAfter 最近一次压缩后上下文 Token 数
 * @param compactionUsageReported 是否收到过压缩请求用量
 * @param postCompactionMissTokens 压缩后首次对话上报的未命中 Token 数
 * @param prefixMissTokens 非增量未命中 Token 合计，仅运行期可测，历史重进不恢复
 * @author Joker.X
 */
@Immutable
internal data class AiSessionStats(
    val turns: Int = 0,
    val steps: Int = 0,
    val usageSteps: Int = 0,
    val llmMs: Long = 0L,
    val toolMs: Long = 0L,
    val ttftMs: Long = 0L,
    val ttftSteps: Int = 0,
    val decodeMs: Long = 0L,
    val decodeTokens: Int = 0,
    val inputTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cacheWriteTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reasoningTokens: Long = 0L,
    val compactionCount: Int = 0,
    val compactionSteps: Int? = null,
    val compactionInputTokens: Long = 0L,
    val compactionCachedTokens: Long = 0L,
    val compactionOutputTokens: Long = 0L,
    val compactionTokensBefore: Int? = null,
    val compactionTokensAfter: Int? = null,
    val compactionUsageReported: Boolean = false,
    val postCompactionMissTokens: Long? = null,
    val prefixMissTokens: Long = 0L,
) {

    /** 输入 Token 总数。 */
    val promptTokens: Long
        get() = inputTokens

    /** 未命中缓存的输入 Token 数。 */
    val uncachedInputTokens: Long
        get() = (inputTokens - cachedTokens).coerceAtLeast(0L)

    /** 会话 Token 总量，只统计对话请求。 */
    val totalTokens: Long
        get() = inputTokens + outputTokens

    /** 是否存在可展示的 Token 用量。 */
    val hasTokenUsage: Boolean
        get() = inputTokens > 0L || outputTokens > 0L

    /** 是否存在可展示的性能统计。 */
    val hasPerformanceStats: Boolean
        get() = llmMs > 0L || toolMs > 0L ||
            (ttftSteps > 0 && ttftMs > 0L) ||
            (decodeMs > 0L && decodeTokens > 0)

    /** 是否存在已完成的压缩记录。 */
    val hasCompaction: Boolean
        get() = compactionCount > 0

    /** 压缩请求累计 Token 数。 */
    val compactionTotalTokens: Long
        get() = compactionInputTokens + compactionOutputTokens

    /** 最近一次压缩后的运行步数。 */
    val stepsAfterCompaction: Int
        get() = (usageSteps - (compactionSteps ?: usageSteps)).coerceAtLeast(0)

    /** 平均首字延迟，无采样时为 null。 */
    val averageTtftMs: Long?
        get() = if (ttftSteps > 0 && ttftMs > 0L) ttftMs / ttftSteps else null

    /** 输出速度，缺少解码用量时为 null。 */
    val tokensPerSecond: Double?
        get() {
            val milliseconds = decodeMs.takeIf { it > 0L } ?: return null
            val tokens = decodeTokens.takeIf { it > 0 } ?: return null
            return tokens.toDouble() / (milliseconds.toDouble() / 1_000.0)
        }

    /**
     * 压缩回本所需步数。
     *
     * 口径与参考实现一致：按缓存读取与输出 Token 的相对价格估算一次性压缩成本，并按每步节省的
     * 上下文长度折算回本步数。缺少压缩用量、压缩前后长度或压缩后未命中量时不提供估算值。
     *
     * @return 回本所需步数，数据不足时为 null
     * @author Joker.X
     */
    val paybackTurns: Int?
        get() {
            val before = compactionTokensBefore ?: return null
            val after = compactionTokensAfter ?: return null
            val postMiss = postCompactionMissTokens ?: return null
            if (before <= after) return null
            val compactionMiss = (compactionInputTokens - compactionCachedTokens).coerceAtLeast(0L)
            val totalRepay = (compactionMiss + postMiss).toDouble()
            val oneTimeCost = max(
                0.0,
                (1.0 - CACHE_READ_PRICE_RATIO) * totalRepay +
                    OUTPUT_PRICE_RATIO * compactionOutputTokens -
                    CACHE_READ_PRICE_RATIO * before,
            )
            val savedPerStep = (before - after).toDouble() * CACHE_READ_PRICE_RATIO
            if (savedPerStep <= 0.0) return null
            return ceil(oneTimeCost / savedPerStep).toInt().coerceAtLeast(0)
        }

    /** 压缩是否已经回本。 */
    val paidBack: Boolean
        get() = paybackTurns?.let { required -> stepsAfterCompaction >= required } ?: false

    private companion object {

        /** 缓存读取相对输入价格的比例。 */
        const val CACHE_READ_PRICE_RATIO = 0.1

        /** 输出 Token 相对输入价格的比例。 */
        const val OUTPUT_PRICE_RATIO = 4.0
    }
}

/**
 * 汇总会话统计。
 *
 * 历史消息与本轮消息共用同一份列表，因此历史用量与本轮用量都来自各轮助手条目；压缩数据只在
 * 运行期可测，重新进入会话后没有压缩记录时保持为 0，界面隐藏相关行。
 *
 * @param entries 会话消息列表
 * @param usage 当前运行累计用量
 * @return 会话累计统计
 * @author Joker.X
 */
internal fun sessionStatsOf(entries: List<AiChatEntry>, usage: AgentRunUsage): AiSessionStats {
    var turns = 0
    var toolCalls = 0
    var llmMs = 0L
    var toolMs = 0L
    var ttftMs = 0L
    var ttftSteps = 0
    var decodeMs = 0L
    var decodeTokens = 0
    var inputTokens = 0L
    var cachedTokens = 0L
    var cacheWriteTokens = 0L
    var outputTokens = 0L
    var reasoningTokens = 0L
    entries.forEach { entry ->
        when (entry) {
            is AiChatEntry.User -> turns += 1

            is AiChatEntry.Assistant -> {
                // 每轮一次模型请求，之后每次工具调用引发一次后续请求。
                toolCalls += entry.tools.size
                val stats = entry.stats ?: return@forEach
                llmMs += stats.llmMs
                toolMs += stats.toolMs
                val turnTtftMs = stats.ttftMs
                val turnTtftSteps = stats.ttftSteps ?: if (turnTtftMs != null) 1 else 0
                if (turnTtftMs != null && turnTtftSteps > 0) {
                    ttftMs += turnTtftMs
                    ttftSteps += turnTtftSteps
                }
                val turnDecodeMs = stats.decodeMs
                val turnDecodeTokens = stats.decodeTokens
                if (turnDecodeMs != null && turnDecodeTokens != null) {
                    decodeMs += turnDecodeMs
                    decodeTokens += turnDecodeTokens
                }
                inputTokens += stats.inputTokens
                cachedTokens += stats.cachedTokens
                cacheWriteTokens += stats.cacheWriteTokens
                outputTokens += stats.outputTokens
                reasoningTokens += stats.reasoningTokens
            }
        }
    }
    return AiSessionStats(
        turns = turns,
        steps = turns + toolCalls,
        usageSteps = usage.steps,
        llmMs = llmMs,
        toolMs = toolMs,
        ttftMs = ttftMs,
        ttftSteps = ttftSteps,
        decodeMs = decodeMs,
        decodeTokens = decodeTokens,
        inputTokens = inputTokens,
        cachedTokens = cachedTokens,
        cacheWriteTokens = cacheWriteTokens,
        outputTokens = outputTokens,
        reasoningTokens = reasoningTokens,
        compactionCount = usage.compactionCount,
        compactionSteps = usage.compactionSteps,
        compactionInputTokens = usage.compactionInputTokens,
        compactionCachedTokens = usage.compactionCachedTokens,
        compactionOutputTokens = usage.compactionOutputTokens,
        compactionTokensBefore = usage.compactionTokensBefore,
        compactionTokensAfter = usage.compactionTokensAfter,
        compactionUsageReported = usage.compactionUsageReported,
        postCompactionMissTokens = usage.postCompactionMissTokens,
        prefixMissTokens = usage.prefixMissTokens,
    )
}
