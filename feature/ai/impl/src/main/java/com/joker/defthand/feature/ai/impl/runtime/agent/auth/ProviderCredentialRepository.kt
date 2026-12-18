package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderCredentialBinding
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.core.state.di.ApplicationScope
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 订阅账号登录仓库。
 *
 * 页面与后台模型同步只依赖本入口访问账号、发起登录、取消、断开与解析访问令牌；凭据会话与加密存储
 * 由 AI 领域实现层维护。
 *
 * @param sessions 订阅凭据会话
 */
@Singleton
class ProviderCredentialRepository @Inject constructor(
    private val sessions: SubscriptionCredentialSessions,
) {

    /**
     * 读取账号摘要。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @return 账号摘要
     */
    fun account(providerId: String, authMode: String): ProviderAccountSummary? =
        sessions.account(providerId, authMode)

    /**
     * 读取凭据绑定。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @return 凭据绑定
     */
    fun binding(providerId: String, authMode: String): ProviderCredentialBinding = sessions.binding(providerId, authMode)

    /**
     * 判断绑定是否仍有效。
     *
     * @param binding 凭据绑定
     * @return 仍有效时为 true
     */
    fun isCurrent(binding: ProviderCredentialBinding): Boolean = sessions.isCurrent(binding)

    /**
     * 发起账号登录。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 取消入口
     * @param onPrompt 授权提示回调
     * @return 账号摘要
     */
    fun login(
        providerId: String,
        authMode: String,
        controller: AgentRunControl,
        onPrompt: (ProviderLoginPrompt) -> Unit,
    ): ProviderAccountSummary = sessions.login(providerId, authMode, controller, onPrompt)

    /**
     * 解析可用访问令牌。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 取消入口
     * @param rejectedAccessToken 被拒绝的访问令牌
     * @return 有效访问令牌
     */
    fun accessToken(
        providerId: String,
        authMode: String,
        controller: AgentRunControl,
        rejectedAccessToken: String? = null,
    ): String = sessions.accessToken(providerId, authMode, controller, rejectedAccessToken)

    /**
     * 断开账号登录。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 取消入口
     * @return 远端撤销结果
     */
    fun disconnect(providerId: String, authMode: String, controller: AgentRunControl): Boolean? =
        sessions.disconnect(providerId, authMode, controller)

    /**
     * 删除连接凭据。
     *
     * @param providerId 连接标识
     */
    fun forget(providerId: String) = sessions.forget(providerId)
}
