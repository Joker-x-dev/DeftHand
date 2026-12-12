package com.joker.defthand.feature.rule.impl.runtime.privilege

import android.content.ComponentName

/**
 * 特权服务查询钩子。
 *
 * 顶层活动与任务栈查询需要特权服务，但特权层属于可选通道，因此以可空钩子暴露：
 * 未连接特权服务时返回 null，规则引擎回退到无障碍事件推断。
 *
 * @author Joker.X
 */
object RulePrivilegeHooks {

    /** 顶层组件查询实现。 */
    var topCpnProvider: (() -> ComponentName?)? = null

    /** 自动化通道是否被其他应用占用。 */
    var otherUiAutomationRunningProvider: (() -> Boolean)? = null

    /**
     * 查询当前顶层组件。
     *
     * @return 顶层组件，特权服务不可用时返回 null
     * @author Joker.X
     */
    fun topCpn(): ComponentName? = runCatching { topCpnProvider?.invoke() }.getOrNull()

    /**
     * 判断 UiAutomation 是否被其他应用占用。
     *
     * @return 被占用时返回 true
     * @author Joker.X
     */
    fun isOtherUiAutomationRunning(): Boolean =
        runCatching { otherUiAutomationRunningProvider?.invoke() ?: false }.getOrDefault(false)
}
