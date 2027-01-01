package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityGrants
import com.joker.defthand.feature.rule.api.model.RuleRuntimeOptions
import kotlin.test.assertEquals
import org.junit.Test

/** 常驻通知和独立悬浮窗的运行授权测试。 */
class RuleServiceCapabilitiesTest {
    /** 通知渠道被禁用时，即使应用通知已授权也不得启动常驻通知。 */
    @Test
    fun independentGrantsPreserveRequestedServices() {
        for (mask in 0..15) {
            val notification = mask and 1 != 0
            val overlay = mask and 2 != 0
            val notificationGranted = mask and 4 != 0
            val overlayGranted = mask and 8 != 0
            val requested = RuleRuntimeOptions(
                enableStatusService = notification,
                enableActivityService = overlay,
                captureScreenshot = true,
            )
            assertEquals(notification, Capability.RULE_STATUS_NOTIFICATION in requested.serviceCapabilities())
            assertEquals(overlay, Capability.OVERLAY in requested.serviceCapabilities())
            val grants = CapabilityGrants(
                mapOf(
                    Capability.NOTIFY to true,
                    Capability.RULE_STATUS_NOTIFICATION to notificationGranted,
                    Capability.OVERLAY to overlayGranted,
                ),
            )
            assertEquals(
                requested.copy(
                    enableStatusService = notification && notificationGranted,
                    enableActivityService = overlay && overlayGranted,
                ),
                requested.allowedServices(grants),
            )
            assertEquals(notification, requested.enableStatusService)
            assertEquals(overlay, requested.enableActivityService)
        }
    }
}
