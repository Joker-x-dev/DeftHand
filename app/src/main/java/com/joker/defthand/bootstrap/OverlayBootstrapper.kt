package com.joker.defthand.bootstrap

import com.joker.defthand.feature.rule.impl.service.RuleOverlayController
import android.app.Application
import com.joker.defthand.core.foundation.scope.appScope
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * 悬浮窗与常驻通知引导器。
 *
 * 监听规则设置中的服务开关，按开关变化启停常驻状态通知与各类悬浮窗。
 * 前台服务在后台启动会被系统限制，启动失败时由 `MainActivity` 回到前台后再次同步。
 *
 * @author Joker.X
 */
class OverlayBootstrapper @Inject constructor() : AppBootstrapper {

    /**
     * 执行悬浮窗与常驻通知订阅。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        appScope.launch {
            RuleOverlayController.observe()
        }
    }
}
