package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiDeepSeekAsrConfig
import com.joker.defthand.feature.ai.api.datastore.AiDeepSeekTtsConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderSourceRegistry
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DeepSeek 语音凭据复用来源。
 *
 * DeepSeek 语音配置未单独填写 API Key 时，可复用模型供应商中已配置的 DeepSeek 凭据；
 * 用户显式填写的独立 Key 优先。仅当语音地址仍为默认服务根地址时，才随凭据复用模型供应商地址，
 * 避免把模型接口地址误用于用户显式指定的语音地址。
 *
 * @param providerConfigRepository 模型供应商配置仓库
 * @author Joker.X
 */
@Singleton
internal class AiDeepSeekSpeechProvider @Inject constructor(
    private val providerConfigRepository: AiProviderConfigRepository,
) {

    /**
     * 读取模型供应商中可复用的 DeepSeek 配置。
     *
     * @return 含 API Key 与规范化根地址的配置；没有可用凭据时为 null
     * @author Joker.X
     */
    fun providerConfig(): AiProviderConfig? {
        val configs = providerConfigRepository.configs.value
        val candidates = configs.filter { it.apiKey.isNotBlank() && resolveSource(it) == ProviderSourceTypes.DEEPSEEK }
        if (candidates.isEmpty()) return null
        val selectedId = providerConfigRepository.selectedConfigId.value
        return candidates.firstOrNull { it.configId == selectedId } ?: candidates.first()
    }

    /**
     * 解析有效的 DeepSeek 凭据与地址。
     *
     * @param settings 语音设置
     * @param credentials 语音凭据
     * @return 合并模型供应商复用凭据后的语音设置与凭据
     * @author Joker.X
     */
    fun resolve(settings: AiSpeechSettings, credentials: AiSpeechCredentials): Pair<AiSpeechSettings, AiSpeechCredentials> {
        val provider = providerConfig() ?: return settings to credentials
        val key = provider.apiKey.trim()
        val providerUrl = normalizeDeepSeekBaseUrl(provider.baseUrl)
        var nextSettings = settings
        var nextCredentials = credentials
        if (nextCredentials.deepseekAsr.isBlank() &&
            nextSettings.deepseekAsr.baseUrl.trim().trimEnd('/') == AiDeepSeekAsrConfig().baseUrl &&
            providerUrl.isNotBlank()
        ) {
            nextSettings = nextSettings.copy(deepseekAsr = nextSettings.deepseekAsr.copy(baseUrl = providerUrl))
        }
        if (nextCredentials.deepseekTts.isBlank() &&
            nextSettings.deepseekTts.baseUrl.trim().trimEnd('/') == AiDeepSeekTtsConfig().baseUrl &&
            providerUrl.isNotBlank()
        ) {
            nextSettings = nextSettings.copy(deepseekTts = nextSettings.deepseekTts.copy(baseUrl = providerUrl))
        }
        // 复用仅按当前启用的服务方向注入，避免把识别凭据隐式写入播报字段。
        if (nextSettings.asrProvider == AiAsrProvider.DEEPSEEK && nextCredentials.deepseekAsr.isBlank()) {
            nextCredentials = nextCredentials.copy(deepseekAsr = key)
        }
        if (nextSettings.ttsProvider == AiTtsProvider.DEEPSEEK && nextCredentials.deepseekTts.isBlank()) {
            nextCredentials = nextCredentials.copy(deepseekTts = key)
        }
        return nextSettings to nextCredentials
    }

    /**
     * 解析模型供应商配置的来源类型。
     *
     * @param config 模型供应商配置
     * @return 来源类型
     */
    private fun resolveSource(config: AiProviderConfig): String = ProviderSourceRegistry.resolve(
        providerId = config.providerId,
        sourceType = config.providerSourceType,
        baseUrl = config.baseUrl,
        providerType = config.providerType,
    )

    /**
     * 将 DeepSeek 兼容地址规范化为服务根地址。
     *
     * @param raw 模型供应商保存的地址
     * @return 不含兼容路径后缀的服务根地址
     * @author Joker.X
     */
    fun normalizeDeepSeekBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val lower = trimmed.lowercase()
        return when {
            lower.endsWith("/anthropic/v1") -> trimmed.dropLast("/anthropic/v1".length)
            lower.endsWith("/anthropic") -> trimmed.dropLast("/anthropic".length)
            else -> trimmed
        }.trimEnd('/')
    }
}
