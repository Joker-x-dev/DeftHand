package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okhttp3.OkHttpClient
import org.junit.Test

/**
 * 端侧协议注册测试。
 *
 * 端侧协议类型必须在宿主注册表中解析到端侧实现；缺失注册会让端侧模型在创建客户端时直接失败。
 *
 * @author Joker.X
 */
private fun testAuthorizer() = SubscriptionRequestAuthorizer(com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionCredentialSessions(com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionOAuthClient(OkHttpClient())))

class LocalAgentProviderRegistrationTest {

    /** 端侧协议类型已注册且解析到端侧客户端。 */
    @Test
    fun `端侧协议类型已注册并可创建客户端`() {
        val registry = registry()
        assertTrue(ProviderTypes.LOCAL in registry.registeredProviderTypes())
        val client = registry.createClient(
            ModelConfig(
                providerType = ProviderTypes.LOCAL,
                baseUrl = "",
                apiKey = "",
                model = "gemma",
                systemPrompt = "",
            ),
        )
        assertEquals(ProviderTypes.LOCAL, client.providerType)
        assertEquals(AgentEndpointKind.LOCAL, client.capabilities.endpointKind)
    }

    /** 构造与宿主一致的 Provider 注册表。 */
    private fun registry() = AgentProviderModule.provideAgentProviderRegistry(
        openAiCompatibleFactory = OpenAiCompatibleProviderFactory(
            OpenAiChatCompletionsProvider(AgentHttpClient(OkHttpClient()), testAuthorizer()),
            OpenAiResponsesProvider(AgentHttpClient(OkHttpClient()), testAuthorizer()),
        ),
        anthropicFactory = AnthropicProviderFactory(
            AnthropicMessagesProvider(AgentHttpClient(OkHttpClient())),
        ),
        geminiFactory = GeminiProviderFactory(
            GeminiInteractionsProvider(AgentHttpClient(OkHttpClient())),
            GeminiGenerateContentProvider(AgentHttpClient(OkHttpClient())),
        ),
        localAgentProviderFactory = LocalAgentProviderFactory(
            LocalAgentProviderClient(FakeLocalAgentEngine()),
        ),
    )
}
