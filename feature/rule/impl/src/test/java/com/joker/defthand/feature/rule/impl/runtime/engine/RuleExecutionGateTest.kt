package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.feature.rule.api.model.RuleSettings
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** 规则事件、节点与延迟动作的实时开关测试。 */
class RuleExecutionGateTest {
    /** 默认配置即使保留匹配开关，也不会处理规则事件或读取节点。 */
    @Test
    fun defaultSettingsLeaveRuleEngineIdle() {
        val gate = RuleExecutionGate({ RuleSettings() }, { true }, { true })
        assertFalse(gate.eventsEnabled)
        assertNull(gate.ifMatching { error("空闲时不得读取节点") })
    }

    /** 调试窗口独立运行期间不得查询节点或执行规则。 */
    @Test
    fun diagnosticWindowsDoNotEnableRules() {
        val settings = RuleSettings(enableActivityService = true, enableEventService = true, enableMatch = true)
        val gate = RuleExecutionGate({ settings }, { true }, { true })
        assertFalse(gate.eventsEnabled)
        assertFalse(gate.matchingEnabled)
        assertNull(gate.ifMatching { error("只读调试不得执行规则") })
    }

    /** 总开关允许记录窗口元数据，但空订阅或暂停匹配时不会发起节点请求。 */
    @Test
    fun metadataOnlyModeNeverReadsNodes() {
        var settings = RuleSettings(enableAutomator = true)
        var hasRules = false
        val gate = RuleExecutionGate({ settings }, { true }, { hasRules })
        assertTrue(gate.eventsEnabled)
        assertNull(gate.ifMatching { error("空订阅不得读取节点") })
        hasRules = true
        settings = settings.copy(enableMatch = false)
        assertTrue(gate.eventsEnabled)
        assertNull(gate.ifMatching { error("暂停匹配时不得读取节点") })
    }

    /** 排队任务在实际派发时重新读取总开关与通道状态。 */
    @Test
    fun queuedActionRechecksSettingsAndChannelAtDispatch() {
        var settings = RuleSettings(enableAutomator = true, enableMatch = true)
        var effective = true
        val gate = RuleExecutionGate({ settings }, { effective }, { true })
        var executions = 0
        val dispatch = { gate.ifMatching { ++executions } }
        assertTrue(gate.matchingEnabled)
        settings = settings.copy(enableAutomator = false)
        assertNull(dispatch())
        settings = settings.copy(enableAutomator = true)
        effective = false
        assertFalse(gate.eventsEnabled)
        assertNull(dispatch())
        effective = true
        assertEquals(1, dispatch())
    }

    /** 局部关闭屏蔽的应用只更新窗口元数据，不读取节点或执行动作。 */
    @Test
    fun blockedAppSkipsNodeReadsAndActions() {
        var blocked = false
        val gate = RuleExecutionGate(
            { RuleSettings(enableAutomator = true, enableMatch = true) },
            { true },
            { true },
            { blocked },
        )
        assertTrue(gate.matchingEnabled)
        blocked = true
        assertTrue(gate.eventsEnabled)
        assertFalse(gate.matchingEnabled)
        assertNull(gate.ifMatching { error("局部关闭时不得读取节点") })
    }
}
