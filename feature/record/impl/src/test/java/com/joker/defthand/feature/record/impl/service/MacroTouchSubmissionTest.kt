package com.joker.defthand.feature.record.impl.service

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** 触摸结果回报及降级边界。 */
class MacroTouchSubmissionTest {
    /** 明确失败和异常均须覆盖上次成功，不能重新下发同一个手势。 */
    @Test
    fun failedAttemptsDoNotRetry() = runBlocking {
        val results = mutableListOf<Boolean>()
        var retries = 0
        submitMacroTouch({ true }, { retries++; true }, results::add)
        assertFailsWith<IllegalStateException> {
            submitMacroTouch({ false }, { retries++; true }, results::add)
        }
        assertFailsWith<SecurityException> {
            submitMacroTouch({ throw SecurityException() }, { retries++; true }, results::add)
        }
        assertEquals(0, retries)
        assertEquals(listOf(true, false, false), results)
    }

    /** 仅未发出触摸时允许降级，主动取消不记为授权失败。 */
    @Test
    fun fallbackReportsOnceUnlessCancelled() = runBlocking {
        val results = mutableListOf<Boolean>()
        submitMacroTouch({ null }, { true }, results::add)
        assertFailsWith<IllegalStateException> {
            submitMacroTouch({ null }, { false }, results::add)
        }
        assertFailsWith<SecurityException> {
            submitMacroTouch({ null }, { throw SecurityException() }, results::add)
        }
        assertFailsWith<CancellationException> {
            submitMacroTouch({ null }, { throw CancellationException() }, results::add)
        }
        assertEquals(listOf(true, false, false), results)
    }
}
