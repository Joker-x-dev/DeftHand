package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiRunStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 单轮统计字段映射测试。
 *
 * 覆盖平均首字延迟、输出速度、展示开关与缓存命中率，确保界面读取的派生字段与上报口径一致。
 *
 * @author Joker.X
 */
class AiTurnStatsFormatTest {

    @Test
    fun averageTtftDividesBySampleCount() {
        val stats = AiRunStats(ttftMs = 2_400L, ttftSteps = 3)

        assertEquals(800L, stats.averageTtftMs)
    }

    @Test
    fun averageTtftFallsBackToSingleSample() {
        assertEquals(900L, AiRunStats(ttftMs = 900L).averageTtftMs)
        assertNull(AiRunStats().averageTtftMs)
    }

    @Test
    fun tokensPerSecondUsesDecodeWindow() {
        val stats = AiRunStats(decodeMs = 8_000L, decodeTokens = 640)

        assertEquals(80.0, stats.tokensPerSecond!!, 0.0001)
    }

    @Test
    fun tokensPerSecondIsUnavailableWithoutDecodeUsage() {
        assertNull(AiRunStats(decodeMs = 8_000L).tokensPerSecond)
        assertNull(AiRunStats(decodeTokens = 640).tokensPerSecond)
        assertNull(AiRunStats(decodeMs = 0L, decodeTokens = 640).tokensPerSecond)
    }

    @Test
    fun visibilityFlagsCoverTokensAndPerformance() {
        assertFalse(AiRunStats().hasAny)
        assertFalse(AiRunStats().hasTokenUsage)
        assertFalse(AiRunStats().hasPerformanceStats)

        assertTrue(AiRunStats(inputTokens = 10L).hasTokenUsage)
        assertTrue(AiRunStats(llmMs = 1_200L).hasPerformanceStats)
        assertTrue(AiRunStats(toolMs = 800L).hasPerformanceStats)
        assertTrue(AiRunStats(ttftMs = 500L).hasPerformanceStats)
        assertTrue(AiRunStats(decodeMs = 2_000L).hasPerformanceStats)
        assertTrue(AiRunStats(contextTokens = 1_000).hasAny)
    }

    @Test
    fun cacheHitPercentRoundsAndClamps() {
        assertEquals("50", formatCacheHitPercent(cachedTokens = 500L, inputTokens = 1_000L))
        assertEquals("100", formatCacheHitPercent(cachedTokens = 1_000L, inputTokens = 1_000L))
        assertEquals("100", formatCacheHitPercent(cachedTokens = 2_000L, inputTokens = 1_000L))
        assertEquals("99.9", formatCacheHitPercent(cachedTokens = 999L, inputTokens = 1_000L))
        assertNull(formatCacheHitPercent(cachedTokens = 500L, inputTokens = 0L))
        assertNull(formatCacheHitPercent(cachedTokens = -1L, inputTokens = 1_000L))
    }

    @Test
    fun capsuleRequiresMeasuredDuration() {
        assertFalse(shouldShowTurnStatsCapsule(null))
        // 只有 Token、没有任何耗时时不显示胶囊，避免出现无法说明的入口。
        assertFalse(shouldShowTurnStatsCapsule(AiRunStats(inputTokens = 10L, outputTokens = 5L)))
        assertTrue(shouldShowTurnStatsCapsule(AiRunStats(llmMs = 1_200L)))
        assertTrue(shouldShowTurnStatsCapsule(AiRunStats(toolMs = 800L)))
        assertTrue(shouldShowTurnStatsCapsule(AiRunStats(ttftMs = 500L)))
        assertTrue(shouldShowTurnStatsCapsule(AiRunStats(decodeMs = 2_000L)))
    }

    @Test
    fun compactTokenCountAbbreviatesLargeValues() {
        assertEquals("999", formatCompactTokenCount(999L))
        assertEquals("1K", formatCompactTokenCount(1_000L))
        assertEquals("1.5K", formatCompactTokenCount(1_500L))
        assertEquals("2M", formatCompactTokenCount(2_000_000L))
    }

    @Test
    fun exactTokenCountClampsNegativeValues() {
        assertEquals("0", formatExactTokenCount(0L))
        assertEquals("0", formatExactTokenCount(-25L))
        assertEquals(
            java.text.NumberFormat.getIntegerInstance().format(12_345L),
            formatExactTokenCount(12_345L),
        )
    }
}
