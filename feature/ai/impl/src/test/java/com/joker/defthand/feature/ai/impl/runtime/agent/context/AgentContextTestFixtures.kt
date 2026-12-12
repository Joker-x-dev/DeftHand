package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 上下文层测试替身与数据构造。
 *
 * 模型请求以本地假实现替换，测试不访问真实网络；构造的会话内容按 Token 估算放大，保证压缩后有可见缩减。
 *
 * @author Joker.X
 */

/**
 * 构造模型配置。
 *
 * @param contextWindow 上下文窗口，未知时为 null
 * @param autoCompactionEnabled 是否启用自动压缩
 * @return 模型配置
 * @author Joker.X
 */
internal fun contextConfig(
    contextWindow: Int? = 4_000,
    autoCompactionEnabled: Boolean = true,
): ModelConfig = ModelConfig(
    baseUrl = "https://api.example.com",
    apiKey = "sk-test",
    model = "test-model",
    systemPrompt = "系统提示",
    contextWindow = contextWindow,
    autoCompactionEnabled = autoCompactionEnabled,
)

/**
 * 构造用户消息。
 *
 * @param text 正文
 * @return 用户消息
 * @author Joker.X
 */
internal fun contextUser(text: String): ConversationMessage = ConversationMessage(
    role = AgentMessageRoles.USER,
    content = text,
)

/**
 * 构造助手消息。
 *
 * @param text 正文
 * @return 助手消息
 * @author Joker.X
 */
internal fun contextAssistant(text: String): ConversationMessage = ConversationMessage(
    role = AgentMessageRoles.ASSISTANT,
    content = text,
)

/**
 * 构造发起工具调用的助手消息。
 *
 * @param callId 工具调用标识
 * @param name 工具名
 * @return 助手消息
 * @author Joker.X
 */
internal fun contextToolCallAssistant(
    callId: String,
    name: String = "tap",
): ConversationMessage = ConversationMessage(
    role = AgentMessageRoles.ASSISTANT,
    toolCallsJson = buildJsonArray {
        add(
            buildJsonObject {
                put("id", callId)
                put("type", "function")
                put(
                    "function",
                    buildJsonObject {
                        put("name", name)
                        put("arguments", "{}")
                    },
                )
            },
        )
    }.toString(),
)

/**
 * 构造工具结果消息。
 *
 * @param callId 关联的工具调用标识
 * @param text 结果正文
 * @return 工具结果消息
 * @author Joker.X
 */
internal fun contextToolResult(
    callId: String,
    text: String,
): ConversationMessage = ConversationMessage(
    role = AgentMessageRoles.TOOL,
    content = text,
    toolCallId = callId,
)

/**
 * 构造可显著缩减上下文的长文本。
 *
 * @param prefix 文本前缀
 * @return 长文本
 * @author Joker.X
 */
internal fun contextLongText(prefix: String): String = (prefix + "执行步骤与真实结果记录").repeat(24)

/**
 * 上下文测试用假 Provider 客户端。
 *
 * @param summary 摘要响应正文
 * @param failure 请求时抛出的异常
 * @param usage 请求过程中上报的用量
 * @author Joker.X
 */
internal class FakeContextProviderClient(
    private val summary: String = "摘要正文",
    private val failure: Exception? = null,
    private val usage: AgentTokenUsage? = null,
) : AgentProviderClient {

    /** 最近一次请求。 */
    var lastRequest: ProviderRequest? = null

    /** 协议类型。 */
    override val providerType: String = "fake"

    /** 协议能力。 */
    override val capabilities: AgentProviderCapabilities =
        AgentProviderCapabilities(endpointKind = AgentEndpointKind.CHAT_COMPLETIONS)

    /**
     * 返回固定的摘要响应。
     *
     * @param request 模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 模型响应
     * @author Joker.X
     */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        lastRequest = request
        failure?.let { throw it }
        usage?.let { value -> onEvent(ProviderEvent.Usage(value, value.contextTokens ?: value.inputTokens)) }
        return ProviderResponse(
            assistantMessage = buildJsonObject {
                put("role", AgentMessageRoles.ASSISTANT)
                put("content", summary)
                put("finish_reason", "stop")
            },
        )
    }
}

/**
 * 返回固定客户端的 Provider 注册表替身。
 *
 * @param client 固定客户端
 * @author Joker.X
 */
internal class FakeContextProviderRegistry(
    private val client: AgentProviderClient,
) : AgentProviderRegistry {

    /** 注册工厂不参与上下文测试。 */
    override fun register(providerType: String, factory: AgentProviderFactory) = Unit

    /** 注销工厂不参与上下文测试。 */
    override fun unregister(providerType: String): Boolean = false

    /** 返回固定客户端。 */
    override fun createClient(config: ModelConfig): AgentProviderClient = client

    /** 返回协议类型集合。 */
    override fun registeredProviderTypes(): Set<String> = setOf(client.providerType)
}

/**
 * 构造上下文会话。
 *
 * @param client 假 Provider 客户端
 * @return 上下文会话
 * @author Joker.X
 */
internal fun newContextSession(
    client: AgentProviderClient = FakeContextProviderClient(),
): AgentContextSession {
    val estimator = AgentContextTokenEstimator()
    val summarizer = AgentContextSummarizer(ProviderClientFactory(FakeContextProviderRegistry(client)))
    val compactor = AgentContextCompactor(summarizer, estimator)
    return AgentContextSession(compactor, AgentContextSnapshotCodec(), estimator)
}
