package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * 供应商目录下的模型条目。
 *
 * 连接配置（协议族、Base URL、凭据与自定义请求字段）由 [AiProviderConfig] 持有，模型只描述
 * 模型标识、显示名、能力与单模型覆写；一个供应商可保存多个模型并按 [enabled] 参与选择。
 *
 * 覆写字段遵循声明值优先、未知保留空值：远端元数据与官方目录给出的能力不因用户未显式覆写而丢失，
 * 实际请求由 [ResolvedModel] 按协议覆写规则解析。
 *
 * @param modelKey 模型条目稳定标识，供应商内唯一
 * @param modelId 请求使用的模型标识
 * @param displayName 展示名称
 * @param ownedBy 归属厂商
 * @param enabled 是否启用该模型；停用后不进入聊天模型菜单
 * @param isBuiltIn 是否来自官方内置目录
 * @param sortOrder 排序权重
 * @param contextWindow 元数据给出的上下文窗口
 * @param contextWindowOverride 用户覆写的上下文窗口
 * @param maxOutputTokens 元数据给出的最大输出 Token
 * @param maxOutputTokensOverride 用户覆写的最大输出 Token
 * @param inputModalities 输入模态，取值见 [ModelModalities]
 * @param outputModalities 输出模态
 * @param attachment 元数据声明的视觉附件能力
 * @param toolCall 是否支持工具调用
 * @param reasoning 元数据声明的思考能力
 * @param reasoningCapabilities 元数据给出的思考能力约束
 * @param reasoningOverride 用户覆写的思考开关
 * @param reasoningCapabilitiesOverride 用户覆写的思考能力约束
 * @param structuredOutput 是否支持结构化输出
 * @param supportsTemperature 是否接受 temperature
 * @param reasoningField 思考字段名
 * @param apiProtocolOverride 单模型线协议覆写标识
 * @param baseUrlOverride 单模型接口地址覆写
 * @param customHeaders 模型级自定义请求头
 * @param customBody 模型级自定义请求体字段
 * @param source 模型来源，取值见 [ModelSources]
 * @param providerId 执行覆写判定时所属连接的标识，不持久化
 * @param isBuiltInProvider 执行覆写判定时所属连接是否为内置服务商，不持久化
 * @param providerAuthMode 执行覆写判定时所属连接的认证方式，不持久化
 * @param connectionProtocol 执行覆写判定时所属连接当前生效的线协议，不持久化
 */
@Serializable
data class ProviderModel(
    val modelKey: String = "",
    val modelId: String = "",
    val displayName: String = "",
    val ownedBy: String? = null,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0,
    val contextWindow: Int? = null,
    val contextWindowOverride: Int? = null,
    val maxOutputTokens: Int? = null,
    val maxOutputTokensOverride: Int? = null,
    val inputModalities: List<String> = listOf(ModelModalities.TEXT),
    val outputModalities: List<String> = listOf(ModelModalities.TEXT),
    val attachment: Boolean? = null,
    val toolCall: Boolean? = null,
    val reasoning: Boolean? = null,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val reasoningOverride: Boolean? = null,
    val reasoningCapabilitiesOverride: ModelReasoningCapabilities? = null,
    val structuredOutput: Boolean? = null,
    val supportsTemperature: Boolean? = null,
    val reasoningField: String? = null,
    val apiProtocolOverride: String? = null,
    val baseUrlOverride: String? = null,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val customBody: List<ProviderCustomBody> = emptyList(),
    val source: String = ModelSources.MANUAL,
    val createdAt: Long = 0L,
    @Transient val providerId: String = "",
    @Transient val isBuiltInProvider: Boolean = false,
    @Transient val providerAuthMode: String = ProviderAuthModes.API_KEY,
    @Transient val connectionProtocol: ApiProtocol? = null,
) {

    /** 所属连接的生效线协议，未绑定连接时按 OpenAI Chat Completions 处理。 */
    val connectionProtocolOrEmpty: ApiProtocol
        get() = connectionProtocol ?: ApiProtocol.fromStorage(ProviderTypes.OPENAI_COMPATIBLE)

    /**
     * 单模型协议覆写是否生效。
     *
     * 订阅通道与内置 Gemini 连接不开放覆写；普通连接仅在其生效协议属于通用可覆写协议时生效。
     */
    val supportsProtocolOverride: Boolean
        get() = ProviderConnectionProfile.forAuthMode(providerAuthMode) == null &&
            (!isBuiltInProvider || providerId != BuiltinProviders.GEMINI_ID) &&
            connectionProtocolOrEmpty in ApiProtocol.MODEL_OVERRIDABLE

    /** 经白名单与可覆写条件收敛后的协议覆写。 */
    val effectiveAppliedApiProtocolOverride: ApiProtocol?
        get() = effectiveApiProtocolOverride?.takeIf { supportsProtocolOverride }

    /** 实际生效的线协议。 */
    val effectiveProtocol: ApiProtocol
        get() = if (supportsProtocolOverride) effectiveApiProtocolOverride ?: connectionProtocolOrEmpty else connectionProtocolOrEmpty

    /** 实际生效的 Base URL 覆写；不支持覆写或未填写时为空。 */
    val effectiveBaseUrlOverride: String?
        get() = normalizedBaseUrlOverride?.takeIf { supportsProtocolOverride }

    /**
     * 绑定所属连接的覆写判定上下文。
     *
     * @param provider 所属连接配置
     * @return 带判定上下文的模型
     */
    fun boundTo(provider: AiProviderConfig): ProviderModel = copy(
        providerId = provider.providerId,
        isBuiltInProvider = provider.isBuiltIn,
        providerAuthMode = provider.authMode,
        connectionProtocol = provider.effectiveProtocol,
    )


    /** 实际生效的上下文窗口。 */
    val effectiveContextWindow: Int?
        get() = contextWindowOverride?.takeIf { it > 0 } ?: contextWindow?.takeIf { it > 0 }

    /** 实际生效的最大输出 Token。 */
    val effectiveMaxOutputTokens: Int?
        get() = maxOutputTokensOverride?.takeIf { it > 0 } ?: maxOutputTokens?.takeIf { it > 0 }

    /** 实际生效的思考开关。 */
    val effectiveReasoning: Boolean?
        get() = reasoningOverride ?: reasoning

    /** 实际生效的思考能力约束。 */
    val effectiveReasoningCapabilities: ModelReasoningCapabilities?
        get() = when (reasoningOverride) {
            false -> null
            true -> reasoningCapabilitiesOverride ?: ModelReasoningCapabilities()
            null -> reasoningCapabilities
        }

    /** 是否支持图片输入。 */
    val supportsVision: Boolean
        get() = attachment == true || inputModalities.any { it.equals(ModelModalities.IMAGE, ignoreCase = true) }

    /**
     * 权威元数据是否明确声明不支持视觉输入。
     *
     * 手动添加或未返回模态元数据的远端模型默认放行图片；目录模型缺少图片模态时视为已知纯文本。
     */
    val isKnownTextOnly: Boolean
        get() = attachment == false || (source == ModelSources.CATALOG && !supportsVision)

    /** 是否支持工具调用。 */
    val supportsTools: Boolean
        get() = toolCall == true

    /** 是否允许请求思考输出。 */
    val supportsReasoning: Boolean
        get() = effectiveReasoning == true

    /** 经过白名单收敛的单模型协议覆写。 */
    val effectiveApiProtocolOverride: ApiProtocol?
        get() = ApiProtocol.normalizeOverride(apiProtocolOverride)

    /** 去空白后的接口地址覆写。 */
    val normalizedBaseUrlOverride: String?
        get() = baseUrlOverride?.trim()?.takeIf { it.isNotBlank() }

    /** 收敛到已知思考字段名称的取值。 */
    val normalizedReasoningField: String?
        get() = reasoningField?.trim()?.lowercase()?.takeIf { it in KNOWN_REASONING_FIELDS }

    /**
     * 去重与收敛持久化取值。
     *
     * @return 标识与位置非法的字段收敛后的模型
     */
    fun normalized(): ProviderModel = copy(
        modelKey = modelKey.trim(),
        modelId = modelId.trim(),
        displayName = displayName.trim(),
        contextWindow = contextWindow?.takeIf { it > 0 },
        maxOutputTokens = maxOutputTokens?.takeIf { it > 0 },
        contextWindowOverride = contextWindowOverride?.takeIf { it > 0 },
        maxOutputTokensOverride = maxOutputTokensOverride?.takeIf { it > 0 },
        inputModalities = inputModalities.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct(),
        outputModalities = outputModalities.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct(),
        apiProtocolOverride = effectiveApiProtocolOverride?.wireId,
        baseUrlOverride = baseUrlOverride?.trim()?.takeIf { it.isNotBlank() },
        reasoningField = normalizedReasoningField,
        customHeaders = customHeaders.map { it.copy(name = it.name.trim()) },
    )

    companion object {

        /** 已知思考字段名称。 */
        val KNOWN_REASONING_FIELDS: Set<String> = setOf(
            "reasoning_content",
            "reasoning",
            "reasoning_text",
            "reasoning_details",
        )
    }
}

/** 模型输入输出模态常量。 */
object ModelModalities {
    /** 文本模态。 */
    const val TEXT = "text"

    /** 图片模态。 */
    const val IMAGE = "image"

    /** 视频模态。 */
    const val VIDEO = "video"

    /** 音频模态。 */
    const val AUDIO = "audio"
}

/** 模型来源常量。 */
object ModelSources {
    /** 手动添加。 */
    const val MANUAL = "MANUAL"

    /** 远端拉取。 */
    const val REMOTE = "REMOTE"

    /** 官方目录。 */
    const val CATALOG = "CATALOG"
}