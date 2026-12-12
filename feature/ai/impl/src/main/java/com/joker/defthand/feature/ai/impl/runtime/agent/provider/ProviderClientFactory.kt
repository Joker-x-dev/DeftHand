package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provider 客户端工厂。
 *
 * 调用点只依赖本工厂获取协议客户端，协议选择完全由 [AgentProviderRegistry] 按配置完成，
 * 工厂内不存在协议分支；新增协议通过注册新工厂实现，不影响既有调用点。
 *
 * 账号订阅通道（ChatGPT Codex、xAI Grok）在解析前需要把配置替换为订阅端点并注入订阅凭据，
 * 该步由订阅通道任务在调用本工厂之前完成；认证方式为订阅时仍要求已注册对应的协议实现。
 *
 * @param registry Provider 工厂注册表
 * @author Joker.X
 */
@Singleton
internal class ProviderClientFactory @Inject constructor(
    private val registry: AgentProviderRegistry,
) {

    /**
     * 按模型配置创建协议客户端。
     *
     * @param config 模型配置
     * @return 协议客户端
     * @throws IllegalStateException 协议类型未注册时
     * @author Joker.X
     */
    fun createClient(config: ModelConfig): AgentProviderClient = registry.createClient(config)

    /**
     * 判断配置是否使用账号订阅认证。
     *
     * @param config 模型配置
     * @return 认证方式为账号订阅时为 true
     * @author Joker.X
     */
    fun isSubscriptionAuth(config: ModelConfig): Boolean =
        ProviderAuthModes.isOAuth(config.authMode)

    /**
     * 返回已注册的协议类型集合。
     *
     * @return 已注册的协议类型集合
     * @author Joker.X
     */
    fun registeredProviderTypes(): Set<String> = registry.registeredProviderTypes()
}
