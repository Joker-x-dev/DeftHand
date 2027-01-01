package com.joker.defthand.feature.record.impl.service

import kotlin.test.assertEquals
import org.junit.Test

/** 录制窗口在总开关、授权及独立显示条件下的行为。 */
class RecordOverlayFlagsTest {

    /** 所有组合下，失权立即终止采集，按键可见性不干扰管理球和采集。 */
    @Test
    fun windowAndCaptureConditions() {
        for (mask in 0..63) {
            val enabled = mask and 3 == 3
            val recording = mask and 32 != 0
            val flags = recordOverlayFlags(
                requested = mask and 1 != 0,
                granted = mask and 2 != 0,
                keysVisible = mask and 4 != 0,
                hasEnabledMacro = mask and 8 != 0,
                panelExpanded = mask and 16 != 0,
                recording = recording,
            )
            assertEquals(enabled, flags.ball)
            assertEquals(mask and 31 == 15, flags.buttons)
            assertEquals(enabled && recording, flags.capture)
            assertEquals(!enabled && recording, flags.interrupted)
        }
    }

    /** 拒绝后台请求、撤权与单个窗口失败时不误关其他开关。 */
    @Test
    fun rollbackIsLimitedToAffectedSwitch() {
        for (failure in RecordWindowFailure.entries) {
            val hasSwitch = failure == RecordWindowFailure.CONTROL || failure == RecordWindowFailure.KEY
            assertEquals(hasSwitch, failure.shouldRollback(ready = true, foreground = true, attachedAttempt = false))
            assertEquals(hasSwitch, failure.shouldRollback(ready = true, foreground = false, attachedAttempt = true))
            assertEquals(false, failure.shouldRollback(ready = true, foreground = false, attachedAttempt = false))
            assertEquals(false, failure.shouldRollback(ready = false, foreground = true, attachedAttempt = true))
        }
    }
}
