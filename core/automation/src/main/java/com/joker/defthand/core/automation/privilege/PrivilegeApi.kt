package com.joker.defthand.core.automation.privilege

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 特权服务的输入注入能力。
 *
 * 规则引擎与录制模块只依赖这一组能力，不感知 Root、ADB 或 Shizuku 的具体实现。
 *
 * @author Joker.X
 */
interface PrivilegeInputInjector {

    /**
     * 注入一次点击。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param duration 按压时长，0 表示单击
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun tap(x: Float, y: Float, duration: Long = 0): Boolean

    /**
     * 注入一次滑动。
     *
     * @param startX 起点横坐标
     * @param startY 起点纵坐标
     * @param endX 终点横坐标
     * @param endY 终点纵坐标
     * @param duration 滑动时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, duration: Long): Boolean

    /**
     * 注入一次按键。
     *
     * @param keyCode 按键码
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun keyevent(keyCode: Int): Boolean
}

/** 当前进程所属用户 ID。 */
val currentUserId: Int by lazy { android.os.Process.myUserHandle().hashCode() }

/**
 * 特权服务连接状态。
 *
 * 顶层只读属性无法从外部写入，因此用对象持有可变 backing field，对外只暴露只读 Flow；
 * 连接建立与释放由业务域按各自需要驱动，本对象只承载状态。
 *
 * @author Joker.X
 */
object PrivilegeConnection {

    /** 当前可用的特权上下文，连接后写入、断开时置空。 */
    val flow: MutableStateFlow<PrivilegeContext?> = MutableStateFlow(null)

    /**
     * 更新特权上下文。
     *
     * @param context 特权上下文
     * @author Joker.X
     */
    fun update(context: PrivilegeContext?) {
        flow.value = context
    }
}

/** 当前可用的特权上下文，未连接时为空。 */
val privilegeContextFlow: StateFlow<PrivilegeContext?>
    get() = PrivilegeConnection.flow

/**
 * 读取节点的屏幕边界。
 *
 * 使用公开 API 避免依赖隐藏方法，调用方只在需要时读取一次。
 *
 * @return 节点在屏幕中的边界
 * @author Joker.X
 */
val AccessibilityNodeInfo.boundsInScreen: Rect
    get() = Rect().also { getBoundsInScreen(it) }

/**
 * 将特权返回键能力注册到无障碍运行时。
 *
 * 特权通道连接后由平台引导阶段调用一次，无障碍运行时据此优先使用特权返回键。
 *
 * @author Joker.X
 */
fun installPrivilegeBackDispatcher() {
    com.joker.defthand.core.accessibility.A11yRuntime.privilegeBackDispatcher = {
        privilegeContextFlow.value?.keyevent(android.view.KeyEvent.KEYCODE_BACK) == true
    }
}
