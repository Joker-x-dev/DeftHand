package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okhttp3.OkHttpClient
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProvider

/**
 * 内置服务商可创建性测试。
 *
 * 设置页选中任一内置服务商都必须能解析出协议客户端；任何一个条目解析失败都会让用户
 * 在选择服务商后无法发起请求。
 *
 * @author Joker.X
 */
private fun testAuthorizer() = SubscriptionRequestAuthorizer(com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionCredentialSessions(com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionOAuthClient(OkHttpClient())))

class BuiltinProviderCreationTest {

    /** 全部内置服务商都能创建协议客户端。 */
    @Test
    fun `全部内置服务商都能创建协议客户端`() {
        val registry = registry()
        assertEquals(15, BuiltinProviders.PROVIDERS.size)
        BuiltinProviders.PROVIDERS.forEach { builtin ->
            val client = registry.createClient(config(builtin))
            assertEquals(
                builtin.endpointKind,
                client.capabilities.endpointKind,
                "服务商 ${builtin.id} 的端点形态不一致",
            )
            assertTrue(client.providerType.isNotBlank())
        }
    }

    /** 内置服务商的协议类型全部完成注册。 */
    @Test
    fun `内置服务商协议类型全部注册`() {
        val registered = registry().registeredProviderTypes()
        BuiltinProviders.PROVIDERS.forEach { builtin ->
            assertTrue(
                builtin.providerType.trim().lowercase() in registered,
                "服务商 ${builtin.id} 的协议类型未注册",
            )
        }
    }

    /** 端点形态与 OpenAI 兼容端点配置一致。 */
    @Test
    fun `端点形态与 OpenAI 兼容端点配置一致`() {
        BuiltinProviders.PROVIDERS.forEach { builtin ->
            val expected = when (builtin.endpointKind) {
                AgentEndpointKind.RESPONSES -> OpenAiEndpointMode.RESPONSES
                else -> OpenAiEndpointMode.CHAT_COMPLETIONS
            }
            assertEquals(expected, builtin.openAiEndpointMode)
        }
    }

    /** 构造与宿主一致的 Provider 注册表。 */
    private fun registry(): AgentProviderRegistry {
        val agentHttpClient = AgentHttpClient(OkHttpClient())
        return AgentProviderModule.provideAgentProviderRegistry(
            openAiCompatibleFactory = OpenAiCompatibleProviderFactory(
                OpenAiChatCompletionsProvider(agentHttpClient, testAuthorizer()),
                OpenAiResponsesProvider(agentHttpClient, testAuthorizer()),
            ),
            anthropicFactory = AnthropicProviderFactory(AnthropicMessagesProvider(agentHttpClient)),
            geminiFactory = GeminiProviderFactory(GeminiInteractionsProvider(agentHttpClient), GeminiGenerateContentProvider(agentHttpClient)),
            localAgentProviderFactory = LocalAgentProviderFactory(
                LocalAgentProviderClient(FakeLocalAgentEngine()),
            ),
        )
    }


    /** 按内置目录项构造模型配置。 */
    private fun config(builtin: BuiltinProvider): ModelConfig = ModelConfig(
        providerId = builtin.id,
        providerName = builtin.name,
        providerType = builtin.providerType,
        providerSourceType = builtin.providerSourceType,
        baseUrl = builtin.baseUrl,
        apiKey = "key",
        model = "model",
        systemPrompt = builtin.defaultSystemPrompt,
        openAiEndpointMode = builtin.openAiEndpointMode,
        geminiEndpointMode = builtin.geminiEndpointMode,
    )
}
