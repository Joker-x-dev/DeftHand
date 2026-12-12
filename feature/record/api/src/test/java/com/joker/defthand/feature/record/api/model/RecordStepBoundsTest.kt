package com.joker.defthand.feature.record.api.model

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 录制步骤时长边界测试。
 *
 * 内核事件时间轴异常会产生超长时长与超长间隔，回放会因此长时间阻塞；
 * 这里锁定录制与回放共用的上限，避免保护被改坏。
 */
class RecordStepBoundsTest {

    @Test
    fun `异常超长手势时长应收敛到上限`() {
        assertEquals(
            RecordStepBounds.MAX_GESTURE_DURATION_MILLIS,
            RecordStepBounds.gestureDuration(45_509_042L),
        )
    }

    @Test
    fun `手势时长不应低于该类型最短时长`() {
        assertEquals(100L, RecordStepBounds.gestureDuration(0L, 100L))
    }

    @Test
    fun `正常手势时长保持不变`() {
        assertEquals(1_200L, RecordStepBounds.gestureDuration(1_200L, 100L))
    }

    @Test
    fun `异常超长间隔应收敛到上限`() {
        assertEquals(RecordStepBounds.MAX_STEP_DELAY_MILLIS, RecordStepBounds.stepDelay(59_240L))
    }

    @Test
    fun `时间倒流产生的负间隔应收敛为零`() {
        assertEquals(0L, RecordStepBounds.stepDelay(-56_293L))
    }

    @Test
    fun `正常间隔保持不变`() {
        assertEquals(3_510L, RecordStepBounds.stepDelay(3_510L))
    }
}
