package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceRegistry
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.repository.ProviderModelCatalog
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 云端供应商目录、协议 URL、模型覆写与官方模型目录测试。
 */
class ProviderProtocolAlignmentTest {

    /** 内置目录包含全部云端服务商且协议与认证方式正确。 */
    @Test
    fun `内置目录覆盖全部云端服务商`() {
        assertEquals(15, BuiltinProviders.PROVIDERS.size)
        assertEquals(
            listOf(
                "builtin-openai", "builtin-anthropic", "builtin-gemini", "builtin-xai", "builtin-deepseek",
                "builtin-dashscope", "builtin-volcengine", "builtin-zhipu", "builtin-hunyuan", "builtin-kimi",
                "builtin-minimax", "builtin-mimo", "builtin-stepfun", "builtin-openrouter", "builtin-siliconflow",
            ),
            BuiltinProviders.PROVIDERS.map { it.id },
        )
        val openai = BuiltinProviders.providerById(BuiltinProviders.OPENAI_ID)!!
        assertEquals(ApiProtocol.OPENAI_RESPONSES, openai.toProviderConfig().effectiveProtocol)
        assertEquals(ProviderAuthModes.OPENAI_CHATGPT, openai.accountAuthMode)
        val anthropic = BuiltinProviders.providerById(BuiltinProviders.ANTHROPIC_ID)!!
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, anthropic.toProviderConfig().effectiveProtocol)
        val gemini = BuiltinProviders.providerById(BuiltinProviders.GEMINI_ID)!!
        assertEquals(ApiProtocol.GEMINI_INTERACTIONS, gemini.toProviderConfig().effectiveProtocol)
        assertTrue(gemini.toProviderConfig().effectiveProtocol.isGemini)
        val xai = BuiltinProviders.providerById(BuiltinProviders.XAI_ID)!!
        assertEquals(ApiProtocol.OPENAI_RESPONSES, xai.toProviderConfig().effectiveProtocol)
        assertEquals(ProviderAuthModes.XAI_GROK, xai.accountAuthMode)
        val deepseek = BuiltinProviders.providerById(BuiltinProviders.DEEPSEEK_ID)!!
        assertEquals("https://api.deepseek.com/anthropic", deepseek.baseUrl)
        assertEquals(ProviderTypes.ANTHROPIC, deepseek.providerType)
        BuiltinProviders.providerById(BuiltinProviders.VOLCENGINE_ID)!!.let {
            assertEquals("https://ark.cn-beijing.volces.com/api/v3", it.baseUrl)
            assertEquals(ApiProtocol.OPENAI_RESPONSES, it.toProviderConfig().effectiveProtocol)
        }
        BuiltinProviders.providerById(BuiltinProviders.HUNYUAN_ID)!!.let {
            assertEquals("https://tokenhub.tencentmaas.com/v1", it.baseUrl)
            assertEquals(ApiProtocol.OPENAI_RESPONSES, it.toProviderConfig().effectiveProtocol)
        }
        BuiltinProviders.providerById(BuiltinProviders.ZHIPU_ID)!!.let {
            assertEquals("https://open.bigmodel.cn/api/v1", it.baseUrl)
            assertEquals(ApiProtocol.OPENAI_RESPONSES, it.toProviderConfig().effectiveProtocol)
        }
    }

    /** 切换协议时只替换已知官方默认地址，保留用户自定义地址。 */
    @Test
    fun `内置服务商协议切换替换官方地址`() {
        assertEquals(
            "https://api.deepseek.com",
            BuiltinProviders.switchBaseUrlForProtocol(BuiltinProviders.DEEPSEEK_ID, "https://api.deepseek.com/anthropic", ApiProtocol.OPENAI_CHAT_COMPLETIONS),
        )
        assertEquals(
            "https://api.moonshot.cn/v1",
            BuiltinProviders.switchBaseUrlForProtocol(BuiltinProviders.KIMI_ID, "https://api.moonshot.cn/anthropic", ApiProtocol.OPENAI_CHAT_COMPLETIONS),
        )
        assertEquals(
            "https://custom.example/anthropic",
            BuiltinProviders.switchBaseUrlForProtocol(BuiltinProviders.KIMI_ID, "https://custom.example/anthropic", ApiProtocol.OPENAI_CHAT_COMPLETIONS),
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/apps/anthropic",
            BuiltinProviders.switchBaseUrlForProtocol(BuiltinProviders.BAILIAN_ID, "https://dashscope.aliyuncs.com/compatible-mode/v1", ApiProtocol.ANTHROPIC_MESSAGES),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta",
            BuiltinProviders.switchBaseUrlForProtocol(null, "https://generativelanguage.googleapis.com/v1beta", ApiProtocol.GEMINI_GENERATE_CONTENT),
        )
    }

    /** 各线协议的请求地址按官方路径拼接并避免重复版本段。 */
    @Test
    fun `各协议 URL 按端点形态拼接`() {
        assertEquals("https://api.example.com/v1/chat/completions", ProviderUrls.openAiChatCompletionsUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/responses", ProviderUrls.openAiResponsesUrl("https://api.example.com/v1"))
        assertEquals("https://api.anthropic.com/v1/messages", ProviderUrls.anthropicMessagesUrl("https://api.anthropic.com"))
        assertEquals("https://api.anthropic.com/v1/messages", ProviderUrls.anthropicMessagesUrl("https://api.anthropic.com/v1"))
        assertEquals("https://api.anthropic.com/v1/models", ProviderUrls.anthropicModelsUrl("https://api.anthropic.com/v1/"))
        assertEquals("https://generativelanguage.googleapis.com/v1beta/interactions", ProviderUrls.geminiInteractionsUrl("https://generativelanguage.googleapis.com"))
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models", ProviderUrls.geminiModelsUrl("https://generativelanguage.googleapis.com"))
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-neon:streamGenerateContent?alt=sse",
            ProviderUrls.geminiStreamGenerateContentUrl("https://generativelanguage.googleapis.com/v1beta", "models/gemini-4-neon"),
        )
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1beta1/projects/demo-project/locations/us-central1/publishers/google/models/gemini-4-neon:streamGenerateContent?alt=sse",
            ProviderUrls.vertexStreamGenerateContentUrl("https://aiplatform.googleapis.com/v1beta1", "gemini-4-neon", "demo-project", "us-central1"),
        )
        assertEquals(
            "https://aiplatform.eu.rep.googleapis.com/v1beta1/projects/demo/locations/eu/publishers/google/models/gemini-4-neon:streamGenerateContent?alt=sse",
            ProviderUrls.vertexStreamGenerateContentUrl("https://aiplatform.googleapis.com", "gemini-4-neon", "demo", "eu"),
        )
    }

    /** 推理预览地址覆盖六种协议并拒绝非法地址。 */
    @Test
    fun `推理 POST 预览覆盖六种协议`() {
        assertEquals("https://x.test/v1/messages", ProviderUrls.previewInferenceUrl(ApiProtocol.ANTHROPIC_MESSAGES, "https://x.test/v1"))
        assertEquals("https://x.test/v1/responses", ProviderUrls.previewInferenceUrl(ApiProtocol.OPENAI_RESPONSES, "https://x.test/v1"))
        assertEquals("https://x.test/v1/chat/completions", ProviderUrls.previewInferenceUrl(ApiProtocol.OPENAI_CHAT_COMPLETIONS, "https://x.test/v1"))
        assertEquals("https://x.test/v1/interactions", ProviderUrls.previewInferenceUrl(ApiProtocol.GEMINI_INTERACTIONS, "https://x.test/v1"))
        assertEquals(
            "https://x.test/v1beta/models/{model}:streamGenerateContent?alt=sse",
            ProviderUrls.previewInferenceUrl(ApiProtocol.GEMINI_GENERATE_CONTENT, "https://x.test"),
        )
        assertEquals(
            "https://aiplatform.googleapis.com/v1beta1/projects/p/locations/global/publishers/google/models/{model}:streamGenerateContent?alt=sse",
            ProviderUrls.previewInferenceUrl(ApiProtocol.GEMINI_VERTEX_AI, "https://aiplatform.googleapis.com", "p", "global"),
        )
        assertNull(ProviderUrls.previewInferenceUrl(ApiProtocol.OPENAI_RESPONSES, "bad-url"))
    }

    /** Vertex AI 对话只接受 Gemini 4 系列并校验项目与地域。 */
    @Test
    fun `Vertex AI 参数校验`() {
        val base = AiProviderConfig(
            providerId = "custom",
            providerType = ProviderTypes.GEMINI,
            geminiEndpointMode = GeminiEndpointMode.VERTEX_AI,
            baseUrl = "https://aiplatform.googleapis.com/v1beta1",
            apiKey = "k",
            vertexProject = "demo-project",
            vertexLocation = "us-central1",
            model = "gemini-4-neon",
        )
        assertTrue(base.toModelConfig("").apiProtocol == ApiProtocol.GEMINI_VERTEX_AI)
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1beta1/projects/demo-project/locations/us-central1/publishers/google/models/gemini-4-neon:streamGenerateContent?alt=sse",
            ProviderUrls.resolveInferenceUrl(base, "gemini-4-neon"),
        )
        assertFailsWith<IllegalArgumentException> {
            ProviderUrls.previewInferenceUrl(ApiProtocol.GEMINI_VERTEX_AI, "https://aiplatform.googleapis.com")
                ?.let { ProviderUrls.vertexStreamGenerateContentUrl("https://aiplatform.googleapis.com", "gemini-3.5-flash", "demo", "global") }
        }
        assertFailsWith<IllegalArgumentException> {
            ProviderUrls.validateVertexChatEndpoint("http://aiplatform.googleapis.com", "", "global")
        }
        assertFailsWith<IllegalArgumentException> {
            ProviderUrls.validateVertexChatEndpoint("https://aiplatform.googleapis.com", "", "global")
        }
        assertFailsWith<IllegalArgumentException> {
            ProviderUrls.validateVertexChatEndpoint("https://aiplatform.googleapis.com", "bad/project", "global")
        }
        assertFailsWith<IllegalArgumentException> {
            ProviderUrls.validateVertexChatEndpoint("https://aiplatform.googleapis.com", "demo", "global?x=1")
        }
        val scoped = "https://aiplatform.googleapis.com/v1beta1/projects/demo/locations/us/publishers/google/models/gemini-4-neon"
        ProviderUrls.validateVertexChatEndpoint(scoped, "demo", "us")
        assertFailsWith<IllegalArgumentException> { ProviderUrls.validateVertexChatEndpoint(scoped, "other", "us") }
    }

    /** 来源解析不把自定义兼容网关识别为原厂，内置空来源按标识识别。 */
    @Test
    fun `来源类型解析按认证与内置身份收敛`() {
        assertEquals(
            ProviderSourceTypes.HUNYUAN,
            ProviderSourceRegistry.resolve(providerId = null, sourceType = ProviderSourceTypes.CUSTOM, baseUrl = "https://tokenhub.tencentmaas.com/v1", providerType = ProviderTypes.OPENAI_COMPATIBLE),
        )
        assertEquals(
            ProviderSourceTypes.VOLCENGINE,
            ProviderSourceRegistry.resolve(providerId = null, sourceType = ProviderSourceTypes.CUSTOM, baseUrl = "https://ark.cn-beijing.volces.com/api/v3", providerType = ProviderTypes.OPENAI_COMPATIBLE),
        )
        assertEquals(
            ProviderSourceTypes.CUSTOM,
            ProviderSourceRegistry.resolve(providerId = null, sourceType = ProviderSourceTypes.CUSTOM, baseUrl = "https://my-gateway.example/v1", providerType = ProviderTypes.OPENAI_COMPATIBLE),
        )
        val builtinEmptySource = AiProviderConfig(
            providerId = BuiltinProviders.BAILIAN_ID,
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = "",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        )
        assertEquals(ProviderSourceTypes.BAILIAN, ProviderSourceRegistry.resolve(builtinEmptySource))
        val custom = AiProviderConfig(providerId = "custom", providerType = ProviderTypes.ANTHROPIC, providerSourceType = "custom", baseUrl = "https://gateway.test/anthropic")
        assertEquals(ProviderSourceTypes.CUSTOM, ProviderSourceRegistry.resolve(custom))
    }

    /** 单模型协议覆写仅在非订阅、非内置 Gemini 且基础协议可覆写时开放。 */
    @Test
    fun `模型协议覆写能力规则`() {
        val custom = AiProviderConfig(
            providerId = "custom",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "https://gateway.test/v1",
            apiKey = "k",
            model = "gpt-x",
        )
        assertTrue(custom.supportsModelProtocolOverride)
        val override = ProviderModel(
            modelKey = "m",
            modelId = "claude-x",
            apiProtocolOverride = ApiProtocol.ANTHROPIC_MESSAGES.wireId,
            baseUrlOverride = " https://gateway.test/anthropic ",
            contextWindowOverride = 200_000,
            maxOutputTokensOverride = 8_192,
        ).boundTo(custom)
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, custom.effectiveProtocolFor(override))
        assertEquals("https://gateway.test/anthropic", custom.effectiveBaseUrlFor(override))
        val runtime = custom.copy(models = listOf(override), selectedModelKey = "m").toModelConfig("")
        assertEquals(ProviderTypes.ANTHROPIC, runtime.providerType)
        assertEquals("https://gateway.test/anthropic", runtime.baseUrl)
        assertEquals(200_000, runtime.contextWindow)
        assertEquals(8_192, runtime.customBody.first { it.key == "max_tokens" }.value.toString().toInt())

        val invalid = override.copy(apiProtocolOverride = ApiProtocol.GEMINI_VERTEX_AI.wireId).boundTo(custom)
        assertEquals(ApiProtocol.OPENAI_CHAT_COMPLETIONS, custom.effectiveProtocolFor(invalid))

        val gemini = AiProviderConfig(providerId = BuiltinProviders.GEMINI_ID, providerType = ProviderTypes.GEMINI, baseUrl = "https://generativelanguage.googleapis.com/v1beta", apiKey = "k")
        assertFalse(gemini.supportsModelProtocolOverride)
        assertEquals(ApiProtocol.GEMINI_INTERACTIONS, gemini.effectiveProtocolFor(override))

        val oauth = custom.copy(authMode = ProviderAuthModes.OPENAI_CHATGPT)
        assertFalse(oauth.supportsModelProtocolOverride)
        assertEquals("https://chatgpt.com/backend-api/codex", oauth.effectiveBaseUrlFor(override))
        assertEquals(ApiProtocol.OPENAI_RESPONSES, oauth.effectiveProtocolFor(override))
    }

    /** 旧版单模型字段迁移为首个模型条目并保留原值。 */
    @Test
    fun `旧版单模型配置迁移`() {
        val legacy = AiProviderConfig(
            configId = "old",
            providerId = "builtin-deepseek",
            providerName = "DeepSeek",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.DEEPSEEK,
            baseUrl = "https://api.deepseek.com",
            apiKey = "k",
            model = "deepseek-chat",
            modelDisplayName = "DeepSeek Chat",
            contextWindow = 65536,
            supportsVision = false,
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
        ).normalized().withMigratedModels()
        assertEquals(1, legacy.models.size)
        val model = legacy.models.single()
        assertEquals(AiProviderConfig.LEGACY_MODEL_KEY, legacy.selectedModelKey)
        assertEquals("deepseek-chat", model.modelId)
        assertEquals("DeepSeek Chat", model.displayName)
        assertEquals(65536, model.effectiveContextWindow)
        assertFalse(model.supportsVision)
        assertEquals(legacy.effectiveReasoningEffort, legacy.copy(models = listOf(model)).toModelConfig("").effectiveReasoningEffort)
    }

    /** 官方模型目录按来源提供条目，内置 Gemini 禁用单模型覆写且 Vertex 过滤地域能力。 */
    @Test
    fun `官方模型目录能力与作用域`() {
        val catalog = ProviderModelCatalog()
        assertEquals(3, catalog.modelsForSource(ProviderSourceTypes.OPENAI, ApiProtocol.OPENAI_RESPONSES).size)
        assertEquals(6, catalog.modelsForSource(ProviderSourceTypes.GEMINI, ApiProtocol.GEMINI_INTERACTIONS).size)
        val customChat = AiProviderConfig(providerId = "custom", providerType = ProviderTypes.OPENAI_COMPATIBLE, providerSourceType = ProviderSourceTypes.CUSTOM, baseUrl = "https://gateway.test/v1")
        assertTrue(catalog.modelsForProvider(customChat).isEmpty())
        val customResponses = customChat.copy(openAiEndpointMode = "responses")
        assertEquals(3, catalog.modelsForProvider(customResponses).size)
        val customAnthropic = customResponses.copy(providerType = ProviderTypes.ANTHROPIC, providerSourceType = ProviderSourceTypes.CUSTOM, baseUrl = "https://gateway.test/anthropic")
        assertEquals(ProviderSourceTypes.CUSTOM, ProviderSourceRegistry.resolve(customAnthropic.copy(providerId = "custom")))
    }
}
