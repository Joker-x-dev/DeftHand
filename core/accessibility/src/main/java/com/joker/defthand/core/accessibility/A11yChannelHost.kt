package com.joker.defthand.core.accessibility

import android.content.Context
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * 无障碍通道宿主。
 *
 * 无障碍服务与特权自动化服务对外能力一致，统一由本接口描述。
 * 规则引擎实现本接口并提供给 [A11yRuntime]，其他模块只面向运行时门面调用。
 *
 * @author Joker.X
 */
interface A11yChannelHost {

    /** 当前执行通道。 */
    val channel: A11yChannel

    /** 通道宿主上下文，用于发起系统页面或返回应用；非界面宿主为 null。 */
    val hostContext: Context?
        get() = null

    /** 当前活跃窗口的根节点。 */
    val rootNode: AccessibilityNodeInfo?

    /** 当前全部窗口。 */
    val windows: List<AccessibilityWindowInfo>

    /**
     * 截取当前屏幕。
     *
     * @return 屏幕截图，失败时为 null
     * @author Joker.X
     */
    suspend fun capture(): Bitmap?

    /** 通道连接完成后的回调。 */
    fun onConnected()

    /** 亮屏后强制刷新顶层活动。 */
    fun onScreenForcedActive()

    /**
     * 关闭通道。
     *
     * @param detach 是否为局部关闭，局部关闭不会同步关闭执行通道开关
     * @author Joker.X
     */
    fun shutdownChannel(detach: Boolean)
}
