package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.BuildConfig
import com.joker.defthand.core.automation.privilege.installPrivilegeBackDispatcher
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.core.sdk.analytics.UmengAnalytics
import com.joker.defthand.core.sdk.auth.QqAuthClient
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import javax.inject.Inject
import timber.log.Timber

/**
 * 平台基础引导器。
 *
 * 绑定全局反馈宿主所需的应用上下文，并完成日志、本地存储与三方 SDK 的初始化。
 * 这些能力被后续所有阶段依赖，必须最先执行。
 *
 * @param umengAnalytics 友盟统计封装
 * @param qqAuthClient QQ 授权客户端
 * @author Joker.X
 */
class PlatformBootstrapper @Inject constructor(
    private val umengAnalytics: UmengAnalytics,
    private val qqAuthClient: QqAuthClient,
) : AppBootstrapper {

    /**
     * 执行平台基础初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        // 全局 Snackbar、Dialog 与底部弹出层需要应用上下文解析字符串资源
        AppSnackbar.initialize(application)
        AppDialogState.initialize(application)
        AppBottomSheetState.initialize(application)

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        // 本地存储承载登录凭证、设置与运行时开关，后续状态水合都依赖它
        MMKVUtils.init(application)

        // 特权返回键能力注册到无障碍运行时，供全局返回动作优先使用
        installPrivilegeBackDispatcher()

        umengAnalytics.init(application)
        qqAuthClient.init(application)
    }
}
