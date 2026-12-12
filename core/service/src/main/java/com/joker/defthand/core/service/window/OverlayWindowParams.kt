package com.joker.defthand.core.service.window

import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager

/**
 * 无交互浮层窗口参数。
 *
 * 轨迹、标记等只做绘制、不接收触摸的浮层共用同一组标志：不获焦、不接收触摸、
 * 覆盖系统栏并允许超出屏幕范围。窗口尺寸按浮层形态选择，避免各处重复拼装标志位。
 *
 * @author Joker.X
 */
object OverlayWindowParams {

    /** 绘制浮层共用标志：不可获焦、不接收触摸、不考虑触摸分发、覆盖系统栏。 */
    private const val OVERLAY_FLAGS =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    /**
     * 全屏绘制浮层参数。
     *
     * 窗口铺满屏幕，由内容自行按屏幕坐标绘制。
     *
     * @param windowType 窗口类型；默认普通应用浮层，无障碍承载的浮层传
     * `TYPE_ACCESSIBILITY_OVERLAY`，可在不需要悬浮窗权限的前提下覆盖状态栏
     * @return 窗口参数
     * @author Joker.X
     */
    fun fullScreen(
        windowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    ): WindowManager.LayoutParams = base(
        width = WindowManager.LayoutParams.MATCH_PARENT,
        height = WindowManager.LayoutParams.MATCH_PARENT,
        windowType = windowType,
    )

    /**
     * 按内容尺寸绘制浮层参数。
     *
     * 窗口大小随内容变化，用于逐点独立成窗的标记浮层。
     *
     * @param windowType 窗口类型；默认普通应用浮层
     * @return 窗口参数
     * @author Joker.X
     */
    fun wrapContent(
        windowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    ): WindowManager.LayoutParams = base(
        width = WindowManager.LayoutParams.WRAP_CONTENT,
        height = WindowManager.LayoutParams.WRAP_CONTENT,
        windowType = windowType,
    )

    /**
     * 构建基础窗口参数。
     *
     * @param width 窗口宽度
     * @param height 窗口高度
     * @param windowType 窗口类型
     * @return 窗口参数
     * @author Joker.X
     */
    private fun base(
        width: Int,
        height: Int,
        windowType: Int,
    ): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width,
            height,
            windowType,
            OVERLAY_FLAGS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            allowBeyondSafeArea()
        }
}

/**
 * 让浮层窗口铺满整屏，不受系统栏与刘海安全区约束。
 *
 * 默认浮层会被状态栏、导航栏与刘海安全区内缩，导致绘制内容到不了屏幕边缘、
 * 居中基准也随内缩区域偏移；关闭 Insets 适配并允许覆盖刘海后，窗口才真正铺满全屏。
 *
 * @author Joker.X
 */
fun WindowManager.LayoutParams.allowBeyondSafeArea() {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        // Android 11+ 支持显式声明不适配任何 Insets
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
}
