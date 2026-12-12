package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import java.util.concurrent.ConcurrentHashMap
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes

/**
 * Provider 工厂注册表实现。
 *
 * 以协议类型为键保存工厂，解析时不枚举协议分支，新增协议只需注册新的工厂；
 * 键在注册与解析两侧统一按去空白、小写规范化，避免配置大小写差异导致解析失败。
 * 同一协议再次注册会替换旧工厂，支持运行期替换实现。
 *
 * @author Joker.X
 */
internal class DefaultAgentProviderRegistry : AgentProviderRegistry {

    /** 已注册的工厂，键为规范化后的协议类型。 */
    private val factories = ConcurrentHashMap<String, AgentProviderFactory>()

    /**
     * 注册 Provider 工厂。
     *
     * @param providerType 协议类型，取值见 `ProviderTypes`
     * @param factory Provider 工厂
     * @throws IllegalArgumentException 协议类型为空时
     * @author Joker.X
     */
    override fun register(providerType: String, factory: AgentProviderFactory) {
        val key = normalize(providerType)
        require(key.isNotEmpty()) { "Provider 协议类型不能为空" }
        factories[key] = factory
    }

    /**
     * 注销 Provider 工厂。
     *
     * @param providerType 协议类型
     * @return 存在并移除时为 true
     * @author Joker.X
     */
    override fun unregister(providerType: String): Boolean =
        factories.remove(normalize(providerType)) != null

    /**
     * 按模型配置创建 Provider 客户端。
     *
     * @param config 模型配置
     * @return Provider 客户端
     * @throws IllegalStateException 协议类型未注册时
     * @author Joker.X
     */
    override fun createClient(config: ModelConfig): AgentProviderClient {
        val key = normalize(config.providerType)
        val factory = factories[key]
            ?: throw IllegalStateException("Provider 协议类型未注册：$key")
        return factory.createClient(config)
    }

    /**
     * 返回已注册的协议类型集合。
     *
     * @return 已注册的协议类型集合
     * @author Joker.X
     */
    override fun registeredProviderTypes(): Set<String> = factories.keys.toSet()

    /**
     * 规范化协议类型。
     *
     * @param providerType 协议类型
     * @return 去空白并转为小写后的协议类型
     * @author Joker.X
     */
    private fun normalize(providerType: String): String = providerType.trim().lowercase()
}
