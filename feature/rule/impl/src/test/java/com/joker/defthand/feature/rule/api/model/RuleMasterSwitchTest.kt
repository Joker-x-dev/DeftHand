package com.joker.defthand.feature.rule.api.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** 规则总开关与子项偏好的状态转换回归测试。 */
class RuleMasterSwitchTest {
    /** 开停规则时同步匹配状态，不覆盖用户选择的日志、快照和悬浮窗选项。 */
    @Test
    fun stopAndRestartPreserveOptions() {
        val running = RuleSettings(
            enableAutomator = true,
            enableMatch = true,
            enableSnapshotButton = true,
            enableA11yEventLog = true,
            enableTrackService = true,
        )
        val stopped = running.withAutomatorEnabled(false)
        assertFalse(stopped.enableAutomator)
        assertFalse(stopped.enableMatch)
        assertTrue(stopped.enableSnapshotButton)
        assertEquals(running, stopped.withAutomatorEnabled(true))
    }
}
