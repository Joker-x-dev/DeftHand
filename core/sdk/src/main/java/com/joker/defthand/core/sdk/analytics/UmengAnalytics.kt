package com.joker.defthand.core.sdk.analytics

import android.app.Activity
import android.content.Context
import com.joker.defthand.core.sdk.BuildConfig
import com.joker.defthand.core.sdk.SdkConfig
import com.umeng.analytics.MobclickAgent
import com.umeng.commonsdk.UMConfigure
import com.umeng.umcrash.UMCrash
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 友盟统计与应用性能监控封装。
 *
 * 收敛 SDK 初始化与页面会话上报。业务侧只依赖本类，不直接引用 `com.umeng.` 类型。
 *
 * @author Joker.X
 */
@Singleton
class UmengAnalytics @Inject constructor() {

    /** 是否已初始化，避免重复初始化。 */
    private var initialized = false

    /**
     * 初始化友盟 SDK（统计 + 应用性能监控）。
     *
     * 先预初始化（不采集设备信息，不影响冷启动），再正式初始化。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    fun init(context: Context) {
        if (initialized) return

        if (BuildConfig.SDK_LOG) {
            // 保留崩溃上报，同时让异常继续传递到 Debug 崩溃详情页
            UMCrash.enableKillProcessAfterCrash(false)
            UMConfigure.setLogEnabled(true)
        }

        UMConfigure.preInit(context, SdkConfig.UMENG_APP_KEY, SdkConfig.UMENG_CHANNEL)
        UMConfigure.init(
            context,
            SdkConfig.UMENG_APP_KEY,
            SdkConfig.UMENG_CHANNEL,
            UMConfigure.DEVICE_TYPE_PHONE,
            "",
        )

        initialized = true
    }

    /**
     * 页面上报会话开始。
     *
     * @param activity 当前 Activity
     * @author Joker.X
     */
    fun onResume(activity: Activity) {
        MobclickAgent.onResume(activity)
    }

    /**
     * 页面上报会话结束。
     *
     * @param activity 当前 Activity
     * @author Joker.X
     */
    fun onPause(activity: Activity) {
        MobclickAgent.onPause(activity)
    }
}
