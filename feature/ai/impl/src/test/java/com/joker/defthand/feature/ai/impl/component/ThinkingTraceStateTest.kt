package com.joker.defthand.feature.ai.impl.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 思考条目展开状态与耗时换算测试。
 *
 * 每个条目只持有自己的手动选择：流式条目默认展开，历史条目默认收起，手动切换后互不影响；
 * 耗时统一向下取整到秒。
 *
 * @author Joker.X
 */
class ThinkingTraceStateTest {

    @Test
    fun manualChoiceOverridesStreamingDefault() {
        assertTrue(resolveThinkingExpanded(manual = null, streaming = true))
        assertFalse(resolveThinkingExpanded(manual = null, streaming = false))
        assertFalse(resolveThinkingExpanded(manual = false, streaming = true))
        assertTrue(resolveThinkingExpanded(manual = true, streaming = false))
    }

    @Test
    fun eachEntryKeepsItsOwnExpansionChoice() {
        // 两个条目各自独立的手动状态：切换其中一个不影响另一个。
        val manualByKey = mutableMapOf<String, Boolean?>(
            "thinking-0" to false,
            "thinking-1" to null,
        )

        assertFalse(resolveThinkingExpanded(manualByKey["thinking-0"], streaming = true))
        assertTrue(resolveThinkingExpanded(manualByKey["thinking-1"], streaming = true))

        manualByKey["thinking-1"] = false
        assertFalse(resolveThinkingExpanded(manualByKey["thinking-0"], streaming = true))
        assertFalse(resolveThinkingExpanded(manualByKey["thinking-1"], streaming = true))

        manualByKey["thinking-0"] = true
        assertTrue(resolveThinkingExpanded(manualByKey["thinking-0"], streaming = false))
        assertFalse(resolveThinkingExpanded(manualByKey["thinking-1"], streaming = true))
    }

    @Test
    fun elapsedDurationRoundsDownToWholeSeconds() {
        assertEquals(1L, thinkingElapsedSeconds(1_900L))
        assertEquals(0L, thinkingElapsedSeconds(900L))
        assertEquals(12L, thinkingElapsedSeconds(12_000L))
        assertNull(thinkingElapsedSeconds(null))
        assertEquals(0L, thinkingElapsedSeconds(-500L))
    }
}
