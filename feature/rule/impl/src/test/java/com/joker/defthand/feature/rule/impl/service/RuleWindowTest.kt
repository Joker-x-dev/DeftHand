package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.feature.rule.api.model.RuleSettings
import kotlin.test.assertEquals
import org.junit.Test

/** 规则窗口失败时验证各开关的独立性。 */
class RuleWindowTest {
    /** 四个开关的任意组合下，只有已启用且实际运行的失败窗口可以被关闭。 */
    @Test
    fun rollbackOnlyChangesFailedWindow() {
        for (mask in 0..31) {
            val settings = RuleSettings(
                enableAutomator = mask and 1 != 0,
                enableSnapshotButton = mask and 2 != 0,
                enableActivityService = mask and 4 != 0,
                enableEventService = mask and 8 != 0,
                enableTrackService = mask and 16 != 0,
                captureScreenshot = true,
                captureVolumeChange = true,
            )
            val expected = mapOf(
                RuleWindow.ACTIVITY to settings.copy(enableActivityService = false),
                RuleWindow.EVENT to settings.copy(enableEventService = false),
                RuleWindow.SNAPSHOT to if (settings.enableAutomator) settings.copy(enableSnapshotButton = false) else settings,
                RuleWindow.TRACK to if (settings.enableAutomator) settings.copy(enableTrackService = false) else settings,
            )
            for (window in RuleWindow.entries) {
                assertEquals(expected.getValue(window), window.rollback(settings, foreground = true, granted = true))
                assertEquals(settings, window.rollback(settings, foreground = false, granted = true))
                assertEquals(settings, window.rollback(settings, foreground = true, granted = false))
            }
        }
    }
}
