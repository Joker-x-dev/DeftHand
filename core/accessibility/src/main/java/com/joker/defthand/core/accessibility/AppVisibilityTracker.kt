package com.joker.defthand.core.accessibility

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * 应用自身界面可见性。
 *
 * 规则引擎需要区分「用户正在操作本应用」与「用户在其他应用」两种场景，
 * 前者不应把本应用自身的界面变化当作规则输入。
 *
 * @author Joker.X
 */
object AppVisibilityTracker {

    /** 当前是否有本应用的界面处于前台。 */
    @Volatile
    var isVisible: Boolean = false
        private set

    private var startedCount = 0

    /**
     * 注册活动生命周期回调。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(object :
            Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount++
                isVisible = true
            }

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
                isVisible = startedCount > 0
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
