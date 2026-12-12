package com.joker.defthand.core.service.window

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.os.Bundle
import android.os.Process
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 悬浮窗进程级共享状态。
 *
 * 截图采集前需要临时隐藏全部悬浮窗，避免把悬浮窗本身拍进快照，
 * 因此以进程级开关协调各悬浮窗的 Compose 内容绘制。
 *
 * 本应用是否处于前台同样由本对象统一维护：后台被拉起的悬浮窗服务收不到后续生命周期回调，
 * 若各自记录初始状态会永久停留在「前台」而始终隐藏，故由 [Application] 启动时初始化一次并广播。
 *
 * @author Joker.X
 */
object WindowRuntime {

    /** 隐藏后等待重绘的时长，需覆盖至少一帧组合与绘制。 */
    private const val HIDDEN_REDRAW_DELAY_MILLIS = 64L

    private val _contentHiddenFlow = MutableStateFlow(false)

    /** 悬浮窗内容是否处于临时隐藏状态。 */
    val contentHiddenFlow: StateFlow<Boolean> = _contentHiddenFlow

    private val _appForegroundFlow = MutableStateFlow(true)

    /** 本应用是否处于前台，前台时全部悬浮窗隐藏以避免遮挡自身界面。 */
    val appForegroundFlow: StateFlow<Boolean> = _appForegroundFlow

    /**
     * 已启动的 Activity 数量，用于判断本应用是否在前台。
     *
     * 必须与 `onActivityStopped` 配对：若在 `onActivityResumed` 里自增、却在 `onActivityStopped`
     * 里自减，两者不是一对，计数会虚高且回不去，导致本应用被永久判定为前台，
     * 依赖该判定隐藏的悬浮窗与炫光会整段运行都不显示。
     */
    private var startedActivityCount = 0

    private var foregroundTrackingInitialized = false

    /** 当前存活悬浮窗数量。 */
    @Volatile
    var aliveCount = 0
        private set

    /**
     * 启动本应用前台状态跟踪。
     *
     * 由 [Application] 在启动时调用一次，保证任何悬浮窗服务创建时都能读到正确的当前状态。
     *
     * @param application 应用 Application 实例
     * @author Joker.X
     */
    fun initializeForegroundTracking(application: Application) {
        if (foregroundTrackingInitialized) return
        foregroundTrackingInitialized = true
        _appForegroundFlow.value = isProcessForeground(application)
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {

            /**
             * 任一 Activity 恢复即视为前台。
             *
             * @param activity 当前活动
             * @author Joker.X
             */
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                _appForegroundFlow.value = true
            }

            /**
             * 任一 Activity 停止后按剩余恢复数量判断前台状态。
             *
             * @param activity 当前活动
             * @author Joker.X
             */
            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                _appForegroundFlow.value = startedActivityCount > 0
            }

            /** 不关心的生命周期回调。 */
        override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            /** 不关心的生命周期回调。 */

            /** 不关心的生命周期回调。 */
            override fun onActivityPaused(activity: Activity) = Unit

            /** 不关心的生命周期回调。 */
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            /** 不关心的生命周期回调。 */
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /**
     * 判断本应用进程是否处于前台。
     *
     * 查询自身进程的重要性即可，无需跨进程信息，也不依赖额外权限。
     *
     * @param application 应用 Application 实例
     * @return 进程处于前台或未知时返回 true
     * @author Joker.X
     */
    private fun isProcessForeground(application: Application): Boolean {
        val manager = application.getSystemService(ActivityManager::class.java) ?: return true
        val pid = Process.myPid()
        val importance = manager.runningAppProcesses
            ?.firstOrNull { it.pid == pid }
            ?.importance
            ?: return true
        return importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    /**
     * 记录一个悬浮窗存活。
     *
     * @author Joker.X
     */
    fun onAlive() {
        aliveCount++
    }

    /**
     * 记录一个悬浮窗销毁。
     *
     * @author Joker.X
     */
    fun onDead() {
        if (aliveCount > 0) aliveCount--
    }

    /**
     * 在隐藏全部悬浮窗内容的前提下执行操作。
     *
     * 先置为隐藏并等待两帧重绘，执行完成后恢复，保证采集到的画面不含悬浮窗。
     *
     * @param block 需要执行的挂起操作
     * @return 操作返回值
     * @author Joker.X
     */
    suspend fun <T> withContentHidden(block: suspend () -> T): T {
        _contentHiddenFlow.value = true
        return try {
            // 等待 Compose 完成一帧透明重绘，再执行截图
            delay(HIDDEN_REDRAW_DELAY_MILLIS)
            block()
        } finally {
            _contentHiddenFlow.value = false
        }
    }
}
