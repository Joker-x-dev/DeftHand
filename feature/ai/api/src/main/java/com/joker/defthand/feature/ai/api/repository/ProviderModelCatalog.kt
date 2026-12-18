package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.OfficialModelCatalog
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceRegistry
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 官方模型目录查询。
 *
 * 按连接解析来源类型并返回官方预设模型；自定义 OpenAI Responses 连接沿用 OpenAI 目录，
 * 自定义 Chat Completions 连接不预置模型，由远端拉取或手动添加提供。
 */
@Singleton
class ProviderModelCatalog @Inject constructor() {

    /**
     * 解析连接对应的官方目录标识。
     *
     * @param config 连接配置
     * @return 官方目录标识，无目录时为 null
     */
    fun catalogIdFor(config: AiProviderConfig): String? {
        val resolved = ProviderSourceRegistry.resolve(config)
        if (resolved != ProviderSourceTypes.CUSTOM) return resolved
        return ProviderSourceTypes.OPENAI.takeIf { config.effectiveProtocolFor(null) == ApiProtocol.OPENAI_RESPONSES }
    }

    /**
     * 按来源类型查询官方模型并绑定所属连接。
     *
     * @param source 来源类型
     * @param protocol 连接线协议
     * @param config 所属连接，用于填充覆写判定上下文
     * @return 模型列表
     */
    fun modelsForSource(source: String, protocol: ApiProtocol, config: AiProviderConfig? = null): List<ProviderModel> =
        OfficialModelCatalog.modelsForCatalog(source, protocol).map { model ->
            if (config == null) model else model.boundTo(config)
        }

    /**
     * 按连接查询官方目录模型。
     *
     * @param config 连接配置
     * @return 带连接上下文的官方模型列表
     */
    fun modelsForProvider(config: AiProviderConfig): List<ProviderModel> =
        modelsForSource(catalogIdFor(config).orEmpty(), config.effectiveProtocol, config)
}
