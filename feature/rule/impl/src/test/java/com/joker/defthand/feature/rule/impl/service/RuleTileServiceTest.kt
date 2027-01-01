package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleChannel
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatus
import kotlin.test.assertEquals
import org.junit.Test

/** 快捷磁贴的规则开关与通道可用性组合。 */
class RuleTileServiceTest {
    /** 未启动、失去通道或缺少必需权限时均不能显示激活。 */
    @Test
    fun requiresEnabledAndAvailableChannel() {
        for (enabled in listOf(false, true)) {
            for (channel in RuleChannel.entries) {
                for (missing in listOf(null, Capability.A11Y, Capability.PRIVILEGE, Capability.APP_LIST)) {
                    val status = RuleRuntimeStatus(channel = channel, enabled = enabled, missingCapability = missing)
                    val expected = enabled && channel != RuleChannel.NONE && missing == null
                    assertEquals(expected, status.tileActive)
                    assertEquals(expected, status.copy(matchEnabled = false, activeRuleCount = 1).tileActive)
                }
            }
        }
    }
}
