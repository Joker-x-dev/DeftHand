package com.joker.defthand.core.accessibility

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 主线程调用闸门测试。
 *
 * 覆盖状态迁移：等待中的动作可被超时方撤销，已开始的动作不可撤销，
 * 保证超时返回后迟到动作不会补执行。
 *
 * @author Joker.X
 */
class MainThreadCallGateTest {

    /** 初始状态为等待。 */
    @Test
    fun `初始状态为等待`() {
        assertEquals(MainThreadCallGate.State.PENDING, MainThreadCallGate().currentState())
    }

    /** 抢占成功后重复抢占失败。 */
    @Test
    fun `抢占成功后重复抢占失败`() {
        val gate = MainThreadCallGate()
        assertTrue(gate.tryStart())
        assertFalse(gate.tryStart())
        assertEquals(MainThreadCallGate.State.RUNNING, gate.currentState())
    }

    /** 执行完成后状态为完成。 */
    @Test
    fun `执行完成后状态为完成`() {
        val gate = MainThreadCallGate()
        gate.tryStart()
        gate.finish()
        assertEquals(MainThreadCallGate.State.FINISHED, gate.currentState())
    }

    /** 等待中的动作可撤销。 */
    @Test
    fun `等待中的动作可撤销`() {
        val gate = MainThreadCallGate()
        assertTrue(gate.cancelIfPending())
        assertFalse(gate.tryStart())
        assertEquals(MainThreadCallGate.State.CANCELLED, gate.currentState())
    }

    /** 已开始的动作不可撤销。 */
    @Test
    fun `已开始的动作不可撤销`() {
        val gate = MainThreadCallGate()
        gate.tryStart()
        assertFalse(gate.cancelIfPending())
        assertEquals(MainThreadCallGate.State.RUNNING, gate.currentState())
    }

    /** 已完成动作不可撤销。 */
    @Test
    fun `已完成动作不可撤销`() {
        val gate = MainThreadCallGate()
        gate.tryStart()
        gate.finish()
        assertFalse(gate.cancelIfPending())
        assertEquals(MainThreadCallGate.State.FINISHED, gate.currentState())
    }
}
