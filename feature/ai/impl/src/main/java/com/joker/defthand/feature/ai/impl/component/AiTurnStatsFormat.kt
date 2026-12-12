package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.model.AiRunStats
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 时长文案。
 *
 * 不足一分钟按十分之一秒展示，超过一分钟拆成分与秒。
 *
 * @param ms 毫秒
 * @return 时长文本
 * @author Joker.X
 */
@Composable
internal fun statDurationText(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val seconds = clamped / 1_000.0
    if (seconds < 60.0) {
        val tenths = (seconds * 10.0).roundToLong()
        val whole = tenths / 10L
        val decimal = tenths % 10L
        val value = if (decimal == 0L) whole.toString() else whole.toString() + "." + decimal
        return stringResource(AiRes.string.ai_stats_seconds, value)
    }
    val totalSeconds = seconds.roundToLong()
    val minutes = totalSeconds / 60L
    val remaining = totalSeconds % 60L
    return stringResource(AiRes.string.ai_stats_minutes, minutes, remaining)
}

/**
 * Token 速度文案。
 *
 * @param tps 每秒 Token 数
 * @return 速度文本
 * @author Joker.X
 */
@Composable
internal fun statTokensPerSecondText(tps: Double): String {
    val clamped = tps.coerceAtLeast(0.0)
    val value = if (clamped >= 10.0) {
        clamped.roundToInt().toString()
    } else {
        val tenths = (clamped * 10.0).roundToInt()
        val whole = tenths / 10
        val decimal = tenths % 10
        if (decimal == 0) whole.toString() else whole.toString() + "." + decimal
    }
    return stringResource(AiRes.string.ai_stats_tps_value, value)
}

/**
 * Token 数量文案。
 *
 * @param tokens Token 数
 * @return 带千分位的文本
 * @author Joker.X
 */
@Composable
internal fun statTokenText(tokens: Long): String =
    stringResource(AiRes.string.ai_stats_tokens_value, formatExactTokenCount(tokens))

/**
 * 缓存命中率。
 *
 * @param cachedTokens 缓存读取 Token 数
 * @param inputTokens 输入 Token 数
 * @return 百分比文本，无法计算时为 null
 * @author Joker.X
 */
internal fun formatCacheHitPercent(cachedTokens: Long, inputTokens: Long): String? {
    if (inputTokens <= 0L || cachedTokens < 0L) return null
    if (cachedTokens >= inputTokens) return "100"
    val ratio = cachedTokens.toDouble() / inputTokens.toDouble() * 100.0
    val rounded = ratio.roundToInt()
    if (rounded < 100) return rounded.toString()
    val oneDecimal = (ratio * 10.0).toInt() / 10.0
    return if (oneDecimal < 100.0) "%.1f".format(java.util.Locale.US, oneDecimal) else "99.9"
}

/**
 * 读取缓存命中率文本。
 *
 * @return 百分比文本，无法计算时为 null
 * @author Joker.X
 */
internal fun AiRunStats.cacheHitPercent(): String? = formatCacheHitPercent(cachedTokens, inputTokens)

/**
 * 判断是否显示单轮统计胶囊。
 *
 * 胶囊只在存在实测耗时时出现：Token 未上报不影响入口，耗时全部未知时整颗胶囊隐藏。
 *
 * @param stats 本轮运行统计
 * @return 显示胶囊时为 true
 * @author Joker.X
 */
internal fun shouldShowTurnStatsCapsule(stats: AiRunStats?): Boolean = stats?.hasDuration == true

/**
 * 紧凑 Token 数格式化。
 *
 * 超过一千按 K、超过一百万按 M 缩写，用于上下文占用等空间受限的展示位置。
 *
 * @param value Token 数
 * @return 缩写文本
 * @author Joker.X
 */
internal fun formatCompactTokenCount(value: Long): String {
    val absolute = kotlin.math.abs(value)
    val divisor = when {
        absolute >= 1_000_000L -> 1_000_000.0
        absolute >= 1_000L -> 1_000.0
        else -> return NumberFormat.getIntegerInstance().format(value)
    }
    val suffix = if (divisor == 1_000_000.0) "M" else "K"
    val formatted = NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
        isGroupingUsed = false
    }.format(value / divisor)
    return formatted + suffix
}

/**
 * 精确 Token 数格式化。
 *
 * @param tokens Token 数
 * @return 千分位文本
 * @author Joker.X
 */
internal fun formatExactTokenCount(tokens: Long): String =
    NumberFormat.getIntegerInstance().format(tokens.coerceAtLeast(0L))
