package com.joker.defthand.feature.rule.api.service

import android.accessibilityservice.GestureDescription
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 规则动作的手势与坐标上报宿主。
 *
 * 动作模型只描述要做什么，真正的派发与上报由运行期实现注册进来，
 * 模型层因此不依赖无障碍服务与悬浮窗服务。
 *
 * @author Joker.X
 */
object RuleGestureHost {

    /** 手势派发实现，未注册时动作视为失败。 */
    var dispatchGesture: ((GestureDescription) -> Boolean)? = null

    /** 节点位置上报实现。 */
    var addNodePosition: ((AccessibilityNodeInfo) -> Unit)? = null

    /** 坐标位置上报实现。 */
    var addXyPosition: ((Float, Float) -> Unit)? = null

    /** 滑动位置上报实现。 */
    var addSwipePosition: ((Float, Float, Float, Float, Long) -> Unit)? = null
}
