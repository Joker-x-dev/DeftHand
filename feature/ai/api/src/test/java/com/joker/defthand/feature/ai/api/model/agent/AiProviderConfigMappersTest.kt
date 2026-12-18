package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 模型供应商配置与运行期模型配置互转测试。
 *
 * 两套模型必须一一对应：任何字段在转换中丢失都会让供应商页保存的设置无法作用到 Provider
 * 请求，端侧模型偏好则必须在往返中保留。
 *
 * @author Joker.X
 */
class AiProviderConfigMappersTest {

    /** 覆盖全部配置字段的样本。 */
    private val fullConfig = AiProviderConfig(
        configId = "cfg-deepseek",
        providerId = "builtin-deepseek",
        providerName = "DeepSeek",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.DEEPSEEK,
        baseUrl = "https://api.deepseek.com",
        authMode = ProviderAuthModes.API_KEY,
        apiKey = "secret-key",
        model = "deepseek-chat",
        modelDisplayName = "DeepSeek Chat",
        contextWindow = 131072,
        openAiEndpointMode = OpenAiEndpointMode.CHAT_COMPLETIONS,
        anthropicVersion = "2023-06-01",
        thinkingEnabled = true,
        reasoningEffort = ReasoningEffort.HIGH,
        reasoningCapabilities = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            defaultEffort = ReasoningEffort.LOW,
            canDisable = true,
        ),
        systemPrompt = "系统提示",
        customHeaders = listOf(ProviderCustomHeader("X-Trace", "abc")),
        customBody = listOf(ProviderCustomBody("reasoning", JsonPrimitive("high"))),
        extraBodyJson = "{\"top_p\":0.9}",
        hostedWebSearchEnabled = true,
        supportsSearchSuggestions = true,
        toolGroups = AgentToolGroupSwitches(
            terminalTools = true,
            browserTools = false,
            deviceDirectTools = false,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            subagentTools = false,
        ),
        autoCompactionEnabled = false,
        localModel = LocalModelPreference(
            selectedModelId = "gemma-4",
            performanceTier = LocalModelPerformanceTier.PERFORMANCE,
            downloadState = LocalModelDownloadState.INSTALLED,
        ),
    )

    /** 转换到运行期配置时逐字段对应，工具分组展开为独立开关。 */
    @Test
    fun `转换到运行期配置保留全部字段`() {
        val modelConfig = fullConfig.toModelConfig("默认提示")
        assertEquals(fullConfig.providerId, modelConfig.providerId)
        assertEquals(fullConfig.providerName, modelConfig.providerName)
        assertEquals(fullConfig.providerType, modelConfig.providerType)
        assertEquals(fullConfig.providerSourceType, modelConfig.providerSourceType)
        assertEquals(fullConfig.baseUrl, modelConfig.baseUrl)
        assertEquals(fullConfig.apiKey, modelConfig.apiKey)
        assertEquals(fullConfig.model, modelConfig.model)
        assertEquals(fullConfig.modelDisplayName, modelConfig.modelDisplayName)
        assertEquals(fullConfig.contextWindow, modelConfig.contextWindow)
        assertEquals(fullConfig.systemPrompt, modelConfig.systemPrompt)
        assertEquals(fullConfig.openAiEndpointMode, modelConfig.openAiEndpointMode)
        assertEquals(fullConfig.anthropicVersion, modelConfig.anthropicVersion)
        assertEquals(fullConfig.thinkingEnabled, modelConfig.thinkingEnabled)
        assertEquals(fullConfig.reasoningEffort, modelConfig.reasoningEffort)
        assertEquals(fullConfig.reasoningCapabilities, modelConfig.reasoningCapabilities)
        assertEquals(fullConfig.extraBodyJson, modelConfig.extraBodyJson)
        assertEquals(fullConfig.customHeaders, modelConfig.customHeaders)
        assertEquals(fullConfig.customBody, modelConfig.customBody)
        assertEquals(fullConfig.hostedWebSearchEnabled, modelConfig.hostedWebSearchEnabled)
        assertEquals(fullConfig.supportsSearchSuggestions, modelConfig.supportsSearchSuggestions)
        assertEquals(fullConfig.autoCompactionEnabled, modelConfig.autoCompactionEnabled)
        assertEquals(fullConfig.authMode, modelConfig.authMode)
        assertEquals(fullConfig.toolGroups.terminalTools, modelConfig.terminalTools)
        assertEquals(fullConfig.toolGroups.browserTools, modelConfig.browserTools)
        assertEquals(fullConfig.toolGroups.deviceDirectTools, modelConfig.deviceDirectTools)
        assertEquals(fullConfig.toolGroups.deviceSensitiveReadTools, modelConfig.deviceSensitiveReadTools)
        assertEquals(fullConfig.toolGroups.deviceSensitiveActionTools, modelConfig.deviceSensitiveActionTools)
        assertEquals(fullConfig.toolGroups.subagentTools, modelConfig.subagentTools)
    }

    /** 运行期配置往返后与持久化配置完全一致，配置标识由调用方保留。 */
    @Test
    fun `运行期配置往返保持配置一致`() {
        val roundTrip = fullConfig.toModelConfig("默认提示")
            .toProviderConfig(localModel = fullConfig.localModel, configId = fullConfig.configId)
        assertEquals(fullConfig, roundTrip)
    }

    /** 转换到运行期配置保留连接标识，订阅请求按连接绑定登录凭据。 */
    @Test
    fun `转换到运行期配置保留连接凭据会话键`() {
        val other = fullConfig.copy(configId = "cfg-other")
        assertEquals("cfg-deepseek", fullConfig.toModelConfig("默认提示").credentialKey)
        assertEquals("cfg-other", other.toModelConfig("默认提示").credentialKey)
        assertEquals(
            "builtin-fallback",
            ModelConfig(
                baseUrl = "https://example.test",
                apiKey = "",
                model = "m",
                systemPrompt = "",
                providerId = "builtin-fallback",
            ).credentialKey,
        )
    }

    /** 配置未保存系统提示时使用调用方提供的默认提示。 */
    @Test
    fun `空系统提示使用调用方默认提示`() {
        val modelConfig = fullConfig.copy(systemPrompt = "").toModelConfig("默认提示")
        assertEquals("默认提示", modelConfig.systemPrompt)
    }

    /** 最大输出按协议生成请求体字段。 */
    @Test
    fun `最大输出按协议生成请求体字段`() {
        val chat = fullConfig.copy(maxOutputTokens = 4096, providerType = ProviderTypes.OPENAI_COMPATIBLE)
            .toModelConfig("默认提示")
        assertEquals(JsonPrimitive(4096), chat.customBody.last().let { body ->
            assertEquals("max_tokens", body.key)
            body.value
        })

        val responses = fullConfig.copy(
            maxOutputTokens = 4096,
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            openAiEndpointMode = OpenAiEndpointMode.RESPONSES,
        ).toModelConfig("默认提示")
        assertEquals("max_output_tokens", responses.customBody.last().key)

        val anthropic = fullConfig.copy(maxOutputTokens = 4096, providerType = ProviderTypes.ANTHROPIC)
            .toModelConfig("默认提示")
        assertEquals("max_tokens", anthropic.customBody.last().key)

        val gemini = fullConfig.copy(maxOutputTokens = 4096, providerType = ProviderTypes.GEMINI)
            .toModelConfig("默认提示")
        assertEquals("maxOutputTokens", gemini.customBody.last().key)
    }

    /** 用户显式声明的同名字段优先，不再追加派生字段。 */
    @Test
    fun `显式请求体字段优先于最大输出`() {
        val declaredInBody = fullConfig.copy(
            maxOutputTokens = 4096,
            providerType = ProviderTypes.ANTHROPIC,
            customBody = listOf(ProviderCustomBody("max_tokens", JsonPrimitive(8192))),
            extraBodyJson = "",
        ).toModelConfig("默认提示")
        assertEquals(1, declaredInBody.customBody.size)
        assertEquals(JsonPrimitive(8192), declaredInBody.customBody.single().value)

        val declaredInJson = fullConfig.copy(
            maxOutputTokens = 4096,
            providerType = ProviderTypes.ANTHROPIC,
            customBody = emptyList(),
            extraBodyJson = "{\"max_tokens\":2048}",
        ).toModelConfig("默认提示")
        assertTrue(declaredInJson.customBody.isEmpty())
    }

    /** 未声明最大输出时不改变请求体字段。 */
    @Test
    fun `未声明最大输出不追加请求体字段`() {
        val config = fullConfig.copy(maxOutputTokens = null)
        assertEquals(fullConfig.customBody, config.toModelConfig("默认提示").customBody)
    }

    /** 端侧模型偏好不进入运行期配置时回落到默认值。 */
    @Test
    fun `端侧偏好缺省时回落到默认值`() {
        val config = fullConfig.toModelConfig("默认提示").toProviderConfig()
        assertEquals(LocalModelPreference(), config.localModel)
        // 运行期配置不携带配置标识，缺省时为空。
        assertEquals("", config.configId)
    }
}
