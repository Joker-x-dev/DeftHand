package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.user.api.state.UserState
import javax.inject.Inject

/**
 * 全局状态水合引导器。
 *
 * 登录态、应用设置与 AI 设置都从本地存储水合，必须晚于存储初始化，
 * 并早于依赖它们的业务运行时。
 *
 * @param userState 全局用户状态
 * @param appSettingsState 应用设置状态
 * @param aiSettingsState AI 设置状态
 * @author Joker.X
 */
class SessionBootstrapper @Inject constructor(
    private val userState: UserState,
    private val appSettingsState: AppSettingsState,
    private val aiSettingsState: AiSettingsState,
) : AppBootstrapper {

    /**
     * 执行全局状态水合。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        userState.initialize()
        appSettingsState.initialize()
        aiSettingsState.initialize()
    }
}
