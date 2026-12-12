package com.joker.defthand.feature.ai.impl.runtime.subagent

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理并发闸门测试。
 *
 * 核对并发上限、名额归还与重复归还的容错：并发已满时确定失败而不是排队，运行结束后名额可复用。
 *
 * @author Joker.X
 */
class SubagentConcurrencyGateTest {

    /** 超过上限的占用被拒绝。 */
    @Test
    fun `并发上限生效`() {
        val gate = SubagentConcurrencyGate()
        repeat(SubagentConcurrencyGate.MAX_CONCURRENT) {
            assertTrue(gate.tryAcquire(), "名额应可占用")
        }
        assertEquals(SubagentConcurrencyGate.MAX_CONCURRENT, gate.activeCount.value)
        assertFalse(gate.tryAcquire())
    }

    /** 归还后名额可复用。 */
    @Test
    fun `归还后名额可复用`() {
        val gate = SubagentConcurrencyGate()
        repeat(SubagentConcurrencyGate.MAX_CONCURRENT) { gate.tryAcquire() }
        gate.release()
        assertEquals(SubagentConcurrencyGate.MAX_CONCURRENT - 1, gate.activeCount.value)
        assertTrue(gate.tryAcquire())
    }

    /** 重复归还不会把占用数降为负数。 */
    @Test
    fun `重复归还被忽略`() {
        val gate = SubagentConcurrencyGate()
        gate.release()
        gate.release()
        assertEquals(0, gate.activeCount.value)
        assertTrue(gate.tryAcquire())
    }
}
