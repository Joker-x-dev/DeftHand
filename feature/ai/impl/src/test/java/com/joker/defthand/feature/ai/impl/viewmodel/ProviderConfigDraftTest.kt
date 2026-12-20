package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderConfigIssue
import com.joker.defthand.feature.ai.impl.model.ProviderConfigParseResult
import com.joker.defthand.feature.ai.impl.model.ProviderProfile
import com.joker.defthand.feature.ai.impl.model.isHttpUrl

/**
 * 供应商表单草稿测试。
 *
 * 覆盖六种线协议切换与条件收敛、认证方式与订阅绑定、请求头与请求体校验、Vertex AI 参数、
 * 当前模型与模型级覆写的保存，以及从已保存配置还原草稿的无损往返。
 */
class ProviderConfigDraftTest {
    /** 保存按页面顺序返回所有问题，连接操作允许省略模型。 */
    @Test
    fun collectsAllFieldErrors() {
        val draft = ProviderConfigDraft(contextWindow = "-1", maxOutputTokens = "0")
        val expected = listOf(
            ProviderConfigIssue.NAME_MISSING,
            ProviderConfigIssue.BASE_URL_MISSING,
            ProviderConfigIssue.API_KEY_MISSING,
            ProviderConfigIssue.MODEL_MISSING,
            ProviderConfigIssue.CONTEXT_WINDOW_INVALID,
            ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID,
        )
        assertEquals(expected, draft.validationFailures().map { it.issue })
        assertEquals(expected - ProviderConfigIssue.MODEL_MISSING, draft.validationFailures(false).map { it.issue })
    }

    /** 请求头名称和取值分别报错，空行不影响错误归属。 */
    @Test
    fun headerFailuresKeepRowIdentity() {
        val draft = ProviderConfigDraft(
            headerRows = mapOf(
                3 to ProviderCustomHeader("", ""),
                8 to ProviderCustomHeader("Bad Name", "bad\rvalue"),
                -2 to ProviderCustomHeader("Authorization", "test"),
            ),
            customBodyJson = "[",
        )
        val errors = draft.validationFailures()
        assertEquals(
            listOf(8 to false, 8 to true, -2 to false),
            errors.mapNotNull { it.headerError }.map { it.id to it.isValue },
        )
        assertTrue(errors.any { it.issue == ProviderConfigIssue.CUSTOM_BODY_INVALID })
    }

    /** 删除前行后忽略过期事件，保留其余行的身份与顺序。 */
    @Test
    fun headerEditsUseStableIds() {
        val first = ProviderCustomHeader("X-A", "1")
        val second = ProviderCustomHeader("X-B", "2")
        val draft = ProviderConfigDraft(headerRows = mapOf(0 to first, 1 to second, -1 to first))
        val remaining = draft.copy(headerRows = draft.headerRows - 0)
        assertEquals(remaining, remaining.updateHeader(0) { error("已删除行不应收到更新") })
        val edited = remaining.updateHeader(1) { it.copy(value = "3") }
        assertEquals(listOf(second.copy(value = "3"), first), edited.headerRows.values.toList())
    }

    /** 仅未指定项目路径的官方端点要求单独填写项目。 */
    @Test
    fun vertexProjectDependsOnEndpoint() {
        val url = "https://aiplatform.googleapis.com/v1"
        val draft = ProviderConfigDraft(protocol = ApiProtocol.GEMINI_VERTEX_AI, baseUrl = url)
        assertTrue(draft.projectRequired)
        assertFalse(draft.copy(baseUrl = "$url/projects/demo/locations/global").projectRequired)
        assertFalse(draft.copy(baseUrl = "https://example.org/v1").projectRequired)
    }


    /** 已保存配置转换为草稿后保留连接级字段。 */
    @Test
    fun `已保存配置转换为草稿保留连接字段`() {
        val config = AiProviderConfig(
            configId = "cfg-1",
            providerId = "builtin-deepseek",
            providerName = "DeepSeek 主账号",
            providerType = ProviderTypes.ANTHROPIC,
            providerSourceType = ProviderSourceTypes.DEEPSEEK,
            baseUrl = "https://api.deepseek.com/anthropic",
            apiKey = "secret",
            anthropicVersion = "2024-01-01",
            systemPrompt = "系统提示",
            customHeaders = listOf(ProviderCustomHeader("X-Api-Version", "1")),
            customBody = listOf(ProviderCustomBody("temperature", JsonPrimitive(0.7))),
        )
        val draft = ProviderConfigDraft.fromConfig(config)
        assertEquals("cfg-1", draft.configId)
        assertEquals("DeepSeek 主账号", draft.providerName)
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, draft.protocol)
        assertEquals("https://api.deepseek.com/anthropic", draft.baseUrl)
        assertEquals("secret", draft.apiKey)
        assertEquals("2024-01-01", draft.anthropicVersion)
        assertTrue(draft.customBodyJson.contains("temperature"))
        assertEquals(listOf(ProviderCustomHeader("X-Api-Version", "1")), draft.headerRows.values.toList())
        assertEquals("系统提示", draft.systemPrompt)
    }

    /** 校验通过的连接草稿保留未展示的模型与运行字段。 */
    @Test
    fun `校验通过的草稿沿用已保存模型`() {
        val base = AiProviderConfig(
            configId = "cfg-1",
            providerId = "builtin-openai",
            providerName = "OpenAI",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.OPENAI,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "secret",
            model = "gpt-6.1-sol",
            openAiEndpointMode = "responses",
            autoCompactionEnabled = false,
            toolGroups = com.joker.defthand.feature.ai.api.model.agent.AgentToolGroupSwitches(terminalTools = true),
        )
        val draft = ProviderConfigDraft.fromConfig(base).copy(providerName = "我的 OpenAI")
        val parsed = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(base))
        val config = parsed.config
        assertEquals("我的 OpenAI", config.providerName)
        assertEquals("gpt-6.1-sol", config.model)
        assertEquals("secret", config.apiKey)
        assertFalse(config.autoCompactionEnabled)
        assertTrue(config.toolGroups.terminalTools)
        assertEquals(ProviderSourceTypes.OPENAI, config.providerSourceType)
        assertTrue(config.enabled)
    }

    /** 必填项与地址格式按顺序返回首个失败原因。 */
    @Test
    fun `缺少必填项时返回对应失败原因`() {
        val base = AiProviderConfig()
        assertIs<ProviderConfigParseResult.Failure>(ProviderConfigDraft().toConfig(base)).let {
            assertEquals(ProviderConfigIssue.NAME_MISSING, it.issue)
        }
        val noUrl = ProviderConfigDraft(providerName = "X").toConfig(base)
        assertEquals(ProviderConfigIssue.BASE_URL_MISSING, assertIs<ProviderConfigParseResult.Failure>(noUrl).issue)
        val invalid = ProviderConfigDraft(providerName = "X", baseUrl = "ftp://bad").toConfig(base)
        assertEquals(ProviderConfigIssue.BASE_URL_INVALID, assertIs<ProviderConfigParseResult.Failure>(invalid).issue)
        val noKey = ProviderConfigDraft(providerName = "X", baseUrl = "https://x.test/v1").toConfig(base)
        assertEquals(ProviderConfigIssue.API_KEY_MISSING, assertIs<ProviderConfigParseResult.Failure>(noKey).issue)
    }

    /** 账号订阅认证不要求 API Key，且地址强制为官方订阅端点。 */
    @Test
    fun `账号订阅认证不要求密钥并绑定官方端点`() {
        val draft = ProviderConfigDraft(
            providerId = "builtin-openai",
            providerName = "Codex",
            baseUrl = "https://api.openai.com/v1",
            protocol = ApiProtocol.OPENAI_RESPONSES,
        ).withAuthMode(ProviderAuthModes.OPENAI_CHATGPT)
        assertEquals("https://chatgpt.com/backend-api/codex", draft.baseUrl)
        assertFalse(draft.apiKeyRequired)
        assertFalse(draft.modelRequired)
        assertFalse(draft.baseUrlRequired)
        val parsed = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig()))
        assertEquals("https://chatgpt.com/backend-api/codex", parsed.config.baseUrl)
        assertEquals("", parsed.config.apiKey)
        assertEquals(ProviderAuthModes.OPENAI_CHATGPT, parsed.config.authMode)
        // 订阅连接不开放单模型协议覆写。
        assertFalse(parsed.config.supportsModelProtocolOverride)
    }

    /** 切换协议只替换已知官方默认地址，自定义中转地址保持不变。 */
    @Test
    fun `切换协议替换官方默认地址并保留自定义地址`() {
        val builtin = ProviderConfigDraft.fromProfile(ProviderProfile(
            id = BuiltinProviders.KIMI_ID,
            name = "Kimi",
            providerType = ProviderTypes.ANTHROPIC,
            providerSourceType = ProviderSourceTypes.MOONSHOT,
            baseUrl = "https://api.moonshot.cn/anthropic",
            authMode = ProviderAuthModes.API_KEY,
            openAiEndpointMode = "chat_completions",
            systemPrompt = "",
            protocol = ApiProtocol.ANTHROPIC_MESSAGES,
        )).withProtocol(ApiProtocol.OPENAI_CHAT_COMPLETIONS, BuiltinProviders.KIMI_ID)
        assertEquals("", builtin.providerName)
        assertTrue(builtin.supportsVision)
        assertEquals("https://api.moonshot.cn/v1", builtin.baseUrl)
        assertEquals(ProviderTypes.OPENAI_COMPATIBLE, builtin.providerType)

        val custom = builtin.copy(baseUrl = "https://my-gateway.example/v1").withProtocol(ApiProtocol.OPENAI_RESPONSES, BuiltinProviders.KIMI_ID)
        assertEquals("https://my-gateway.example/v1", custom.baseUrl)
    }

    /** 托管搜索只在 Gemini Interactions 与 OpenAI Responses 下显示并保持开启。 */
    @Test
    fun `托管搜索按协议收敛`() {
        val responses = ProviderConfigDraft(protocol = ApiProtocol.OPENAI_RESPONSES, hostedWebSearchEnabled = true)
        assertTrue(responses.supportsHostedWebSearch)
        val chat = responses.withProtocol(ApiProtocol.OPENAI_CHAT_COMPLETIONS)
        assertFalse(chat.supportsHostedWebSearch)
        assertFalse(chat.hostedWebSearchEnabled)
        val interactions = ProviderConfigDraft(protocol = ApiProtocol.GEMINI_INTERACTIONS, hostedWebSearchEnabled = true)
        assertTrue(interactions.supportsHostedWebSearch)
        val generate = interactions.withProtocol(ApiProtocol.GEMINI_GENERATE_CONTENT)
        assertFalse(generate.supportsHostedWebSearch)
        assertFalse(generate.hostedWebSearchEnabled)
        val vertex = interactions.withProtocol(ApiProtocol.GEMINI_VERTEX_AI)
        assertFalse(vertex.supportsHostedWebSearch)
        assertFalse(vertex.hostedWebSearchEnabled)
        assertTrue(vertex.supportsVertexConfig)
    }

    /** Anthropic 版本仅在 Anthropic Messages 下显示。 */
    @Test
    fun `Anthropic 版本只对 Messages 协议显示`() {
        assertTrue(ProviderConfigDraft(protocol = ApiProtocol.ANTHROPIC_MESSAGES).supportsAnthropicVersion)
        assertFalse(ProviderConfigDraft(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS).supportsAnthropicVersion)
        assertFalse(ProviderConfigDraft(protocol = ApiProtocol.GEMINI_INTERACTIONS).supportsAnthropicVersion)
    }

    /** 内置 Gemini 连接只开放 Gemini 协议族；新增与其他内置连接开放全部协议。 */
    @Test
    fun `可选协议由内置身份与新增状态决定`() {
        val gemini = ProviderConfigDraft(providerId = BuiltinProviders.GEMINI_ID, configId = "saved", protocol = ApiProtocol.GEMINI_INTERACTIONS)
        assertEquals(ApiProtocol.GEMINI, gemini.allowedProtocols)
        val newGemini = gemini.copy(configId = "")
        assertEquals(ApiProtocol.entries, newGemini.allowedProtocols)
        val kimi = ProviderConfigDraft(providerId = BuiltinProviders.KIMI_ID, configId = "saved", protocol = ApiProtocol.ANTHROPIC_MESSAGES)
        assertEquals(ApiProtocol.UNIVERSAL, kimi.allowedProtocols)
        assertEquals(ApiProtocol.entries, ProviderConfigDraft(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS).allowedProtocols)
    }

    /** 自定义请求头空行被过滤，非法名称与取值返回失败。 */
    @Test
    fun `自定义请求头校验与空行过滤`() {
        val base = AiProviderConfig()
        val valid = ProviderConfigDraft(
            providerName = "X", baseUrl = "https://x.test/v1", apiKey = "k", model = "m",
            headerRows = mapOf(
                0 to ProviderCustomHeader(" ", " "),
                1 to ProviderCustomHeader(" X-Api-Version ", " 1 "),
            ),
        )
        val parsed = assertIs<ProviderConfigParseResult.Success>(valid.toConfig(base))
        assertEquals(listOf(ProviderCustomHeader("X-Api-Version", "1")), parsed.config.customHeaders)

        listOf(
            ProviderCustomHeader("", "v"),
            ProviderCustomHeader("Authorization", "Bearer x"),
            ProviderCustomHeader("Bad Name", "v"),
            ProviderCustomHeader("X-A", "中文"),
        ).forEach { header ->
            val failure = assertIs<ProviderConfigParseResult.Failure>(
                valid.copy(headerRows = mapOf(0 to header)).toConfig(base),
            )
            assertEquals(ProviderConfigIssue.CUSTOM_HEADERS_INVALID, failure.issue)
            assertEquals("headers", "headers")
        }
        val duplicate = valid.copy(headerRows = mapOf(0 to ProviderCustomHeader("X-A", "1"), 1 to ProviderCustomHeader("x-a", "2")))
        assertEquals(ProviderConfigIssue.CUSTOM_HEADERS_INVALID, assertIs<ProviderConfigParseResult.Failure>(duplicate.toConfig(base)).issue)
    }

    /** 自定义请求体接受合法 JSON 对象，拒绝非法 JSON、非对象与保留字段。 */
    @Test
    fun `自定义请求体校验与保留字段`() {
        val base = AiProviderConfig()
        val draft = ProviderConfigDraft(providerName = "X", baseUrl = "https://x.test/v1", apiKey = "k", model = "m")
        val ok = assertIs<ProviderConfigParseResult.Success>(
            draft.copy(customBodyJson = """{"temperature": 0.7, "nested": {"a": 1}}""").toConfig(base),
        )
        assertEquals(listOf("temperature", "nested"), ok.config.customBody.map { it.key })

        listOf(
            "not json",
            "[1,2]",
            """{"model": "other"}""",
            """{"tools": []}""",
            """{ " ": 1 }""",
        ).forEach { json ->
            val failure = draft.copy(customBodyJson = json).toConfig(base)
            assertEquals(ProviderConfigIssue.CUSTOM_BODY_INVALID, assertIs<ProviderConfigParseResult.Failure>(failure).issue, json)
        }
        val large = "{\"a\":\"" + "x".repeat(17 * 1024) + "\"}"
        val failure = draft.copy(customBodyJson = large).toConfig(base)
        assertEquals(ProviderConfigIssue.CUSTOM_BODY_INVALID, assertIs<ProviderConfigParseResult.Failure>(failure).issue)
    }

    /** Vertex AI 项目与地域校验在转换草稿时生效。 */
    @Test
    fun `Vertex AI 官方地址要求合法项目与地域`() {
        val base = AiProviderConfig()
        val draft = ProviderConfigDraft(
            providerName = "V",
            protocol = ApiProtocol.GEMINI_VERTEX_AI,
            baseUrl = "https://aiplatform.googleapis.com/v1beta1",
            apiKey = "k",
            model = "gemini-4-neon",
            vertexProject = "",
            vertexLocation = "global",
        )
        assertEquals(ProviderConfigIssue.VERTEX_INVALID, assertIs<ProviderConfigParseResult.Failure>(draft.toConfig(base)).issue)
        val valid = draft.copy(vertexProject = "demo-project", vertexLocation = "us-central1").toConfig(base)
        val config = assertIs<ProviderConfigParseResult.Success>(valid).config
        assertEquals(ProviderTypes.GEMINI, config.providerType)
        assertEquals(com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode.VERTEX_AI, config.geminiEndpointMode)
        assertEquals("demo-project", config.vertexProject)
    }

    /** 思考覆写与模型能力校验：强制思考的模型不能关闭思考。 */
    @Test
    fun `模型协议与思考覆写生成有效运行配置`() {
        val config = AiProviderConfig(
            configId = "cfg",
            providerId = "custom-id",
            providerName = "Gateway",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "https://gateway.test/v1",
            apiKey = "key",
            model = "model-a",
            openAiEndpointMode = "chat_completions",
            models = listOf(
                com.joker.defthand.feature.ai.api.model.agent.ProviderModel(
                    modelKey = "m1",
                    modelId = "claude-x",
                    apiProtocolOverride = ApiProtocol.ANTHROPIC_MESSAGES.wireId,
                    baseUrlOverride = "https://gateway.test/anthropic",
                    reasoningOverride = true,
                    reasoningCapabilitiesOverride = com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities(
                        supportedEfforts = listOf(com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.HIGH),
                        mandatory = true,
                    ),
                ),
            ),
            selectedModelKey = "m1",
        )
        val runtime = config.toModelConfig("default")
        assertEquals(ProviderTypes.ANTHROPIC, runtime.providerType)
        assertEquals("https://gateway.test/anthropic", runtime.baseUrl)
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, runtime.apiProtocol)
        assertEquals(com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.DEFAULT, runtime.effectiveReasoningEffort)
        assertTrue(runtime.reasoningCapabilities?.mandatory == true)
    }

    /** 地址校验只接受带主机的 HTTP(S) 地址。 */
    @Test
    fun `地址必须为 http 地址`() {
        assertTrue("https://api.example.com/v1".isHttpUrl())
        assertFalse("ftp://api.example.com".isHttpUrl())
        assertFalse("https://".isHttpUrl())
    }

    /** 目录项生成的新建草稿保留认证与协议。 */
    @Test
    fun `目录项生成新建草稿`() {
        val profile = ProviderProfile(
            id = "builtin-openai",
            name = "OpenAI",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.OPENAI,
            baseUrl = "https://api.openai.com/v1",
            authMode = ProviderAuthModes.API_KEY,
            openAiEndpointMode = "responses",
            systemPrompt = "",
            protocol = ApiProtocol.OPENAI_RESPONSES,
        )
        val draft = ProviderConfigDraft.fromProfile(profile)
        assertEquals(ApiProtocol.OPENAI_RESPONSES, draft.protocol)
        assertEquals(ProviderAuthModes.OPENAI_CHATGPT, draft.accountAuthMode)
        assertFalse(draft.isNew.not())
    }

    /** 认证方式切回 API Key 时恢复原地址与原协议。 */
    @Test
    fun `认证方式切换恢复原始 API Key 连接`() {
        val original = ProviderConfigDraft(
            providerId = BuiltinProviders.XAI_ID,
            providerName = "xAI",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            baseUrl = "https://api.x.ai/v1",
        )
        val oauth = original.withAuthMode(ProviderAuthModes.XAI_GROK, original)
        assertEquals("https://cli-chat-proxy.grok.com/v1", oauth.baseUrl)
        assertEquals(ApiProtocol.OPENAI_RESPONSES, oauth.protocol)
        assertEquals(ProviderSourceTypes.XAI, oauth.providerSourceType)
        val restored = oauth.withAuthMode(ProviderAuthModes.API_KEY, original)
        assertEquals("https://api.x.ai/v1", restored.baseUrl)
        assertEquals(ApiProtocol.OPENAI_CHAT_COMPLETIONS, restored.protocol)
    }
    /** 当前模型选择写入模型目录并保留其余已保存模型。 */
    @Test
    fun `保存当前模型与模型级覆写`() {
        val base = AiProviderConfig(
            configId = "cfg-1",
            providerId = "custom-gateway",
            providerName = "Gateway",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "https://gateway.test/v1",
            apiKey = "key",
            models = listOf(
                com.joker.defthand.feature.ai.api.model.agent.ProviderModel(modelKey = "m1", modelId = "model-a", displayName = "Model A", contextWindow = 100000, maxOutputTokens = 8000),
                com.joker.defthand.feature.ai.api.model.agent.ProviderModel(modelKey = "m2", modelId = "model-b", displayName = "Model B"),
            ),
            selectedModelKey = "m1",
            model = "model-a",
        )
        val draft = ProviderConfigDraft.fromConfig(base).copy(
            model = "claude-x",
            modelKey = "",
            contextWindow = "200000",
            maxOutputTokens = "16000",
            supportsVision = false,
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
            modelProtocolOverride = ApiProtocol.ANTHROPIC_MESSAGES.wireId,
            modelBaseUrlOverride = "https://gateway.test/anthropic",
        )
        val parsed = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(base))
        val config = parsed.config
        assertEquals("model-b", config.models.last().modelId)
        assertEquals("claude-x", config.model)
        assertEquals(2, config.models.size)
        val active = assertNotNull(config.activeModel)
        assertEquals("claude-x", active.modelId)
        assertEquals(200000, active.contextWindowOverride)
        assertEquals(16000, active.maxOutputTokensOverride)
        assertFalse(active.supportsVision)
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES.wireId, active.apiProtocolOverride)
        assertEquals("https://gateway.test/anthropic", active.baseUrlOverride)
        assertEquals(true, active.reasoningOverride)
        val runtime = config.toModelConfig("default")
        assertEquals(ProviderTypes.ANTHROPIC, runtime.providerType)
        assertEquals("https://gateway.test/anthropic", runtime.baseUrl)
        assertEquals(ReasoningEffort.HIGH, runtime.effectiveReasoningEffort)
        assertEquals(200000, runtime.contextWindow)
    }

    /** 从配置还原当前模型覆写，保存时不再重复生成条目。 */
    @Test
    fun `已保存模型覆写还原为草稿并保持条目身份`() {
        val model = com.joker.defthand.feature.ai.api.model.agent.ProviderModel(
            modelKey = "m1",
            modelId = "model-a",
            displayName = "Model A",
            contextWindow = 100000,
            contextWindowOverride = 200000,
            maxOutputTokensOverride = 16000,
            reasoningOverride = true,
            apiProtocolOverride = ApiProtocol.OPENAI_CHAT_COMPLETIONS.wireId,
            baseUrlOverride = "https://gateway.test/v1",
            attachment = false,
            inputModalities = listOf(com.joker.defthand.feature.ai.api.model.agent.ModelModalities.TEXT),
        )
        val config = AiProviderConfig(
            configId = "cfg",
            providerId = "custom-gateway",
            providerName = "Gateway",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "https://gateway.test/v1",
            apiKey = "key",
            model = "model-a",
            models = listOf(model),
            selectedModelKey = "m1",
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.LOW,
        )
        val draft = ProviderConfigDraft.fromConfig(config)
        assertEquals("m1", draft.modelKey)
        assertEquals("model-a", draft.model)
        assertEquals("200000", draft.contextWindow)
        assertEquals("16000", draft.maxOutputTokens)
        assertFalse(draft.supportsVision)
        assertEquals(ApiProtocol.OPENAI_CHAT_COMPLETIONS.wireId, draft.modelProtocolOverride)
        assertEquals("https://gateway.test/v1", draft.modelBaseUrlOverride)
        val parsed = assertIs<ProviderConfigParseResult.Success>(draft.copy(modelBaseUrlOverride = "").toConfig(config))
        assertEquals(1, parsed.config.models.size)
        assertEquals("m1", parsed.config.models.single().modelKey)
        assertNull(parsed.config.models.single().baseUrlOverride)
    }

    /** 模型级地址必须为合法 HTTP(S) 地址，数字覆写必须为正整数。 */
    @Test
    fun `模型覆写校验非法输入`() {
        val base = AiProviderConfig(
            providerId = "custom-gateway",
            providerName = "Gateway",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "https://gateway.test/v1",
            apiKey = "key",
            model = "model-a",
        )
        val draft = ProviderConfigDraft.fromConfig(base)
        assertEquals(ProviderConfigIssue.MODEL_BASE_URL_INVALID, assertIs<ProviderConfigParseResult.Failure>(draft.copy(modelBaseUrlOverride = "ftp://bad").toConfig(base)).issue)
        assertEquals(ProviderConfigIssue.CONTEXT_WINDOW_INVALID, assertIs<ProviderConfigParseResult.Failure>(draft.copy(contextWindow = "abc").toConfig(base)).issue)
        assertEquals(ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID, assertIs<ProviderConfigParseResult.Failure>(draft.copy(maxOutputTokens = "0").toConfig(base)).issue)
        assertEquals(ProviderConfigIssue.MODEL_MISSING, assertIs<ProviderConfigParseResult.Failure>(draft.copy(model = "").toConfig(base)).issue)
    }

    /** 非订阅连接强制思考时仍沿用所选强度，订阅连接不开放模型级协议覆写。 */
    @Test
    fun `模型级覆写遵循连接能力与所选强度`() {
        val custom = ProviderConfigDraft(
            providerId = "custom-gateway",
            providerName = "Gateway",
            protocol = ApiProtocol.OPENAI_RESPONSES,
            baseUrl = "https://gateway.test/v1",
            apiKey = "key",
            model = "claude-x",
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
            modelProtocolOverride = ApiProtocol.ANTHROPIC_MESSAGES.wireId,
            modelBaseUrlOverride = "https://gateway.test/anthropic",
        )
        assertTrue(custom.supportsModelProtocolOverride)
        val config = assertIs<ProviderConfigParseResult.Success>(custom.toConfig(AiProviderConfig())).config
        assertEquals(ReasoningEffort.HIGH, config.toModelConfig("").effectiveReasoningEffort)
        assertTrue(config.models.single().supportsProtocolOverride.not() || config.supportsModelProtocolOverride)
        val oauth = custom.withAuthMode(ProviderAuthModes.OPENAI_CHATGPT, custom)
        assertFalse(oauth.supportsModelProtocolOverride)
        assertEquals("", oauth.modelProtocolOverride)
        val oauthConfig = assertIs<ProviderConfigParseResult.Success>(oauth.toConfig(AiProviderConfig(), requireModel = false)).config
        assertNull(oauthConfig.models.singleOrNull()?.apiProtocolOverride)
        assertNull(oauthConfig.models.singleOrNull()?.baseUrlOverride)
    }

    /** 新建内置连接保存时保留服务商来源，供运行时按品牌解析请求字段。 */
    @Test
    fun `新建内置连接保存保留来源与思考强度`() {
        val draft = ProviderConfigDraft(
            providerId = BuiltinProviders.XAI_ID,
            providerName = "xAI",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.XAI,
            protocol = ApiProtocol.OPENAI_RESPONSES,
            baseUrl = "https://api.x.ai/v1",
            apiKey = "key",
            model = "grok-4",
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
        )
        val config = assertIs<ProviderConfigParseResult.Success>(draft.toConfig(AiProviderConfig())).config
        assertEquals(ProviderSourceTypes.XAI, config.providerSourceType)
        assertEquals("grok-4", config.model)
        assertEquals("grok-4", config.models.single().modelId)
        assertEquals(true, config.models.single().reasoningOverride)
        assertEquals(ReasoningEffort.HIGH, config.toModelConfig("").effectiveReasoningEffort)
        assertTrue(config.models.single().modelKey.isNotBlank())
    }

    /** 已保存内置连接保留了创建时选择的非专属协议时，候选仍包含当前协议。 */
    @Test
    fun `已保存内置连接保留当前协议候选`() {
        val saved = ProviderConfigDraft(
            configId = "saved",
            providerId = BuiltinProviders.KIMI_ID,
            protocol = ApiProtocol.GEMINI_INTERACTIONS,
        )
        assertEquals(listOf(ApiProtocol.GEMINI_INTERACTIONS) + ApiProtocol.UNIVERSAL, saved.allowedProtocols)
    }

}
