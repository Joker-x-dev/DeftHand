package com.joker.defthand.feature.ai.api.model.agent

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 服务商来源类型解析。
 *
 * 来源类型决定同义请求字段的差异（思考参数、用量字段、兼容开关），与协议类型相互独立。
 * 解析顺序：账号绑定 → Gemini 协议 → 显式来源 → 内置服务商标识 → 基础地址主机 → 自定义。
 */
object ProviderSourceRegistry {

    /** 已知来源类型集合。 */
    private val KNOWN_SOURCE_TYPES = setOf(
        ProviderSourceTypes.CUSTOM, ProviderSourceTypes.OPENAI, ProviderSourceTypes.XAI,
        ProviderSourceTypes.ANTHROPIC, ProviderSourceTypes.GEMINI, ProviderSourceTypes.BAILIAN,
        ProviderSourceTypes.DEEPSEEK, ProviderSourceTypes.VOLCENGINE, ProviderSourceTypes.ZHIPU,
        ProviderSourceTypes.HUNYUAN, ProviderSourceTypes.MOONSHOT, ProviderSourceTypes.MIMO,
        ProviderSourceTypes.MINIMAX, ProviderSourceTypes.STEPFUN, ProviderSourceTypes.SILICONFLOW,
        ProviderSourceTypes.OPENROUTER, ProviderSourceTypes.MISTRAL,
    )

    /**
     * 规范化来源类型。
     *
     * @param sourceType 原始来源类型
     * @return 已知来源类型，无法识别时为 [ProviderSourceTypes.CUSTOM]
     */
    fun normalize(sourceType: String?): String {
        val normalized = sourceType?.trim()?.lowercase().orEmpty()
        return normalized.takeIf { it in KNOWN_SOURCE_TYPES } ?: ProviderSourceTypes.CUSTOM
    }

    /**
     * 按连接配置解析来源类型。
     *
     * @param config 连接配置
     * @return 解析后的来源类型
     */
    fun resolve(config: AiProviderConfig): String {
        ProviderConnectionProfile.forAuthMode(config.authMode)?.let { return it.sourceType }
        return resolve(
            providerId = config.providerId,
            sourceType = config.providerSourceType,
            baseUrl = config.baseUrl,
            providerType = config.effectiveProtocolFor(null).runtimeProviderType,
        )
    }

    /**
     * 按显式来源、服务商标识与基础地址解析来源类型。
     *
     * @param providerId 服务商标识
     * @param sourceType 配置声明的来源类型
     * @param baseUrl 服务商基础地址
     * @param providerType 协议类型
     * @return 解析后的来源类型
     */
    fun resolve(
        providerId: String?,
        sourceType: String? = null,
        baseUrl: String?,
        providerType: String,
    ): String {
        if (providerType == ProviderTypes.GEMINI) return ProviderSourceTypes.GEMINI
        val normalized = normalize(sourceType)
        if (normalized != ProviderSourceTypes.CUSTOM) return normalized
        sourceTypeFromProviderId(providerId)?.let { return it }
        sourceTypeFromBaseUrl(baseUrl)?.let { return it }
        return ProviderSourceTypes.CUSTOM
    }

    /**
     * 仅依据账号绑定、内置身份与域名识别品牌来源，不按协议类型把第三方兼容网关伪装为原厂。
     *
     * @param config 连接配置
     * @return 显式品牌来源，无法识别时为 null
     */
    fun resolveExplicitBrand(config: AiProviderConfig): String? {
        ProviderConnectionProfile.forAuthMode(config.authMode)?.let { return it.sourceType }
        sourceTypeFromProviderId(config.providerId)?.let { return it }
        sourceTypeFromBaseUrl(config.baseUrl)?.let { return it }
        if (isOfficialGeminiHost(config.baseUrl)) return ProviderSourceTypes.GEMINI
        if (config.isBuiltIn) return normalize(config.providerSourceType).takeIf { it != ProviderSourceTypes.CUSTOM }
        return null
    }

    /**
     * 判断基础地址是否属于 Gemini 官方主机。
     *
     * @param baseUrl 接口基础地址
     * @return 官方 Gemini 主机时为 true
     */
    fun isOfficialGeminiHost(baseUrl: String?): Boolean {
        val host = baseUrl?.trim()?.toHttpUrlOrNull()?.host ?: return false
        return host == "generativelanguage.googleapis.com" ||
            host == "aiplatform.googleapis.com" ||
            host.endsWith("-aiplatform.googleapis.com") ||
            host in setOf("aiplatform.us.rep.googleapis.com", "aiplatform.eu.rep.googleapis.com")
    }

    /**
     * 按内置服务商标识反查来源类型。
     *
     * @param providerId 服务商标识
     * @return 来源类型，非内置时为 null
     */
    fun sourceTypeFromProviderId(providerId: String?): String? = when (providerId) {
        BuiltinProviders.OPENAI_ID -> ProviderSourceTypes.OPENAI
        BuiltinProviders.XAI_ID -> ProviderSourceTypes.XAI
        BuiltinProviders.GEMINI_ID -> ProviderSourceTypes.GEMINI
        BuiltinProviders.ANTHROPIC_ID -> ProviderSourceTypes.ANTHROPIC
        BuiltinProviders.BAILIAN_ID -> ProviderSourceTypes.BAILIAN
        BuiltinProviders.DEEPSEEK_ID -> ProviderSourceTypes.DEEPSEEK
        BuiltinProviders.VOLCENGINE_ID -> ProviderSourceTypes.VOLCENGINE
        BuiltinProviders.ZHIPU_ID -> ProviderSourceTypes.ZHIPU
        BuiltinProviders.HUNYUAN_ID -> ProviderSourceTypes.HUNYUAN
        BuiltinProviders.KIMI_ID -> ProviderSourceTypes.MOONSHOT
        BuiltinProviders.MIMO_ID -> ProviderSourceTypes.MIMO
        BuiltinProviders.MINIMAX_ID -> ProviderSourceTypes.MINIMAX
        BuiltinProviders.STEPFUN_ID -> ProviderSourceTypes.STEPFUN
        BuiltinProviders.SILICONFLOW_ID -> ProviderSourceTypes.SILICONFLOW
        BuiltinProviders.OPENROUTER_ID -> ProviderSourceTypes.OPENROUTER
        else -> null
    }

    /**
     * 按基础地址主机反查来源类型。
     *
     * @param baseUrl 服务商基础地址
     * @return 来源类型，主机未收录时为 null
     */
    fun sourceTypeFromBaseUrl(baseUrl: String?): String? {
        val httpUrl = baseUrl?.trim()?.toHttpUrlOrNull() ?: return null
        return when {
            httpUrl.host == "api.openai.com" -> ProviderSourceTypes.OPENAI
            httpUrl.host == "api.x.ai" || httpUrl.host == "cli-chat-proxy.grok.com" -> ProviderSourceTypes.XAI
            httpUrl.host == "api.anthropic.com" -> ProviderSourceTypes.ANTHROPIC
            httpUrl.host == "api.deepseek.com" -> ProviderSourceTypes.DEEPSEEK
            httpUrl.host.startsWith("ark.") && httpUrl.host.endsWith(".volces.com") -> ProviderSourceTypes.VOLCENGINE
            httpUrl.host == "open.bigmodel.cn" || httpUrl.host == "api.z.ai" -> ProviderSourceTypes.ZHIPU
            httpUrl.host == "tokenhub.tencentmaas.com" ||
                httpUrl.host == "tokenhub-intl.tencentmaas.com" ||
                httpUrl.host == "api.hunyuan.cloud.tencent.com" -> ProviderSourceTypes.HUNYUAN
            httpUrl.host == "api.moonshot.cn" || httpUrl.host == "api.moonshot.ai" ||
                httpUrl.host == "api.kimi.com" || httpUrl.host == "api.kimi.ai" -> ProviderSourceTypes.MOONSHOT
            httpUrl.host == "api.xiaomimimo.com" -> ProviderSourceTypes.MIMO
            httpUrl.host == "api.minimax.io" || httpUrl.host == "api.minimax.cn" ||
                httpUrl.host == "api.minimaxi.com" -> ProviderSourceTypes.MINIMAX
            httpUrl.host == "api.stepfun.com" -> ProviderSourceTypes.STEPFUN
            httpUrl.host == "dashscope.aliyuncs.com" -> ProviderSourceTypes.BAILIAN
            httpUrl.host.endsWith(".maas.aliyuncs.com") -> ProviderSourceTypes.BAILIAN
            httpUrl.host == "api.siliconflow.cn" -> ProviderSourceTypes.SILICONFLOW
            httpUrl.host == "openrouter.ai" -> ProviderSourceTypes.OPENROUTER
            httpUrl.host == "api.mistral.ai" -> ProviderSourceTypes.MISTRAL
            else -> null
        }
    }
}