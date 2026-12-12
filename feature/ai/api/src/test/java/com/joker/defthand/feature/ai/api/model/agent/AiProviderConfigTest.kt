package com.joker.defthand.feature.ai.api.model.agent

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 模型供应商配置模型测试。
 *
 * 锁定默认值、就绪判定、思考强度回落与非法取值收敛：这些行为直接决定供应商页首次渲染与
 * Provider 请求能否使用当前配置。
 *
 * @author Joker.X
 */
class AiProviderConfigTest {

    /** 默认配置只保存安全且可编辑的取值。 */
    @Test
    fun `默认配置与会话默认一致`() {
        val config = AiProviderConfig()
        assertEquals(ProviderAuthModes.API_KEY, config.authMode)
        assertEquals(ProviderTypes.OPENAI_COMPATIBLE, config.providerType)
        assertEquals(OpenAiEndpointMode.CHAT_COMPLETIONS, config.openAiEndpointMode)
        assertEquals(ModelConfig.DEFAULT_ANTHROPIC_VERSION, config.anthropicVersion)
        assertTrue(config.autoCompactionEnabled)
        assertEquals(AgentToolGroupSwitches(), config.toolGroups)
        assertEquals(LocalModelPreference(), config.localModel)
        assertNull(config.contextWindow)
        assertEquals("", config.systemPrompt)
        assertFalse(config.ready)
    }

    /** 思考强度未显式配置时按思考开关回落。 */
    @Test
    fun `思考强度按开关回落`() {
        assertEquals(ReasoningEffort.OFF, AiProviderConfig().effectiveReasoningEffort)
        assertEquals(
            ReasoningEffort.DEFAULT,
            AiProviderConfig(thinkingEnabled = true).effectiveReasoningEffort,
        )
        assertEquals(
            ReasoningEffort.HIGH,
            AiProviderConfig(thinkingEnabled = true, reasoningEffort = ReasoningEffort.HIGH)
                .effectiveReasoningEffort,
        )
    }

    /** 云端请求的必要字段齐全时判定为就绪。 */
    @Test
    fun `就绪判定覆盖凭据与模型`() {
        val base = AiProviderConfig(baseUrl = "https://api.example.com/v1", model = "demo")
        assertFalse(base.ready)
        assertTrue(base.copy(apiKey = "key").ready)
        // 账号订阅认证以登录凭据代替 API Key。
        assertTrue(base.copy(authMode = ProviderAuthModes.OPENAI_CHATGPT).ready)
        assertFalse(base.copy(apiKey = "key").copy(model = "").ready)
        assertFalse(base.copy(apiKey = "key").copy(baseUrl = "").ready)
    }

    /** 非法枚举字符串与无效上下文窗口收敛到默认值。 */
    @Test
    fun `非法取值收敛到默认值`() {
        val config = AiProviderConfig(
            providerType = "unknown",
            authMode = "unknown",
            openAiEndpointMode = "unknown",
            contextWindow = 0,
        ).normalized()
        assertEquals(ProviderTypes.OPENAI_COMPATIBLE, config.providerType)
        assertEquals(ProviderAuthModes.API_KEY, config.authMode)
        assertEquals(OpenAiEndpointMode.CHAT_COMPLETIONS, config.openAiEndpointMode)
        assertNull(config.contextWindow)
    }

    /** 端侧协议类型属于已注册取值，收敛后保持原值。 */
    @Test
    fun `端侧协议类型收敛后保持原值`() {
        val config = AiProviderConfig(providerType = ProviderTypes.LOCAL).normalized()
        assertEquals(ProviderTypes.LOCAL, config.providerType)
    }

    /** 合规取值经过收敛保持不变。 */
    @Test
    fun `合法取值收敛后保持原值`() {
        val config = AiProviderConfig(
            providerType = ProviderTypes.ANTHROPIC,
            authMode = ProviderAuthModes.XAI_GROK,
            openAiEndpointMode = OpenAiEndpointMode.RESPONSES,
            contextWindow = 200000,
        )
        assertEquals(config, config.normalized())
    }
}
