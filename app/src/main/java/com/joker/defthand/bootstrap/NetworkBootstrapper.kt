package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.core.permission.SystemEntry
import com.joker.defthand.core.network.interceptor.AuthGateway
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.feature.system.api.navigation.SystemNavigator
import javax.inject.Inject

/**
 * 网络与会话入口引导器。
 *
 * 向请求结果处理器注入认证网关，并注册系统能力跳转动作，
 * 使 `core` 只持有接口而不感知认证与系统模块。
 *
 * @param authGateway 认证网关
 * @author Joker.X
 */
class NetworkBootstrapper @Inject constructor(
    private val authGateway: AuthGateway,
) : AppBootstrapper {

    /**
     * 执行网络与会话入口初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        SystemEntry.register(
            toPrivilegeService = { SystemNavigator.toPrivilegeService() },
            toPermissionCenter = { SystemNavigator.toPermissionCenter() },
        )
        // 令牌刷新、登出与登录页跳转统一经认证网关处理
        ResultHandler.init(authGateway)
    }
}
