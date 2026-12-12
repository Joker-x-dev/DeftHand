package com.joker.defthand.core.accessibility

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 无障碍根节点提供者。
 *
 * `core` 无法直接引用规则域的运行时，因此由无障碍运行时在启动时注册取值回调，
 * 通用输入能力通过本提供者读取当前活动窗口根节点。
 *
 * @author Joker.X
 */
object A11yRootProvider {

    /** 根节点取值回调，由无障碍运行时注册。 */
    @Volatile
    var provider: (() -> AccessibilityNodeInfo?)? = null

    /**
     * 读取当前活动窗口根节点。
     *
     * @return 根节点，未注册或当前无窗口时为 null
     * @author Joker.X
     */
    fun root(): AccessibilityNodeInfo? = provider?.invoke()
}
