package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders

/**
 * 服务商来源类型解析。
 *
 * 来源类型决定同义请求字段的差异（思考参数、用量字段、兼容开关），与协议类型相互独立：
 * 同一 OpenAI 兼容协议下的不同品牌需要不同取值。解析按「配置显式声明 → 内置服务商 ID →
 * 基础地址主机 → 协议类型」逐级回落，用户自定义地址最终归为自定义来源。
 *
 * @author Joker.X
 */
internal object ProviderSourceRegistry {

    /** 已知来源类型。 */
    private val KNOWN_SOURCE_TYPES = setOf(
        ProviderSourceTypes.CUSTOM,
        ProviderSourceTypes.OPENAI,
        ProviderSourceTypes.XAI,
        ProviderSourceTypes.ANTHROPIC,
        ProviderSourceTypes.GEMINI,
        ProviderSourceTypes.BAILIAN,
        ProviderSourceTypes.DEEPSEEK,
        ProviderSourceTypes.MOONSHOT,
        ProviderSourceTypes.MIMO,
        ProviderSourceTypes.MINIMAX,
        ProviderSourceTypes.STEPFUN,
        ProviderSourceTypes.SILICONFLOW,
        ProviderSourceTypes.OPENROUTER,
    )

    /**
     * 规范化来源类型。
     *
     * @param sourceType 原始来源类型
     * @return 已知来源类型，无法识别时为 [ProviderSourceTypes.CUSTOM]
     * @author Joker.X
     */
    fun normalize(sourceType: String?): String {
        val normalized = sourceType?.trim()?.lowercase().orEmpty()
        return normalized.takeIf { it in KNOWN_SOURCE_TYPES } ?: ProviderSourceTypes.CUSTOM
    }

    /**
     * 按模型配置解析来源类型。
     *
     * @param config 模型配置
     * @return 解析后的来源类型
     * @author Joker.X
     */
    fun resolve(config: ModelConfig): String = resolve(
        providerId = config.providerId,
        sourceType = config.providerSourceType,
        baseUrl = config.baseUrl,
        providerType = config.providerType,
    )

    /**
     * 按显式来源、服务商标识与基础地址解析来源类型。
     *
     * @param providerId 服务商标识
     * @param sourceType 配置声明的来源类型
     * @param baseUrl 服务商基础地址
     * @param providerType 协议类型
     * @return 解析后的来源类型
     * @author Joker.X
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
        if (providerType == ProviderTypes.ANTHROPIC) return ProviderSourceTypes.ANTHROPIC
        return ProviderSourceTypes.CUSTOM
    }

    /**
     * 按内置服务商标识反查来源类型。
     *
     * @param providerId 服务商标识
     * @return 来源类型，非内置服务商时为 null
     * @author Joker.X
     */
    private fun sourceTypeFromProviderId(providerId: String?): String? =
        when (providerId) {
            BuiltinProviders.OPENAI_ID -> ProviderSourceTypes.OPENAI
            BuiltinProviders.XAI_ID -> ProviderSourceTypes.XAI
            BuiltinProviders.GEMINI_ID -> ProviderSourceTypes.GEMINI
            BuiltinProviders.ANTHROPIC_ID -> ProviderSourceTypes.ANTHROPIC
            BuiltinProviders.BAILIAN_ID -> ProviderSourceTypes.BAILIAN
            BuiltinProviders.DEEPSEEK_ID -> ProviderSourceTypes.DEEPSEEK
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
     * @author Joker.X
     */
    private fun sourceTypeFromBaseUrl(baseUrl: String?): String? {
        val httpUrl = baseUrl?.trim()?.toHttpUrlOrNull() ?: return null
        return when {
            httpUrl.host == "api.openai.com" -> ProviderSourceTypes.OPENAI
            httpUrl.host == "api.x.ai" || httpUrl.host == "cli-chat-proxy.grok.com" -> ProviderSourceTypes.XAI
            httpUrl.host == "api.anthropic.com" -> ProviderSourceTypes.ANTHROPIC
            httpUrl.host == "api.deepseek.com" -> ProviderSourceTypes.DEEPSEEK
            httpUrl.host == "api.moonshot.cn" -> ProviderSourceTypes.MOONSHOT
            httpUrl.host == "api.moonshot.ai" -> ProviderSourceTypes.MOONSHOT
            httpUrl.host == "api.xiaomimimo.com" -> ProviderSourceTypes.MIMO
            httpUrl.host == "api.minimax.io" -> ProviderSourceTypes.MINIMAX
            httpUrl.host == "api.minimaxi.com" -> ProviderSourceTypes.MINIMAX
            httpUrl.host == "api.stepfun.com" -> ProviderSourceTypes.STEPFUN
            httpUrl.host == "dashscope.aliyuncs.com" -> ProviderSourceTypes.BAILIAN
            httpUrl.host.endsWith(".maas.aliyuncs.com") -> ProviderSourceTypes.BAILIAN
            httpUrl.host == "api.siliconflow.cn" -> ProviderSourceTypes.SILICONFLOW
            httpUrl.host == "openrouter.ai" -> ProviderSourceTypes.OPENROUTER
            else -> null
        }
    }
}
