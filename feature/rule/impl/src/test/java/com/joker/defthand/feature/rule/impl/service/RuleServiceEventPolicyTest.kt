package com.joker.defthand.feature.rule.impl.service

import android.view.accessibility.AccessibilityEvent
import com.joker.defthand.feature.rule.api.model.RuleSettings
import kotlin.test.Test
import kotlin.test.assertEquals

/** 系统无障碍服务的空闲、匹配和诊断订阅回归测试。 */
class RuleServiceEventPolicyTest {
    /** 窗口状态与内容是引擎实际使用的全部事件。 */
    private val full = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

    /** 首次授权与关闭模式后的残留配置均不得订阅窗口或输入事件。 */
    @Test
    fun idleIgnoresDormantConsumers() {
        assertEquals(0, RuleServiceEventPolicy.eventTypes(RuleSettings(), false))
        val dormant = RuleSettings(enableA11yEventLog = true)
        assertEquals(0, RuleServiceEventPolicy.eventTypes(dormant, true))
    }

    /** 启用规则模式时保持跨应用跟踪，有有效规则才启用高频内容变化。 */
    @Test
    fun restoresMatchingAndStopsWhenRulesDisappear() {
        val settings = RuleSettings(enableAutomator = true)
        val state = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        assertEquals(state, RuleServiceEventPolicy.eventTypes(settings, false))
        assertEquals(full, RuleServiceEventPolicy.eventTypes(settings, true))
        assertEquals(state, RuleServiceEventPolicy.eventTypes(settings.copy(enableMatch = false), true))
        assertEquals(0, RuleServiceEventPolicy.eventTypes(settings.copy(enableAutomator = false), true))
    }

    /** 独立界面窗口只接收切换事件，事件窗口额外接收内容变化。 */
    @Test
    fun independentInspectorsSubscribeOnlyToRequiredEvents() {
        val activity = RuleSettings(enableActivityService = true)
        assertEquals(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, RuleServiceEventPolicy.eventTypes(activity, true))
        assertEquals(full, RuleServiceEventPolicy.eventTypes(RuleSettings(enableEventService = true), false))
        assertEquals(full, RuleServiceEventPolicy.eventTypes(activity.copy(enableEventService = true), false))
    }

    /** 事件日志与实时事件窗口无需匹配规则也能接收窗口内容。 */
    @Test
    fun diagnosticConsumersDoNotRequireMatching() {
        val settings = RuleSettings(enableAutomator = true, enableMatch = false)
        assertEquals(full, RuleServiceEventPolicy.eventTypes(settings.copy(enableEventService = true), false))
        assertEquals(full, RuleServiceEventPolicy.eventTypes(settings.copy(enableA11yEventLog = true), false))
    }
}
