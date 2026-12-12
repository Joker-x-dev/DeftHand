package com.joker.defthand.feature.ai.impl.runtime.browser

import android.os.Handler
import android.os.Looper
import com.joker.defthand.core.navigation.NavigationService
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.navigation.AiNavigator

/**
 * 浏览器页面拉起入口。
 *
 * 工具导航网页后可以按设置打开浏览器页面，让用户看到 Agent 正在访问的页面。拉起携带本次运行的
 * 会话键，页面因此显示的就是该对话的共享页面，而不是手动浏览会话。
 * 拉起只投递到主线程，且仅在导航服务已绑定时生效；导航未就绪时静默跳过，
 * 不强行抢占用户当前界面。
 *
 * @author Joker.X
 */
internal object BrowserPageLauncher {

    /** 主线程 Handler。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * 拉起页面。
     *
     * @param sessionKey 浏览器会话键，取自当前运行的会话
     * @author Joker.X
     */
    fun requestOpen(sessionKey: String) {
        val key = sessionKey
        mainHandler.post {
            if (!NavigationService.isBound) return@post
            runCatching { AiNavigator.toBrowser(sessionKey = key) }
                .onFailure { failure -> AppLogger.d("浏览器页面拉起失败：" + failure.javaClass.simpleName) }
        }
    }
}
