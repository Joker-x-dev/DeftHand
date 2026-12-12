package com.joker.defthand.core.accessibility

import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.StateFlow

/**
 * 无障碍窗口宿主。
 *
 * 悬浮窗需要挂到无障碍服务的窗口管理器上，服务作为实现注册到运行时，
 * 业务模块只依赖本契约，不感知具体服务类型。
 *
 * @author Joker.X
 */
interface A11yWindowHost {

    /** 宿主上下文，用于构造悬浮窗视图。 */
    val context: android.content.Context

    /** 服务运行状态。 */
    val running: StateFlow<Boolean>

    /**
     * 添加悬浮窗。
     *
     * @param view 悬浮窗视图
     * @param params 窗口参数
     * @return 添加成功时为 true
     * @author Joker.X
     */
    fun addWindow(view: View, params: WindowManager.LayoutParams): Boolean

    /**
     * 更新悬浮窗布局。
     *
     * @param view 悬浮窗视图
     * @param params 窗口参数
     * @author Joker.X
     */
    fun updateWindow(view: View, params: WindowManager.LayoutParams)

    /**
     * 移除悬浮窗。
     *
     * @param view 悬浮窗视图
     * @author Joker.X
     */
    fun removeWindow(view: View)
}
