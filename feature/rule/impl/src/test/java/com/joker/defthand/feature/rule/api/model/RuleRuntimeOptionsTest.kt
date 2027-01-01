package com.joker.defthand.feature.rule.api.model

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** 验证规则主开关仅控制运行时副作用，不覆盖子功能偏好。 */
class RuleRuntimeOptionsTest {
    /** 逐一覆盖四种窗口及其组合，撤权不修改独立通知、捕获选项及原始偏好。 */
    @Test
    fun revocationStopsOnlyWindows() {
        val independent = RuleRuntimeOptions(
            enableStatusService = true,
            captureVolumeChange = true,
            captureScreenshot = true,
        )
        for (mask in 0..15) {
            val requested = independent.copy(
                enableSnapshotButton = mask and 1 != 0,
                enableActivityService = mask and 2 != 0,
                enableEventService = mask and 4 != 0,
                enableTrackService = mask and 8 != 0,
            )
            assertEquals(mask != 0, requested.requiresOverlay)
            assertEquals(independent, requested.withOverlayGrant(false))
            assertEquals(requested, requested.withOverlayGrant(true))
        }
    }

    /** 总开关关闭时仅保留两个只读调试窗口。 */
    @Test
    fun stoppedModeSuppressesAllSelectedFeatures() {
        val settings = RuleSettings(
            enableStatusService = true,
            enableSnapshotButton = true,
            enableActivityService = true,
            enableEventService = true,
            enableTrackService = true,
            captureVolumeChange = true,
            captureScreenshot = true,
        )
        assertEquals(RuleRuntimeOptions(enableActivityService = true, enableEventService = true), settings.runtimeOptions)
        val restored = settings.copy(enableAutomator = true).runtimeOptions
        assertTrue(restored.enableStatusService)
        assertTrue(restored.enableSnapshotButton)
        assertTrue(restored.enableActivityService)
        assertTrue(restored.enableEventService)
        assertTrue(restored.enableTrackService)
        assertTrue(restored.captureVolumeChange)
        assertTrue(restored.captureScreenshot)
    }

    /** 启用规则时仅恢复已选择的功能，暂停匹配不应关闭独立的快照工具。 */
    @Test
    fun startedModeKeepsIndependentPreferences() {
        val settings = RuleSettings(enableAutomator = true, enableMatch = false, captureVolumeChange = true)
        assertEquals(RuleRuntimeOptions(captureVolumeChange = true), settings.runtimeOptions)
    }
}
