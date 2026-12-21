package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.DoubaoImageConfig
import com.joker.defthand.feature.ai.api.datastore.GeminiImageConfig
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.OpenAiImageConfig
import com.joker.defthand.feature.ai.api.datastore.QwenImageConfig
import com.joker.defthand.feature.ai.api.datastore.SiliconFlowImageConfig
import com.joker.defthand.feature.ai.api.datastore.XaiImageConfig
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import java.net.InetAddress
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 可关联为生图密钥来源的已有服务商。
 *
 * @param id 服务商配置标识
 * @param name 服务商显示名
 * @param hasApiKey 是否已配置 API Key
 * @param baseUrl 服务商接口根地址
 * @author Joker.X
 */
data class LinkedImageProviderOption(
    val id: String,
    val name: String,
    val hasApiKey: Boolean,
    val baseUrl: String,
)

/**
 * AI 生图设置与运行时配置仓库。
 *
 * 普通设置与独立凭据分开持久化；工具执行与设置页试画都通过本仓库解析出带认证信息的
 * [ImageGenRuntimeConfig]，保证密钥、接口地址与自定义请求头始终来自同一来源。
 *
 * @param settingsStoreDataSource 生图设置本地数据源
 * @param credentialsStoreDataSource 生图凭据本地数据源
 * @param providerConfigRepository 模型供应商配置仓库，用于关联已有服务商
 * @author Joker.X
 */
@Singleton
class ImageGenSettingsRepository @Inject constructor(
    private val settingsStoreDataSource: ImageGenSettingsStoreDataSource,
    private val credentialsStoreDataSource: ImageGenCredentialsStoreDataSource,
    private val providerConfigRepository: AiProviderConfigRepository,
) {

    /**
     * 读取生图设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun settings(): ImageGenSettings = settingsStoreDataSource.readSettings() ?: ImageGenSettings()

    /**
     * 保存生图设置。
     *
     * @param settings 生图设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun save(settings: ImageGenSettings): Result<Unit> =
        settingsStoreDataSource.writeSettings(settings.normalized())

    /**
     * 读取生图独立凭据。
     *
     * @return 已保存凭据，未保存时为空凭据
     * @throws ImageGenCredentialsUnavailable 密文无法解密时
     * @author Joker.X
     */
    suspend fun credentials(): ImageGenCredentials = credentialsStoreDataSource.readCredentials()

    /**
     * 保存生图独立凭据。
     *
     * @param credentials 生图凭据
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveCredentials(credentials: ImageGenCredentials): Result<Unit> =
        credentialsStoreDataSource.writeCredentials(credentials)

    /**
     * 查询可用于指定渠道的已有服务商列表。
     *
     * @param backend 生图渠道
     * @param providers 已有服务商配置
     * @return 过滤掉订阅账号后的可关联项
     * @author Joker.X
     */
    fun availableLinkedProviders(
        backend: ImageGenBackend,
        providers: List<AiProviderConfig>,
    ): List<LinkedImageProviderOption> {
        // 自动匹配的首项与运行时来源一致，豆包仅支持显式关联。
        val preferred = pickWithKey(providers, backend)
        return providers
            .sortedByDescending { it === preferred }
            .filter { provider -> !ProviderAuthModes.isOAuth(provider.authMode) && matchesBackend(provider, backend) }
            .map { provider ->
                LinkedImageProviderOption(
                    id = provider.configId,
                    name = provider.providerName.ifBlank { provider.modelDisplayName }.ifBlank { provider.providerId },
                    hasApiKey = provider.apiKey.isNotBlank(),
                    baseUrl = provider.baseUrl.trim(),
                )
            }
    }

    /**
     * 解析当前保存的生图运行时配置。
     *
     * @param settingsOverride 覆盖的草稿设置，用于试画或保存前校验
     * @param credentialsOverride 覆盖的草稿凭据
     * @return 合并后的运行时配置
     * @author Joker.X
     */
    suspend fun resolveRuntimeConfig(
        settingsOverride: ImageGenSettings? = null,
        credentialsOverride: ImageGenCredentials? = null,
    ): ImageGenRuntimeConfig {
        val settings = settingsOverride ?: runCatching { settings() }.getOrDefault(ImageGenSettings())
        val credentials = credentialsOverride
            ?: runCatching { credentials() }.getOrDefault(ImageGenCredentials())
        return resolveRuntimeConfigPure(settings, credentials, providerConfigRepository.configs.value)
    }

    companion object {

        /**
         * 把草稿设置、凭据与已有服务商解析为运行时配置。
         *
         * 凭据与目标地址必须来自同一连接配置：选择独立模式或填写了独立 Key 时完全使用独立地址与地域，
         * 不继承关联服务商的地址与请求头；关联模式完全使用所选服务商的密钥、地址与平台字段。
         *
         * @param settings 生图设置
         * @param credentials 独立凭据
         * @param allProviders 已有服务商配置
         * @return 合并后的运行时配置
         * @author Joker.X
         */
        fun resolveRuntimeConfigPure(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig = when (settings.backend) {
            ImageGenBackend.GEMINI -> resolveGemini(settings, credentials, allProviders)
            ImageGenBackend.OPENAI_COMPATIBLE -> resolveOpenAi(settings, credentials, allProviders)
            ImageGenBackend.XAI -> resolveXai(settings, credentials, allProviders)
            ImageGenBackend.DOUBAO -> resolveDoubao(settings, credentials, allProviders)
            ImageGenBackend.QWEN -> resolveQwen(settings, credentials, allProviders)
            ImageGenBackend.SILICONFLOW -> resolveSiliconFlow(settings, credentials, allProviders)
        }

        /**
         * 判断已有服务商是否适配指定生图渠道。
         *
         * @param provider 已有服务商配置
         * @param backend 生图渠道
         * @return 适配时为 true
         * @author Joker.X
         */
        private fun matchesBackend(provider: AiProviderConfig, backend: ImageGenBackend): Boolean = when (backend) {
            ImageGenBackend.GEMINI ->
                provider.providerType == ProviderTypes.GEMINI || provider.providerSourceType == ProviderSourceTypes.GEMINI

            ImageGenBackend.OPENAI_COMPATIBLE -> isOpenAiCompatible(provider)
            ImageGenBackend.XAI -> provider.providerSourceType == ProviderSourceTypes.XAI ||
                provider.providerId == BuiltinProviders.XAI_ID ||
                provider.baseUrl.contains("api.x.ai", ignoreCase = true)

            ImageGenBackend.QWEN -> provider.providerSourceType == ProviderSourceTypes.BAILIAN ||
                provider.providerId == BuiltinProviders.BAILIAN_ID ||
                provider.baseUrl.contains("dashscope", ignoreCase = true) ||
                provider.baseUrl.contains("maas.aliyuncs.com", ignoreCase = true)

            ImageGenBackend.DOUBAO -> isOpenAiCompatible(provider) &&
                (provider.baseUrl.contains("volces.com", ignoreCase = true) ||
                    provider.providerName.contains("火山", ignoreCase = true) ||
                    provider.providerName.contains("豆包", ignoreCase = true) ||
                    provider.providerName.contains("方舟", ignoreCase = true))

            ImageGenBackend.SILICONFLOW -> provider.providerSourceType == ProviderSourceTypes.SILICONFLOW ||
                provider.providerId == BuiltinProviders.SILICONFLOW_ID ||
                provider.baseUrl.contains("siliconflow", ignoreCase = true)
        }

        /**
         * 判断服务商是否提供 OpenAI 兼容接口。
         *
         * @param provider 已有服务商配置
         * @return 兼容或自定义协议时为 true
         * @author Joker.X
         */
        private fun isOpenAiCompatible(provider: AiProviderConfig): Boolean =
            provider.providerType == ProviderTypes.OPENAI_COMPATIBLE || provider.providerType == ProviderTypes.CUSTOM

        /**
         * 查找关联服务商。
         *
         * @param linkedProviderId 关联标识，空字符串走自动匹配
         * @param allProviders 已有服务商配置
         * @param autoMatch 自动匹配规则
         * @return 命中的服务商，独立模式或未命中时为 null
         * @author Joker.X
         */
        private fun findLinkedProvider(
            linkedProviderId: String,
            allProviders: List<AiProviderConfig>,
            autoMatch: (List<AiProviderConfig>) -> AiProviderConfig?,
        ): AiProviderConfig? {
            val trimmed = linkedProviderId.trim()
            if (trimmed == ImageGenSettings.STANDALONE_LINK_ID) return null
            if (trimmed.isNotEmpty()) {
                return allProviders.firstOrNull { it.configId == trimmed && !ProviderAuthModes.isOAuth(it.authMode) }
            }
            return autoMatch(allProviders)
        }

        /**
         * 按可用 API Key 优先挑选指定渠道的服务商。
         *
         * @param providers 候选服务商
         * @param backend 生图渠道
         * @return 可用服务商，未找到时为 null
         * @author Joker.X
         */
        private fun pickWithKey(
            providers: List<AiProviderConfig>,
            backend: ImageGenBackend,
        ): AiProviderConfig? {
            val preferredId = when (backend) {
                ImageGenBackend.GEMINI -> BuiltinProviders.GEMINI_ID
                ImageGenBackend.OPENAI_COMPATIBLE -> BuiltinProviders.OPENAI_ID
                ImageGenBackend.XAI -> BuiltinProviders.XAI_ID
                ImageGenBackend.QWEN -> BuiltinProviders.BAILIAN_ID
                ImageGenBackend.SILICONFLOW -> BuiltinProviders.SILICONFLOW_ID
                ImageGenBackend.DOUBAO -> return null
            }
            val candidates = providers.filter {
                !ProviderAuthModes.isOAuth(it.authMode) && it.apiKey.isNotBlank() && matchesBackend(it, backend)
            }
            return candidates.firstOrNull { it.providerId == preferredId } ?: candidates.firstOrNull()
        }

        /** 解析 Gemini 配置。 */
        private fun resolveGemini(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.gemini
            val standaloneKey = credentials.geminiApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { providers ->
                pickWithKey(providers, ImageGenBackend.GEMINI)
            }
            val endpointMode = if (linked != null) {
                if (linked.isVertexProvider()) ImageGenGeminiEndpoint.VERTEX_AI else ImageGenGeminiEndpoint.AI_STUDIO
            } else {
                ImageGenGeminiEndpoint.normalize(cfg.endpointMode)
            }
            val defaultUrl = if (endpointMode == ImageGenGeminiEndpoint.VERTEX_AI) {
                ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL
            } else {
                ImageGenGeminiEndpoint.DEFAULT_BASE_URL
            }
            val baseUrl = if (linked != null) linked.baseUrl.trim().ifEmpty { defaultUrl } else cfg.baseUrl.trim().ifEmpty { defaultUrl }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.GEMINI,
                model = cfg.model.trim().ifEmpty { GeminiImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
                geminiEndpointMode = endpointMode,
                // 已有关联服务商没有独立的 Vertex 项目与地域字段，关联模式使用 Express 全局端点。
                vertexProject = if (linked != null) "" else cfg.vertexProject.trim(),
                vertexLocation = if (linked != null) {
                    ImageGenGeminiEndpoint.DEFAULT_VERTEX_LOCATION
                } else {
                    cfg.vertexLocation.trim().ifEmpty { ImageGenGeminiEndpoint.DEFAULT_VERTEX_LOCATION }
                },
            )
        }

        /** 解析 OpenAI 兼容配置。 */
        private fun resolveOpenAi(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.openAi
            val standaloneKey = credentials.openAiApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { providers ->
                pickWithKey(providers, ImageGenBackend.OPENAI_COMPATIBLE)
            }
            val baseUrl = if (linked != null) linked.baseUrl.trim().ifEmpty { OpenAiImageConfig.DEFAULT_BASE_URL } else cfg.baseUrl.trim().ifEmpty { OpenAiImageConfig.DEFAULT_BASE_URL }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.OPENAI_COMPATIBLE,
                model = cfg.model.trim().ifEmpty { OpenAiImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
                openAiQuality = cfg.quality.trim().ifEmpty { "auto" },
            )
        }

        /** 解析 xAI 配置。 */
        private fun resolveXai(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.xai
            val standaloneKey = credentials.xaiApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { providers ->
                pickWithKey(providers, ImageGenBackend.XAI)
            }
            val baseUrl = if (linked != null) linked.baseUrl.trim().ifEmpty { XaiImageConfig.DEFAULT_BASE_URL } else cfg.baseUrl.trim().ifEmpty { XaiImageConfig.DEFAULT_BASE_URL }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.XAI,
                model = cfg.model.trim().ifEmpty { XaiImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
            )
        }

        /** 解析豆包配置。 */
        private fun resolveDoubao(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.doubao
            val standaloneKey = credentials.doubaoApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { null }
            val baseUrl = if (linked != null) linked.baseUrl.trim().ifEmpty { DoubaoImageConfig.DEFAULT_BASE_URL } else cfg.baseUrl.trim().ifEmpty { DoubaoImageConfig.DEFAULT_BASE_URL }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.DOUBAO,
                model = cfg.model.trim().ifEmpty { DoubaoImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
                watermark = cfg.watermark,
            )
        }

        /** 解析千问配置。 */
        private fun resolveQwen(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.qwen
            val standaloneKey = credentials.qwenApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { providers ->
                pickWithKey(providers, ImageGenBackend.QWEN)
            }
            // 独立模式按所选地域与自定义域名决定地址，不继承关联服务商的区域地址。
            val baseUrl = if (linked != null) {
                normalizeDashScopeEndpoint(linked.baseUrl, cfg.defaultEndpoint())
            } else {
                normalizeDashScopeEndpoint(cfg.baseUrl, cfg.defaultEndpoint())
            }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.QWEN,
                model = cfg.model.trim().ifEmpty { QwenImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
                watermark = cfg.watermark,
                promptExtend = cfg.promptExtend,
            )
        }

        /** 解析硅基流动配置。 */
        private fun resolveSiliconFlow(
            settings: ImageGenSettings,
            credentials: ImageGenCredentials,
            allProviders: List<AiProviderConfig>,
        ): ImageGenRuntimeConfig {
            val cfg = settings.siliconFlow
            val standaloneKey = credentials.siliconFlowApiKey.trim()
            val useStandalone = cfg.linkedProviderId.trim() == ImageGenSettings.STANDALONE_LINK_ID || standaloneKey.isNotEmpty()
            val linked = if (useStandalone) null else findLinkedProvider(cfg.linkedProviderId, allProviders) { providers ->
                pickWithKey(providers, ImageGenBackend.SILICONFLOW)
            }
            val baseUrl = if (linked != null) {
                normalizeSiliconFlowEndpoint(linked.baseUrl, SiliconFlowImageConfig.DEFAULT_BASE_URL)
            } else {
                cfg.baseUrl.trim().ifEmpty { SiliconFlowImageConfig.DEFAULT_BASE_URL }
            }
            return ImageGenRuntimeConfig(
                enabled = settings.enabled,
                backend = ImageGenBackend.SILICONFLOW,
                model = cfg.model.trim().ifEmpty { SiliconFlowImageConfig.DEFAULT_MODEL },
                baseUrl = baseUrl,
                apiKey = if (linked != null) linked.apiKey.trim() else standaloneKey,
                defaultAspectRatio = settings.defaultAspectRatio,
                defaultResolution = settings.defaultResolution,
                customHeaders = linked?.customHeaders.orEmpty(),
            )
        }

        /**
         * 判断已有 Gemini 服务商是否指向 Vertex AI。
         *
         * @return 来源类型、接口主机或项目路径表明为 Vertex 时为 true
         * @author Joker.X
         */
        private fun AiProviderConfig.isVertexProvider(): Boolean =
            providerSourceType == ImageGenGeminiEndpoint.VERTEX_AI ||
                baseUrl.contains("aiplatform.googleapis.com", ignoreCase = true) ||
                baseUrl.contains("/projects/", ignoreCase = true)

        /**
         * 校验带凭据的接口地址：公网必须使用 HTTPS，仅本机与局域网私网允许 HTTP。
         *
         * @param baseUrl 待校验地址
         * @return 校验失败时的提示文案，通过时为 null
         * @author Joker.X
         */
        fun validateEndpointUrl(baseUrl: String): String? =
            validateEndpoint(baseUrl, ::isLocalOrPrivateHost)

        /**
         * 输入阶段仅检查地址结构，HTTP 主机的私网解析由后台提交和请求前校验负责。
         * @param baseUrl 生效的接口地址
         * @return 格式错误提示，通过时为空
         */
        fun validateEndpointFormat(baseUrl: String): String? = validateEndpoint(baseUrl) { true }

        /**
         * @param baseUrl 生效地址
         * @param allowHttp 判断 HTTP 主机是否允许使用
         * @return 地址校验错误
         */
        private fun validateEndpoint(baseUrl: String, allowHttp: (String) -> Boolean): String? {
            val trimmed = baseUrl.trim()
            if (trimmed.isEmpty()) return "接口地址不能为空"
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return "接口地址格式无效"
            val scheme = uri.scheme?.lowercase() ?: return "接口地址缺少协议头（https://）"
            val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return "接口地址缺少有效主机名"
            if (scheme == "https") return null
            if (scheme == "http" && allowHttp(host)) return null
            return "携带 API Key 的公网接口必须使用 HTTPS 协议"
        }

        /**
         * 判断主机是否为本机或局域网私网地址。
         *
         * @param host 小写主机名
         * @return 允许明文 HTTP 时为 true
         * @author Joker.X
         */
        private fun isLocalOrPrivateHost(host: String): Boolean {
            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) return true
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
            return addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }

        /**
         * 将百炼兼容端点规范化为原生接口根域名，保留专属业务空间域名。
         *
         * @param raw 原始地址
         * @param fallback 空地址时使用的兜底地址
         * @return 规范化后的接口根地址
         * @author Joker.X
         */
        fun normalizeDashScopeEndpoint(raw: String, fallback: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return fallback.trimEnd('/')
            val withoutCompat = trimmed
                .removeSuffix("/compatible-mode/v1")
                .removeSuffix("/compatible-mode")
                .removeSuffix("/apps/anthropic/v1")
                .removeSuffix("/apps/anthropic")
                .removeSuffix("/api/v1/services/aigc/multimodal-generation/generation")
                .removeSuffix("/api/v1")
                .trimEnd('/')
            return withoutCompat.ifEmpty { fallback.trimEnd('/') }
        }

        /**
         * 为官方硅基流动根地址补齐 `/v1` 根路径。
         *
         * @param raw 原始地址
         * @param fallback 空地址时使用的兜底地址
         * @return 规范化后的接口根地址
         * @author Joker.X
         */
        fun normalizeSiliconFlowEndpoint(raw: String, fallback: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return fallback.trimEnd('/')
            return if (
                trimmed.equals("https://api.siliconflow.cn", ignoreCase = true) ||
                trimmed.equals("https://api.siliconflow.com", ignoreCase = true)
            ) {
                "$trimmed/v1"
            } else {
                trimmed
            }
        }
    }
}