package com.joker.defthand.feature.ai.impl.runtime.agent

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes

/**
 * Provider 协议客户端与工厂注册表契约。
 *
 * Provider 通过注册表按协议类型动态解析，调用方只依赖 [AgentProviderRegistry.createClient]，
 * 不在调用点枚举协议分支；新增协议只需注册新的 [AgentProviderFactory]，支持运行时注册与注销。
 * 具体请求编解码、网络访问与流式解析由 Provider 实现方承担。
 *
 * Provider 协议客户端以实现方的协议类型与请求能力标识自身，注册表按这两项解析。
 *
 * @author Joker.X
 */
internal interface AgentProviderClient {

    /** 协议类型，取值见 `ProviderTypes`。 */
    val providerType: String

    /** 当前协议支持的请求能力。 */
    val capabilities: AgentProviderCapabilities

    /**
     * 执行一次模型请求。
     *
     * 请求按协议编码后发送给服务商，流式响应通过 [onEvent] 逐块回传；取消与暂停由 [runControl] 决定，
     * 请求结束后返回归一化的助手消息。失败以异常上抛，不占用响应分支。
     *
     * @param request 协议无关的模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 归一化后的模型响应
     * @throws IllegalStateException 服务商请求失败时，异常携带失败原因码与是否可重试标记
     * @author Joker.X
     */
    fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit = {},
    ): ProviderResponse
}

/**
 * Provider 协议能力声明。
 *
 * @param endpointKind 请求端点形态
 * @param streamingText 是否支持正文流式输出
 * @param streamingToolCalls 是否支持工具调用参数流式输出
 * @param imageInput 是否支持图片输入
 * @param toolResultImages 是否支持把工具结果图片回传模型
 * @param strictTools 是否强制严格工具 Schema
 * @param parallelToolCalls 是否支持并行工具调用
 * @author Joker.X
 */
internal data class AgentProviderCapabilities(
    val endpointKind: AgentEndpointKind,
    val streamingText: Boolean = true,
    val streamingToolCalls: Boolean = false,
    val imageInput: Boolean = false,
    val toolResultImages: Boolean = false,
    val strictTools: Boolean = false,
    val parallelToolCalls: Boolean = false,
)


/**
 * Provider 客户端工厂契约。
 *
 * @author Joker.X
 */
internal fun interface AgentProviderFactory {

    /**
     * 按模型配置创建 Provider 客户端。
     *
     * @param config 模型配置
     * @return Provider 客户端
     * @author Joker.X
     */
    fun createClient(config: ModelConfig): AgentProviderClient
}

/**
 * Provider 工厂注册表契约。
 *
 * 注册表以协议类型为键保存工厂，解析时不依赖协议分支；同一协议可被替换或注销。
 *
 * @author Joker.X
 */
internal interface AgentProviderRegistry {

    /**
     * 注册 Provider 工厂。
     *
     * @param providerType 协议类型，取值见 `ProviderTypes`
     * @param factory Provider 工厂
     * @author Joker.X
     */
    fun register(providerType: String, factory: AgentProviderFactory)

    /**
     * 注销 Provider 工厂。
     *
     * @param providerType 协议类型
     * @return 存在并移除时为 true
     * @author Joker.X
     */
    fun unregister(providerType: String): Boolean

    /**
     * 按模型配置创建 Provider 客户端。
     *
     * @param config 模型配置
     * @return Provider 客户端
     * @throws IllegalStateException 协议类型未注册时
     * @author Joker.X
     */
    fun createClient(config: ModelConfig): AgentProviderClient

    /**
     * 返回已注册的协议类型集合。
     *
     * @return 已注册的协议类型集合
     * @author Joker.X
     */
    fun registeredProviderTypes(): Set<String>
}
