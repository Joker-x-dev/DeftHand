package com.joker.defthand.feature.ai.api.imagegen

import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.DoubaoImageConfig
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsCodec
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsCodec
import com.joker.defthand.feature.ai.api.datastore.QwenImageConfig
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelPresets
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenSizeMapper
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * AI 生图设置、能力规格与运行时配置解析测试。
 *
 * @author Joker.X
 */
class ImageGenSettingsTest {

    @Test
    fun defaultsAreDisabledAndCodecRoundTrips() {
        val defaults = ImageGenSettings()
        assertFalse(defaults.enabled)
        assertEquals(ImageGenBackend.GEMINI, defaults.backend)
        assertEquals(ImageGenAspectRatio.AUTO, defaults.defaultAspectRatio)
        assertEquals(ImageGenResolution.R_1K, defaults.defaultResolution)
        assertEquals(ImageGenSettings.STANDALONE_LINK_ID, defaults.doubao.linkedProviderId)
        val custom = defaults.copy(
            enabled = true,
            backend = ImageGenBackend.QWEN,
            defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
            defaultResolution = ImageGenResolution.R_2K,
            gemini = defaults.gemini.copy(endpointMode = "bad", model = " custom-model "),
            qwen = QwenImageConfig(region = AiSpeechRegion.SINGAPORE, promptExtend = false, watermark = true),
        )
        val decoded = ImageGenSettingsCodec.decodeOrNull(ImageGenSettingsCodec.encode(custom))
        assertNotNull(decoded)
        assertTrue(decoded.enabled)
        assertEquals(ImageGenBackend.QWEN, decoded.backend)
        assertEquals("custom-model", decoded.gemini.model)
        assertEquals(ImageGenGeminiEndpoint.AI_STUDIO, decoded.gemini.endpointMode)
        assertEquals(AiSpeechRegion.SINGAPORE, decoded.qwen.region)
        assertFalse(decoded.qwen.promptExtend)
        assertTrue(decoded.qwen.watermark)
        assertNull(ImageGenSettingsCodec.decodeOrNull("not-json"))
        assertNull(ImageGenSettingsCodec.decodeOrNull(null))
        val legacy = ImageGenSettingsCodec.decodeOrNull("{\"enabled\":true,\"unknown\":1}")
        assertEquals(true, legacy?.enabled)
    }

    @Test
    fun credentialsAreSeparateAndRedacted() {
        val credentials = ImageGenCredentials(geminiApiKey = "secret-key")
        assertFalse(credentials.toString().contains("secret-key"))
        assertEquals("secret-key", credentials.value(ImageGenBackend.GEMINI))
        assertEquals("", credentials.clear(ImageGenBackend.GEMINI).geminiApiKey)
        val settingsJson = ImageGenSettingsCodec.encode(ImageGenSettings(enabled = true))
        assertFalse(settingsJson.contains("secret-key"))
        val credentialsJson = ImageGenCredentialsCodec.encode(credentials)
        assertEquals(credentials, ImageGenCredentialsCodec.decodeOrNull(credentialsJson))
    }

    @Test
    fun credentialAndBaseUrlStayBoundAndHttpsIsEnforced() {
        val beijing = provider(
            configId = BuiltinProviders.BAILIAN_ID,
            providerId = BuiltinProviders.BAILIAN_ID,
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            apiKey = "sk-beijing",
            headers = listOf(ProviderCustomHeader("X-Tenant", "bj")),
        ).copy(providerSourceType = ProviderSourceTypes.BAILIAN)
        val standalone = ImageGenSettingsRepository.resolveRuntimeConfigPure(
            settings = ImageGenSettings(
                enabled = true,
                backend = ImageGenBackend.QWEN,
                qwen = QwenImageConfig(linkedProviderId = "", region = AiSpeechRegion.SINGAPORE),
            ),
            credentials = ImageGenCredentials(qwenApiKey = "sk-singapore"),
            allProviders = listOf(beijing),
        )
        assertEquals("https://dashscope-intl.aliyuncs.com", standalone.baseUrl)
        assertEquals("sk-singapore", standalone.apiKey)
        assertTrue(standalone.customHeaders.isEmpty())
        assertTrue(standalone.isReady)
        assertFalse(standalone.toString().contains("sk-singapore"))

        val linked = ImageGenSettingsRepository.resolveRuntimeConfigPure(
            settings = ImageGenSettings(
                enabled = true,
                backend = ImageGenBackend.QWEN,
                qwen = QwenImageConfig(
                    linkedProviderId = BuiltinProviders.BAILIAN_ID,
                    region = AiSpeechRegion.SINGAPORE,
                    baseUrl = "https://evil.example.com",
                ),
            ),
            credentials = ImageGenCredentials(),
            allProviders = listOf(beijing),
        )
        assertEquals("https://dashscope.aliyuncs.com", linked.baseUrl)
        assertEquals("sk-beijing", linked.apiKey)
        assertEquals(1, linked.customHeaders.size)

        assertNotNull(ImageGenSettingsRepository.validateEndpointUrl("http://api.openai.com/v1"))
        assertNull(ImageGenSettingsRepository.validateEndpointUrl("https://api.openai.com/v1"))
        assertNull(ImageGenSettingsRepository.validateEndpointUrl("http://127.0.0.1:8080/v1"))
        assertNotNull(ImageGenSettingsRepository.validateEndpointUrl(""))
        assertEquals(
            "https://api.siliconflow.cn/v1",
            ImageGenSettingsRepository.normalizeSiliconFlowEndpoint("https://api.siliconflow.cn/", "fallback"),
        )
    }

    @Test
    fun linkedProvidersFilterOauthAndMatchBackend() {
        val repo = ImageGenSettingsRepository(
            settingsStoreDataSource = object : com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSource {
                override suspend fun readSettings(): ImageGenSettings? = null
                override suspend fun writeSettings(settings: ImageGenSettings) = Result.success(Unit)
            },
            credentialsStoreDataSource = object : com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSource {
                override suspend fun readCredentials(): ImageGenCredentials = ImageGenCredentials()
                override suspend fun writeCredentials(credentials: ImageGenCredentials) = Result.success(Unit)
            },
            providerConfigRepository = FakeProviders(),
        )
        val providers = listOf(
            provider("gem", BuiltinProviders.GEMINI_ID, "https://generativelanguage.googleapis.com/v1beta", "g-key").copy(providerType = ProviderTypes.GEMINI),
            provider("oauth", BuiltinProviders.GEMINI_ID, "https://generativelanguage.googleapis.com/v1beta", "").copy(
                providerType = ProviderTypes.GEMINI,
                authMode = ProviderAuthModes.OPENAI_CHATGPT,
            ),
            provider("ark", "ark", "https://ark.cn-beijing.volces.com/api/v3", "d-key").copy(providerName = "火山方舟"),
            provider("bailian", BuiltinProviders.BAILIAN_ID, "https://dashscope.aliyuncs.com/compatible-mode/v1", "q-key").copy(providerSourceType = ProviderSourceTypes.BAILIAN),
        )
        assertEquals(listOf("gem"), repo.availableLinkedProviders(ImageGenBackend.GEMINI, providers).map { it.id })
        assertTrue(repo.availableLinkedProviders(ImageGenBackend.GEMINI, providers).single().hasApiKey)
        assertEquals(listOf("ark"), repo.availableLinkedProviders(ImageGenBackend.DOUBAO, providers).map { it.id })
        assertEquals(listOf("bailian"), repo.availableLinkedProviders(ImageGenBackend.QWEN, providers).map { it.id })
    }

    @Test
    fun modelCapabilitiesClampAndKeepDeprecationNoticeScoped() {
        val lite = ImageGenModelCapability.resolve(ImageGenBackend.GEMINI, "gemini-3.1-flash-lite-image")
        assertEquals(listOf(ImageGenResolution.R_1K), lite.supportedResolutions)
        assertEquals(ImageGenResolution.R_1K, lite.clampResolution(ImageGenResolution.R_4K))
        assertEquals(1, lite.maxReferenceImages)
        val legacy = ImageGenModelCapability.resolve(ImageGenBackend.GEMINI, "gemini-2.5-flash-image")
        assertFalse(legacy.sendsResolutionParam)
        assertEquals(3, legacy.maxReferenceImages)
        val pro = ImageGenModelCapability.resolve(ImageGenBackend.GEMINI, "gemini-nano-banana-2.1")
        assertEquals(ImageGenResolution.R_2K, pro.clampResolution(ImageGenResolution.R_2K))
        assertEquals(14, pro.maxReferenceImages)

        val retiredOfficial = ImageGenModelCapability.resolve(ImageGenBackend.OPENAI_COMPATIBLE, "gpt-image-1", "https://api.openai.com/v1")
        assertNotNull(retiredOfficial.deprecationNotice)
        assertTrue(retiredOfficial.resolutionIsQualityTier)
        assertNull(ImageGenModelCapability.resolve(ImageGenBackend.OPENAI_COMPATIBLE, "gpt-image-1", "https://relay.example.com/v1").deprecationNotice)
        assertEquals(listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K), retiredOfficial.supportedResolutions)

        val doubaoLite = ImageGenModelCapability.resolve(ImageGenBackend.DOUBAO, "doubao-seedream-5-0-lite-260128")
        assertEquals(listOf(ImageGenResolution.R_2K, ImageGenResolution.R_4K), doubaoLite.supportedResolutions)
        assertEquals(ImageGenResolution.R_2K, doubaoLite.clampResolution(ImageGenResolution.R_1K))
        assertEquals(14, doubaoLite.maxReferenceImages)
        val doubao55 = ImageGenModelCapability.resolve(ImageGenBackend.DOUBAO, "doubao-seedream-5-5-261028")
        assertEquals(ImageGenResolution.R_1K, doubao55.clampResolution(ImageGenResolution.R_4K))
        val customEndpoint = ImageGenModelCapability.resolve(ImageGenBackend.DOUBAO, "ep-20261119-custom")
        assertEquals(ImageGenResolution.R_4K, customEndpoint.clampResolution(ImageGenResolution.R_4K))

        val schnell = ImageGenModelCapability.resolve(ImageGenBackend.SILICONFLOW, "black-forest-labs/FLUX.1-schnell")
        assertEquals(listOf(ImageGenResolution.R_1K), schnell.supportedResolutions)
        assertFalse(schnell.supportsEdit)
        assertEquals(0, schnell.maxReferenceImages)
        val edit = ImageGenModelCapability.resolve(ImageGenBackend.SILICONFLOW, "Qwen/Qwen-Image-Edit-2509")
        assertTrue(edit.supportsEdit)
        assertEquals(1, edit.maxReferenceImages)
        assertEquals(listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K), edit.supportedResolutions)
        assertFalse(ImageGenModelPresets.OPENAI_COMPATIBLE.any { it.id == "gpt-image-1" })
    }

    @Test
    fun sizeMapperCoversChannelsAndPortraitEdit() {
        assertEquals("auto", ImageGenSizeMapper.openAiSize(ImageGenAspectRatio.AUTO, "gpt-image-2.6-flare"))
        assertEquals("1536x1024", ImageGenSizeMapper.openAiSize(ImageGenAspectRatio.RATIO_16_9, "gpt-image-2.6-flare"))
        assertEquals("1792x1024", ImageGenSizeMapper.openAiSize(ImageGenAspectRatio.RATIO_16_9, "dall-e-3"))
        assertNull(ImageGenSizeMapper.openAiQuality("auto", ImageGenResolution.R_1K))
        assertEquals("high", ImageGenSizeMapper.openAiQuality("auto", ImageGenResolution.R_2K))
        assertEquals("low", ImageGenSizeMapper.openAiQuality("low", ImageGenResolution.R_2K))
        assertEquals("2k", ImageGenSizeMapper.xaiResolution(ImageGenResolution.R_2K))
        assertEquals("1024x576", ImageGenSizeMapper.siliconFlowImageSize("black-forest-labs/FLUX.1-schnell", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_1K))
        assertEquals("1664x928", ImageGenSizeMapper.siliconFlowImageSize("Qwen/Qwen-Image", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K))
        assertEquals("4K", ImageGenSizeMapper.doubaoSize(ImageGenAspectRatio.AUTO, ImageGenResolution.R_4K, "ep-custom"))
        assertEquals("1K", ImageGenSizeMapper.doubaoSize(ImageGenAspectRatio.AUTO, ImageGenResolution.R_4K, "doubao-seedream-5-5-261028"))
        assertEquals("1024x1024", ImageGenSizeMapper.doubaoSize(ImageGenAspectRatio.RATIO_1_1, ImageGenResolution.R_1K, "doubao-seedream-5-5-261028"))
        val qwenPortrait = ImageGenSizeMapper.qwenSize(ImageGenAspectRatio.AUTO, ImageGenResolution.R_2K, isEdit = true, referenceAspectRatio = 0.75f)
        assertNotNull(qwenPortrait)
        val (w, h) = qwenPortrait!!.split("*").map(String::toInt)
        assertTrue(w < h)
        assertTrue(w % 16 == 0 && h % 16 == 0)
        assertTrue(w.toLong() * h.toLong() <= 2048L * 2048L)
        assertNull(ImageGenSizeMapper.qwenSize(ImageGenAspectRatio.AUTO, ImageGenResolution.R_1K, isEdit = true, referenceAspectRatio = 0.75f))
        assertEquals("1280*720", ImageGenSizeMapper.qwenSize(ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_1K, isEdit = false))
        assertEquals("2688*1536", ImageGenSizeMapper.qwenSize(ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K, isEdit = false))
    }

    private fun provider(
        configId: String,
        providerId: String,
        baseUrl: String,
        apiKey: String,
        headers: List<ProviderCustomHeader> = emptyList(),
    ): AiProviderConfig = AiProviderConfig(
        configId = configId,
        providerId = providerId,
        providerName = providerId,
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        baseUrl = baseUrl,
        apiKey = apiKey,
        customHeaders = headers,
    )

    private class FakeProviders : com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository {
        override val configs = kotlinx.coroutines.flow.MutableStateFlow<List<AiProviderConfig>>(emptyList())
        override val selectedConfigId = kotlinx.coroutines.flow.MutableStateFlow("")
        override val selectedConfig = kotlinx.coroutines.flow.MutableStateFlow<AiProviderConfig?>(null)
        override val config = kotlinx.coroutines.flow.MutableStateFlow(AiProviderConfig())
        override suspend fun addConfig(config: AiProviderConfig): Result<AiProviderConfig> = Result.success(config)
        override suspend fun updateConfig(config: AiProviderConfig): Result<Unit> = Result.success(Unit)
        override suspend fun deleteConfig(configId: String): Result<Unit> = Result.success(Unit)
        override suspend fun selectConfig(configId: String): Result<Unit> = Result.success(Unit)
        override suspend fun restoreDefault(): Result<Unit> = Result.success(Unit)
        override suspend fun reload(): Result<List<AiProviderConfig>> = Result.success(emptyList())
        override suspend fun saveModel(configId: String, model: com.joker.defthand.feature.ai.api.model.agent.ProviderModel, select: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun deleteModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)
        override suspend fun importModels(configId: String, models: List<com.joker.defthand.feature.ai.api.model.agent.ProviderModel>, selectFirst: Boolean): Result<Int> = Result.success(models.size)
        override suspend fun selectModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)
        override suspend fun setModelEnabled(configId: String, modelKey: String, enabled: Boolean): Result<Unit> = Result.success(Unit)
    }
}