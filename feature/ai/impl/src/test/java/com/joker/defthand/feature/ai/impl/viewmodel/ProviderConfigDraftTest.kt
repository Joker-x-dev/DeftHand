package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.LocalModelPreference
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderConfigParseResult
import com.joker.defthand.feature.ai.impl.model.ProviderConfigIssue
import com.joker.defthand.feature.ai.impl.model.ProviderProfile
import com.joker.defthand.feature.ai.impl.model.isHttpUrl
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.base

/**
 * 供应商配置草稿测试。
 *
 * 覆盖草稿与持久化配置的双向转换、必填项与地址格式校验、自定义请求头过滤、思考强度能力约束、
 * 接口格式与来源类型收敛、启用状态保留，以及切换服务商后的字段保留规则；表单不暴露的设置项必须
 * 沿用已保存配置的取值。
 *
 * @author Joker.X
 */
class ProviderConfigDraftTest {

    /** 已保存配置转换为草稿后保留表单可编辑字段。 */
    @Test
    fun `已保存配置转换为草稿保留可编辑字段`() {
        val config = AiProviderConfig(
            configId = "cfg-1",
            providerId = "builtin-deepseek",
            providerName = "DeepSeek 主账号",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.DEEPSEEK,
            baseUrl = "https://api.deepseek.com",
            apiKey = "secret",
            model = "deepseek-chat",
            contextWindow = 64000,
            openAiEndpointMode = OpenAiEndpointMode.CHAT_COMPLETIONS,
            anthropicVersion = "2024-01-01",
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
            systemPrompt = "系统提示",
            hostedWebSearchEnabled = true,
            customHeaders = listOf(ProviderCustomHeader("X-Api-Version", "1")),
            enabled = false,
        )
        val draft = ProviderConfigDraft.fromConfig(config)
        assertEquals("cfg-1", draft.configId)
        assertEquals("DeepSeek 主账号", draft.providerName)
        assertEquals("https://api.deepseek.com", draft.baseUrl)
        assertEquals("secret", draft.apiKey)
        assertEquals("64000", draft.contextWindow)
        assertEquals("2024-01-01", draft.anthropicVersion)
        assertEquals(ReasoningEffort.HIGH, draft.reasoningEffort)
        assertTrue(draft.thinkingEnabled)
        assertTrue(draft.hostedWebSearchEnabled)
        assertEquals(listOf(ProviderCustomHeader("X-Api-Version", "1")), draft.customHeaders)
        assertEquals("系统提示", draft.systemPrompt)
        assertFalse(draft.enabled)
    }

    /** 通过校验的草稿转换为配置并写入请求头与启用状态。 */
    @Test
    fun `校验通过的草稿转换为配置`() {
        val draft = configuredDraft()
        val parsed = draft.toConfig(AiProviderConfig())
        val success = assertIs<ProviderConfigParseResult.Success>(parsed)
        val config = success.config
        assertEquals("builtin-deepseek", config.providerId)
        assertEquals("DeepSeek", config.providerName)
        assertEquals("deepseek-chat", config.model)
        assertEquals("secret", config.apiKey)
        assertEquals(128000, config.contextWindow)
        assertEquals(listOf(ProviderCustomHeader("X-Api-Version", "1")), config.customHeaders)
        assertEquals(ReasoningEffort.MEDIUM, config.reasoningEffort)
        assertTrue(config.thinkingEnabled)
        assertTrue(config.enabled)
    }

    /** 表单不暴露的设置项沿用已保存配置，新建配置保持字段默认值。 */
    @Test
    fun `隐藏设置项沿用已保存取值`() {
        val saved = AiProviderConfig(
            providerId = "builtin-deepseek",
            baseUrl = "https://api.deepseek.com",
            apiKey = "secret",
            model = "deepseek-chat",
            providerName = "DeepSeek",
            maxOutputTokens = 4096,
            extraBodyJson = "{\"store\":false}",
            autoCompactionEnabled = false,
            toolGroups = com.joker.defthand.feature.ai.api.model.agent.AgentToolGroupSwitches(
                terminalTools = true,
            ),
        )
        val edited = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(providerId = saved.providerId).toConfig(saved),
        ).config
        assertEquals(4096, edited.maxOutputTokens)
        assertEquals("{\"store\":false}", edited.extraBodyJson)
        assertFalse(edited.autoCompactionEnabled)
        assertTrue(edited.toolGroups.terminalTools)

        val created = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().toConfig(AiProviderConfig()),
        ).config
        assertNull(created.maxOutputTokens)
        assertEquals("", created.extraBodyJson)
        assertTrue(created.autoCompactionEnabled)
        assertTrue(created.toolGroups.browserTools)
    }

    /** 名称、接口地址与模型名为必填项。 */
    @Test
    fun `缺少必填项时返回对应失败原因`() {
        assertEquals(
            ProviderConfigIssue.NAME_MISSING,
            failureIssue(configuredDraft().copy(providerName = " ")),
        )
        assertEquals(
            ProviderConfigIssue.BASE_URL_MISSING,
            failureIssue(configuredDraft().copy(baseUrl = " ")),
        )
        assertEquals(
            ProviderConfigIssue.MODEL_MISSING,
            failureIssue(configuredDraft().copy(model = "")),
        )
        assertEquals(
            ProviderConfigIssue.API_KEY_MISSING,
            failureIssue(configuredDraft().copy(apiKey = "")),
        )
    }

    /** 接口地址必须是 http(s) 地址。 */
    @Test
    fun `接口地址必须为 http 地址`() {
        assertEquals(
            ProviderConfigIssue.BASE_URL_INVALID,
            failureIssue(configuredDraft().copy(baseUrl = "api.deepseek.com")),
        )
        assertEquals(
            ProviderConfigIssue.BASE_URL_INVALID,
            failureIssue(configuredDraft().copy(baseUrl = "ftp://api.deepseek.com")),
        )
        assertEquals(
            ProviderConfigIssue.BASE_URL_INVALID,
            failureIssue(configuredDraft().copy(baseUrl = "https://")),
        )
        assertTrue("http://localhost:11434/v1".isHttpUrl())
        assertTrue("https://api.deepseek.com".isHttpUrl())
        assertFalse("api.deepseek.com".isHttpUrl())
    }

    /** 账号订阅认证不要求 API Key，且保存时清空密钥。 */
    @Test
    fun `账号订阅认证不要求密钥`() {
        val draft = configuredDraft().copy(
            authMode = ProviderAuthModes.OPENAI_CHATGPT,
            apiKey = "stale",
        )
        val success = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig()))
        assertEquals("", success.config.apiKey)
    }

    /** 上下文窗口必须是正整数，留空表示使用模型默认值。 */
    @Test
    fun `上下文窗口非法时返回失败原因`() {
        assertEquals(
            ProviderConfigIssue.CONTEXT_WINDOW_INVALID,
            failureIssue(configuredDraft().copy(contextWindow = "0")),
        )
        assertEquals(
            ProviderConfigIssue.CONTEXT_WINDOW_INVALID,
            failureIssue(configuredDraft().copy(contextWindow = "12a")),
        )
        val success = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(contextWindow = "").toConfig(AiProviderConfig()),
        )
        assertNull(success.config.contextWindow)
    }

    /** 请求头名称为空但取值非空时按格式错误处理，空行被丢弃。 */
    @Test
    fun `请求头校验与空行过滤`() {
        assertEquals(
            ProviderConfigIssue.CUSTOM_HEADERS_INVALID,
            failureIssue(
                configuredDraft().copy(
                    customHeaders = listOf(ProviderCustomHeader(name = " ", value = "1")),
                ),
            ),
        )
        val success = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(
                customHeaders = listOf(
                    ProviderCustomHeader(name = " X-Trace ", value = " abc "),
                    ProviderCustomHeader(name = "", value = ""),
                ),
            ).toConfig(AiProviderConfig()),
        )
        assertEquals(listOf(ProviderCustomHeader("X-Trace", "abc")), success.config.customHeaders)
    }

    /** 切换服务商时按目录项预填名称与地址，密钥与模型从空值开始。 */
    @Test
    fun `目录项生成新建草稿`() {
        val provider = BuiltinProviders.PROVIDERS.first()
        val profile = ProviderProfile(
            id = provider.id,
            name = provider.name,
            providerType = provider.providerType,
            providerSourceType = provider.providerSourceType,
            baseUrl = provider.baseUrl,
            authMode = provider.authMode,
            openAiEndpointMode = provider.openAiEndpointMode,
            systemPrompt = provider.defaultSystemPrompt,
        )
        val draft = ProviderConfigDraft.fromProfile(profile)
        assertEquals(profile.id, draft.providerId)
        assertEquals(profile.name, draft.providerName)
        assertEquals(profile.baseUrl, draft.baseUrl)
        assertEquals(profile.providerType, draft.providerType)
        assertEquals(profile.authMode, draft.authMode)
        assertEquals(profile.openAiEndpointMode, draft.openAiEndpointMode)
        assertEquals(profile.systemPrompt, draft.systemPrompt)
        assertEquals("", draft.apiKey)
        assertEquals("", draft.model)
        assertNull(draft.reasoningCapabilities)
        assertTrue(draft.enabled)
    }

    /** 强制思考的模型在关闭开关时仍按能力收敛为可接受强度。 */
    @Test
    fun `强制思考模型不接受关闭`() {
        val draft = configuredDraft().copy(
            thinkingEnabled = false,
            reasoningEffort = ReasoningEffort.OFF,
            reasoningCapabilities = ModelReasoningCapabilities(
                supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
                defaultEffort = ReasoningEffort.LOW,
                mandatory = true,
            ),
        )
        assertTrue(draft.thinkingLocked)
        val success = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig()))
        assertTrue(success.config.thinkingEnabled)
        assertEquals(ReasoningEffort.DEFAULT, success.config.reasoningEffort)
    }

    /** 超出模型能力的强度收敛到不超过请求值的最大可选项。 */
    @Test
    fun `思考强度按模型能力收敛`() {
        val capabilities = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
            canDisable = true,
        )
        val draft = configuredDraft().copy(
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.MAX,
            reasoningCapabilities = capabilities,
        )
        val success = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig()))
        assertEquals(ReasoningEffort.MEDIUM, success.config.reasoningEffort)
        assertEquals(
            listOf(
                ReasoningEffort.OFF,
                ReasoningEffort.DEFAULT,
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
            ),
            draft.selectableReasoningEfforts,
        )
    }

    /** 切换服务商后旧模型的显示名与搜索能力不再保留，运行期无关字段仍沿用原配置。 */
    @Test
    fun `切换服务商清除旧模型字段`() {
        val base = AiProviderConfig(
            providerId = "builtin-openai",
            modelDisplayName = "GPT",
            hostedWebSearchEnabled = true,
            supportsSearchSuggestions = true,
            anthropicVersion = "2023-06-01",
            localModel = LocalModelPreference(selectedModelId = "gemma"),
        )
        val switched = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().toConfig(base),
        ).config
        assertEquals("", switched.modelDisplayName)
        assertFalse(switched.hostedWebSearchEnabled)
        assertFalse(switched.supportsSearchSuggestions)
        assertEquals("2023-06-01", switched.anthropicVersion)
        assertEquals("gemma", switched.localModel.selectedModelId)

        // 同一服务商保留模型显示名；联网搜索只在 Responses 端点生效，Chat Completions 下被关闭。
        val sameProvider = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(providerId = base.providerId).toConfig(base),
        ).config
        assertEquals("GPT", sameProvider.modelDisplayName)
        assertFalse(sameProvider.hostedWebSearchEnabled)

        val responses = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(
                providerId = base.providerId,
                openAiEndpointMode = OpenAiEndpointMode.RESPONSES,
                hostedWebSearchEnabled = true,
            ).toConfig(base),
        ).config
        assertTrue(responses.hostedWebSearchEnabled)
    }

    /** 接口格式决定端点形态、Anthropic 版本与联网搜索等协议相关字段的可见性。 */
    @Test
    fun `接口格式决定协议相关字段`() {
        val openAi = ProviderConfigDraft(providerType = ProviderTypes.OPENAI_COMPATIBLE)
        assertTrue(openAi.supportsEndpointMode)
        assertTrue(openAi.supportsConnectionTest)
        assertFalse(openAi.supportsAnthropicVersion)
        assertFalse(openAi.supportsHostedWebSearch)

        val responses = openAi.copy(openAiEndpointMode = OpenAiEndpointMode.RESPONSES)
        assertTrue(responses.supportsHostedWebSearch)

        val anthropic = ProviderConfigDraft(providerType = ProviderTypes.ANTHROPIC)
        assertFalse(anthropic.supportsEndpointMode)
        assertFalse(anthropic.supportsConnectionTest)
        assertTrue(anthropic.supportsAnthropicVersion)
        assertFalse(anthropic.supportsHostedWebSearch)

        val gemini = ProviderConfigDraft(providerType = ProviderTypes.GEMINI)
        assertFalse(gemini.supportsEndpointMode)
        assertFalse(gemini.supportsConnectionTest)
        assertTrue(gemini.supportsHostedWebSearch)
    }

    /** 接口格式随草稿写入配置，并收敛为与协议匹配的来源类型。 */
    @Test
    fun `接口格式随草稿写入配置`() {
        val draft = configuredDraft().copy(providerType = ProviderTypes.ANTHROPIC)
        val success = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig()))
        assertEquals(ProviderTypes.ANTHROPIC, success.config.providerType)
        // 协议切换后品牌级来源不再适用，收敛为与协议匹配的来源类型。
        assertEquals(ProviderSourceTypes.ANTHROPIC, success.config.providerSourceType)

        val gemini = configuredDraft().copy(providerType = ProviderTypes.GEMINI)
        val geminiConfig = assertIs<ProviderConfigParseResult.Success>(
            gemini.toConfig(AiProviderConfig()),
        ).config
        assertEquals(ProviderTypes.GEMINI, geminiConfig.providerType)
        assertEquals(ProviderSourceTypes.GEMINI, geminiConfig.providerSourceType)

        // OpenAI 兼容格式保留品牌来源，用于同义请求字段的差异处理。
        val openAi = configuredDraft().copy(providerType = ProviderTypes.OPENAI_COMPATIBLE)
        val openAiConfig = assertIs<ProviderConfigParseResult.Success>(
            openAi.toConfig(AiProviderConfig()),
        ).config
        assertEquals(ProviderSourceTypes.DEEPSEEK, openAiConfig.providerSourceType)
    }

    /** 编辑态保留配置标识与启用状态，新增态标识为空并由仓库分配。 */
    @Test
    fun `编辑态保留配置标识`() {
        val config = AiProviderConfig(
            configId = "cfg-1",
            providerId = "builtin-deepseek",
            providerName = "DeepSeek",
            baseUrl = "https://api.deepseek.com",
            apiKey = "secret",
            model = "deepseek-chat",
        )
        val draft = ProviderConfigDraft.fromConfig(config)
        assertEquals("cfg-1", draft.configId)
        assertTrue(draft.enabled)
        val success = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(config))
        assertEquals("cfg-1", success.config.configId)
        assertTrue(success.config.enabled)

        val disabled = assertIs<ProviderConfigParseResult.Success>(
            draft.copy(enabled = false).toConfig(config),
        ).config
        assertFalse(disabled.enabled)

        val newDraft = ProviderConfigDraft.fromProfile(ProviderProfile.custom("自定义配置"))
        assertEquals("", newDraft.configId)
        assertEquals("", newDraft.providerId)
        assertEquals("", newDraft.baseUrl)
        assertEquals("", newDraft.model)
    }

    /** 新建配置按全局默认值初始化思考开关。 */
    @Test
    fun `深度思考默认值应用新建草稿`() {
        val base = ProviderConfigDraft.fromProfile(ProviderProfile.custom("自定义配置"))
        assertFalse(base.thinkingEnabled)

        val enabled = base.withThinkingDefault(true)
        assertTrue(enabled.thinkingEnabled)
        assertEquals(ReasoningEffort.DEFAULT, enabled.reasoningEffort)

        val disabled = base.withThinkingDefault(false)
        assertFalse(disabled.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, disabled.reasoningEffort)
    }

    /** 图片能力默认开启，并随草稿写入配置。 */
    @Test
    fun `图片能力默认开启`() {
        val draft = ProviderConfigDraft()
        assertTrue(draft.supportsVision)
        val config = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().toConfig(AiProviderConfig()),
        ).config
        assertTrue(config.supportsVision)
        val disabled = assertIs<ProviderConfigParseResult.Success>(
            configuredDraft().copy(supportsVision = false).toConfig(AiProviderConfig()),
        ).config
        assertFalse(disabled.supportsVision)
    }

    /** 构造通过校验的草稿。 */
    private fun configuredDraft(): ProviderConfigDraft = ProviderConfigDraft(
        providerId = "builtin-deepseek",
        providerName = "DeepSeek",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.DEEPSEEK,
        baseUrl = "https://api.deepseek.com",
        apiKey = "secret",
        model = "deepseek-chat",
        contextWindow = "128000",
        openAiEndpointMode = OpenAiEndpointMode.CHAT_COMPLETIONS,
        thinkingEnabled = true,
        reasoningEffort = ReasoningEffort.MEDIUM,
        customHeaders = listOf(ProviderCustomHeader("X-Api-Version", "1")),
    )

    /** 断言转换失败并返回失败原因。 */
    private fun failureIssue(draft: ProviderConfigDraft): ProviderConfigIssue {
        val failure = assertIs<ProviderConfigParseResult.Failure>(draft.toConfig(AiProviderConfig()))
        return failure.issue
    }
}
