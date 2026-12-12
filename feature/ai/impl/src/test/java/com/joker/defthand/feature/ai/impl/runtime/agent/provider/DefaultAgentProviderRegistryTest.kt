package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import org.junit.Test

/**
 * Provider 工厂注册表测试。
 *
 * 协议解析必须按注册结果进行，注册与解析两侧的键规范化不一致会让配置无法解析；
 * 未注册协议必须显式失败，不能静默回落到其它协议。
 *
 * @author Joker.X
 */
class DefaultAgentProviderRegistryTest {

    /** 注册后按协议类型解析出对应客户端。 */
    @Test
    fun `按注册结果解析客户端`() {
        val registry = DefaultAgentProviderRegistry()
        val client = FakeClient(ProviderTypes.OPENAI_COMPATIBLE)
        registry.register(ProviderTypes.OPENAI_COMPATIBLE) { client }
        assertSame(client, registry.createClient(config(ProviderTypes.OPENAI_COMPATIBLE)))
        assertEquals(setOf(ProviderTypes.OPENAI_COMPATIBLE), registry.registeredProviderTypes())
    }

    /** 协议类型的空白与大小写在注册与解析两侧统一规范化。 */
    @Test
    fun `协议类型规范化后解析`() {
        val registry = DefaultAgentProviderRegistry()
        val client = FakeClient(ProviderTypes.CUSTOM)
        registry.register("  CUSTOM  ") { client }
        assertSame(client, registry.createClient(config(" Custom ")))
    }

    /** 同一协议重新注册时替换旧工厂。 */
    @Test
    fun `重复注册替换旧工厂`() {
        val registry = DefaultAgentProviderRegistry()
        val first = FakeClient(ProviderTypes.CUSTOM)
        val second = FakeClient(ProviderTypes.CUSTOM)
        registry.register(ProviderTypes.CUSTOM) { first }
        registry.register(ProviderTypes.CUSTOM) { second }
        assertSame(second, registry.createClient(config(ProviderTypes.CUSTOM)))
    }

    /** 未注册协议显式失败。 */
    @Test
    fun `未注册协议显式失败`() {
        val registry = DefaultAgentProviderRegistry()
        assertFailsWith<IllegalStateException> {
            registry.createClient(config(ProviderTypes.ANTHROPIC))
        }
        assertTrue(registry.registeredProviderTypes().isEmpty())
    }

    /** 注销返回是否命中已注册协议。 */
    @Test
    fun `注销返回是否命中`() {
        val registry = DefaultAgentProviderRegistry()
        registry.register(ProviderTypes.CUSTOM) { FakeClient(ProviderTypes.CUSTOM) }
        assertTrue(registry.unregister("custom"))
        assertTrue(!registry.unregister("custom"))
    }

    /** 空白协议类型拒绝注册。 */
    @Test
    fun `空白协议类型拒绝注册`() {
        val registry = DefaultAgentProviderRegistry()
        assertFailsWith<IllegalArgumentException> {
            registry.register("   ") { FakeClient(ProviderTypes.CUSTOM) }
        }
    }

    /** 构造只带协议类型的模型配置。 */
    private fun config(providerType: String): ModelConfig = ModelConfig(
        providerType = providerType,
        baseUrl = "https://example.com/v1",
        apiKey = "key",
        model = "model",
        systemPrompt = "系统提示",
    )

    /** 协议客户端替身。 */
    private class FakeClient(
        override val providerType: String,
    ) : AgentProviderClient {

        /** 协议能力声明。 */
        override val capabilities: AgentProviderCapabilities =
            AgentProviderCapabilities(endpointKind = AgentEndpointKind.CHAT_COMPLETIONS)

        /** 请求不参与注册表测试。 */
        override fun complete(
            request: ProviderRequest,
            runControl: AgentRunControl,
            onEvent: (ProviderEvent) -> Unit,
        ): ProviderResponse = ProviderResponse(buildJsonObject { })
    }
}
