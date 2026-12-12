package com.joker.defthand.feature.rule.impl.runtime.privilege

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityServiceInfoHidden
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.automation.privilege.toHidden
import com.joker.defthand.core.automation.privilege.toPublic
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.feature.rule.impl.service.RuleServiceEventPolicy
import com.joker.defthand.core.foundation.util.AndroidTargetCompat

/**
 * 构造 UiAutomation 使用的无障碍服务信息。
 *
 * 事件掩码按规则引擎需求提供，窗口标志和能力沿用服务清单声明。
 *
 * @return 无障碍服务信息
 * @author Joker.X
 */
fun createUiAutomationServiceInfo(): AccessibilityServiceInfo {
    val application = AppRuntimeContext.application
    val componentName = ComponentName(application, RuleAccessibilityService::class.java)
    val resolveInfo = ResolveInfo().apply {
        serviceInfo = application.packageManager.getServiceInfo(
            componentName,
            PackageManager.GET_META_DATA,
        )
    }
    val rawInfo = AccessibilityServiceInfoHidden(resolveInfo, application).toPublic
    return AccessibilityServiceInfo().apply {
        // 特权通道自行消费窗口事件，不继承系统服务的空闲订阅。
        eventTypes = RuleServiceEventPolicy.WINDOW_EVENTS
        feedbackType = rawInfo.feedbackType
        flags = rawInfo.flags or AccessibilityServiceInfoHidden.FLAG_FORCE_DIRECT_BOOT_AWARE
        toHidden.setCapabilities(rawInfo.capabilities)
        notificationTimeout = rawInfo.notificationTimeout
        if (AndroidTargetCompat.UPSIDE_DOWN_CAKE) {
            toHidden.setAccessibilityTool(true)
        }
    }
}
