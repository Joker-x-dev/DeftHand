package com.joker.defthand.core.service.window

import android.graphics.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 本应用悬浮窗区域登记。
 *
 * 触摸采集与回放需要区分「用户操作目标应用」与「点到了自己的悬浮窗」，
 * 因此所有悬浮窗在显示期间按屏幕坐标登记自身区域，窗口隐藏或销毁时注销。
 * [BaseWindowService] 默认自动登记与注销，内容尺寸与窗口尺寸不一致的窗口可自行上报。
 *
 * @author Joker.X
 */
object WindowBoundsRegistry {

    /** 区域键与屏幕坐标的映射，键为悬浮窗位置标识。 */
    private val _boundsFlow = MutableStateFlow<Map<String, Rect>>(emptyMap())

    /** 当前所有可见悬浮窗的屏幕区域。 */
    val boundsFlow: StateFlow<Map<String, Rect>> = _boundsFlow

    /**
     * 登记或更新某个悬浮窗的显示区域。
     *
     * @param key 悬浮窗位置标识
     * @param bounds 悬浮窗在屏幕上的显示区域
     * @author Joker.X
     */
    fun update(key: String, bounds: Rect) {
        _boundsFlow.value = _boundsFlow.value + (key to bounds)
    }

    /**
     * 注销某个悬浮窗的显示区域。
     *
     * 窗口关闭或隐藏后必须注销，否则该位置的真实触摸会被误判为自家界面而丢弃。
     *
     * @param key 悬浮窗位置标识
     * @author Joker.X
     */
    fun clear(key: String) {
        _boundsFlow.value = _boundsFlow.value - key
    }

    /**
     * 判断屏幕坐标是否落在本应用任一可见悬浮窗上。
     *
     * @param x 屏幕横坐标
     * @param y 屏幕纵坐标
     * @return 落在自家悬浮窗上时为 true
     * @author Joker.X
     */
    fun contains(x: Float, y: Float): Boolean =
        _boundsFlow.value.values.any { it.contains(x.toInt(), y.toInt()) }
}
