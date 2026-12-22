package com.joker.defthand.core.accessibility

import android.accessibilityservice.GestureDescription
import android.accessibilityservice.AccessibilityService.GestureResultCallback

/**
 * 无障碍手势执行能力。
 *
 * 系统无障碍服务的手势方法为 final，无法通过接口覆盖，因此由服务在连接时注册实现。
 *
 * @author Joker.X
 */
interface A11yGesturePerformer {

    /** 所属通道宿主，解绑时据此判断执行者是否仍属于当前实例。 */
    val host: A11yChannelHost

    /**
     * 执行系统全局动作。
     *
     * @param action 全局动作标识
     * @return 执行成功时为 true
     * @author Joker.X
     */
    fun performGlobalAction(action: Int): Boolean

    /**
     * 派发手势。
     *
     * @param gesture 手势描述
     * @return 派发成功时为 true
     * @author Joker.X
     */
    fun dispatchGesture(gesture: GestureDescription): Boolean

    /**
     * 派发手势并监听完成结果。
     *
     * 默认实现忽略回调直接派发，支持回调的宿主应覆盖此方法。
     *
     * @param gesture 手势描述
     * @param callback 手势结果回调
     * @return 派发成功时为 true
     * @author Joker.X
     */
    fun dispatchGesture(gesture: GestureDescription, callback: GestureResultCallback?): Boolean =
        dispatchGesture(gesture)
}
