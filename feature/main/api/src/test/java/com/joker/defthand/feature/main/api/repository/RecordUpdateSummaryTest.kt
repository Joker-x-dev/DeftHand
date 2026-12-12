package com.joker.defthand.feature.main.api.repository

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 录制宏更新汇总测试。
 *
 * 汇总数量直接决定更新弹窗文案与确认入口，这里锁定各结果类型的统计口径。
 */
class RecordUpdateSummaryTest {

    @Test
    fun `汇总应按结果类型统计数量`() {
        val summary = RecordUpdateSummary.from(
            listOf(
                RecordUpdateResult.Available(
                    name = "宏 A",
                    macroId = "m1",
                    planId = 1L,
                    fromVersion = 1,
                    toVersion = 2,
                ),
                RecordUpdateResult.UpToDate("宏 B"),
                RecordUpdateResult.Failed("宏 C", "网络异常"),
                RecordUpdateResult.Skipped("宏 D"),
            ),
        )
        assertEquals(1, summary.available.size)
        assertEquals(1, summary.upToDate)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.skipped)
        assertTrue(summary.hasSource)
        assertTrue(summary.hasUpdate)
    }

    @Test
    fun `全部无来源时不应展示更新入口`() {
        val summary = RecordUpdateSummary.from(
            listOf(RecordUpdateResult.Skipped("宏 A"), RecordUpdateResult.Skipped("宏 B")),
        )
        assertFalse(summary.hasSource)
        assertFalse(summary.hasUpdate)
        assertEquals(2, summary.skipped)
    }
}
