package com.joker.defthand.feature.rule.impl.service

import android.view.accessibility.AccessibilityEvent
import com.joker.defthand.feature.rule.api.model.RuleSettings

/** 系统无障碍服务的事件订阅策略；窗口、手势和截图能力独立于事件订阅。 */
internal object RuleServiceEventPolicy {
    /** 规则引擎消费的窗口状态与窗口内容事件。 */
    const val WINDOW_EVENTS = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

    /**
     * 根据规则与日志需求计算系统订阅。
     * @param settings 当前规则配置
     * @param hasRules 是否存在应用规则或全局规则
     * @return 系统无障碍事件掩码
     */
    fun eventTypes(settings: RuleSettings, hasRules: Boolean): Int = when {
        settings.enableEventService -> WINDOW_EVENTS
        !settings.enableAutomator && settings.enableActivityService -> AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        !settings.enableAutomator -> 0
        (settings.enableMatch && hasRules) || settings.enableA11yEventLog -> WINDOW_EVENTS
        // 规则模式需要跟踪跨应用切换，即使当前页面没有匹配规则。
        else -> AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
    }
}
