package com.joker.defthand.feature.ai.api.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 运行汇总的占比计算。
 *
 * 占比用于说明耗时结构，边界值必须稳定：无数据时不报错，极小耗时不显示为 0%。
 *
 * @author Joker.X
 */
class AiRunSummaryTest {

    /**
     * 总耗时为 0 时占比为 0。
     *
     * @author Joker.X
     */
    @Test
    fun percentOf_zeroTotal_returnsZero() {
        val summary = AiRunSummary(totalMs = 0L, modelMs = 0L)

        assertEquals(0, summary.percentOf(0L))
        assertEquals(0, summary.percentOf(100L))
    }

    /**
     * 阶段耗时为正但不足 1% 时至少显示 1%。
     *
     * @author Joker.X
     */
    @Test
    fun percentOf_tinyPart_returnsOne() {
        val summary = AiRunSummary(totalMs = 100_000L)

        assertEquals(1, summary.percentOf(1L))
    }

    /**
     * 常规占比按四舍五入前的整数除法计算。
     *
     * @author Joker.X
     */
    @Test
    fun percentOf_normalPart_returnsRatio() {
        val summary = AiRunSummary(totalMs = 200_000L, modelMs = 150_000L)

        assertEquals(75, summary.percentOf(150_000L))
    }

    /**
     * 阶段耗时超过总耗时时按满值收敛。
     *
     * 迁移前的历史步骤缺少拆分数据，余量计算可能出现负值，界面上限固定为 100。
     *
     * @author Joker.X
     */
    @Test
    fun percentOf_partExceedsTotal_returnsHundred() {
        val summary = AiRunSummary(totalMs = 100L)

        assertEquals(100, summary.percentOf(200L))
    }
}
