package com.joker.defthand.core.designsystem.util.screen

import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.unit.IntSize
import com.joker.defthand.core.foundation.context.AppRuntimeContext

/**
 * 规则引擎使用的屏幕尺寸与命中范围判断。
 *
 * 位置表达式求值与点击坐标校验都需要真实屏幕尺寸，因此不依赖 Compose 窗口信息。
 *
 * @author Joker.X
 */
object ScreenMetrics {

    /**
     * 获取当前屏幕的真实像素尺寸。
     *
     * @return 屏幕宽高
     * @author Joker.X
     */
    fun getScreenSize(): IntSize {
        val windowManager =
            AppRuntimeContext.application.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            IntSize(bounds.width(), bounds.height())
        } else {
            val point = Point()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(point)
            IntSize(point.x, point.y)
        }
    }

    /**
     * 获取屏幕宽度。
     *
     * @return 屏幕宽度像素值
     * @author Joker.X
     */
    fun getScreenWidth(): Int = getScreenSize().width

    /**
     * 获取屏幕高度。
     *
     * @return 屏幕高度像素值
     * @author Joker.X
     */
    fun getScreenHeight(): Int = getScreenSize().height

    /**
     * 判断当前是否处于横屏。
     *
     * @return 横屏时为 true
     * @author Joker.X
     */
    fun isLandscape(): Boolean =
        AppRuntimeContext.application.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE

    /**
     * 判断屏幕当前是否处于锁屏状态。
     *
     * @return 锁屏时为 true
     * @author Joker.X
     */
    @Suppress("DEPRECATION")
    fun isScreenLock(): Boolean {
        val keyguardManager = AppRuntimeContext.application
            .getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return keyguardManager.inKeyguardRestrictedInputMode()
    }

    /**
     * 判断坐标是否落在屏幕范围内。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 坐标在屏幕内时为 true
     * @author Joker.X
     */
    fun inScreen(x: Float, y: Float): Boolean {
        val size = getScreenSize()
        return 0f <= x && 0f <= y && x <= size.width && y <= size.height
    }
}
