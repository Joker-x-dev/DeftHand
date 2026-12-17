package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechDefaults
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.api.datastore.credentialField

/**
 * 语音设置保存校验。
 *
 * 按当前播报或识别方向解析实际使用的服务商、模型、音色与连接配置，缺项或越界时抛出带具体字段标识的
 * 配置异常；界面据此定位缺失字段并给出可操作的保存失败原因。系统播报与系统识别不需要云端配置。
 *
 * @author Joker.X
 */

/** 保存校验字段标识前缀。 */
internal const val SPEECH_CONFIG_MISSING_PREFIX = "config_missing:"

/**
 * 生成字段缺失的配置异常。
 *
 * @param key 缺失字段标识
 * @param ttsProvider 播报服务商
 * @param asrProvider 识别服务商
 * @return 语音异常
 */
private fun missingConfig(key: String, ttsProvider: AiTtsProvider? = null, asrProvider: AiAsrProvider? = null) =
    AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, ttsProvider, asrProvider, detail = SPEECH_CONFIG_MISSING_PREFIX + key)

/**
 * 校验必填文本非空。
 *
 * @param value 待校验文本
 * @param key 缺失字段标识
 * @param ttsProvider 播报服务商
 * @param asrProvider 识别服务商
 */
private fun requireConfig(
    value: String,
    key: String,
    ttsProvider: AiTtsProvider? = null,
    asrProvider: AiAsrProvider? = null,
) {
    if (value.isBlank()) throw missingConfig(key, ttsProvider, asrProvider)
}

/**
 * 校验播报或识别方向的完整配置。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param synthesis true 校验播报，false 校验识别
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @throws AiSpeechFailure 必填项缺失、地址非法或参数越界时
 * @author Joker.X
 */
internal fun validateSpeechSettings(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    synthesis: Boolean,
    hasProviderDeepSeekKey: Boolean = false,
) {
    if (synthesis) validateSynthesis(settings, credentials, hasProviderDeepSeekKey)
    else validateRecognition(settings, credentials, hasProviderDeepSeekKey)
}

/**
 * 校验播报方向配置。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @throws AiSpeechFailure 必填项缺失或参数越界时
 * @author Joker.X
 */
private fun validateSynthesis(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    hasProviderDeepSeekKey: Boolean,
) {
    val provider = settings.ttsProvider
    if (provider == AiTtsProvider.NONE) {
        throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "no_provider")
    }
    if (provider == AiTtsProvider.SYSTEM) return
    val resolved = AiSpeechModelCatalog.resolveTts(settings)
    val caps = resolved.capabilities
    fun needKey(field: AiSpeechCredentialField) =
        requireConfig(credentials.value(field), "key_" + field.name.lowercase(), ttsProvider = provider)

    when (provider) {
        AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> Unit
        AiTtsProvider.QWEN -> {
            needKey(AiSpeechCredentialField.QWEN_TTS)
            requireConfig(resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(settings.qwen.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.qwen.endpoint())
        }
        AiTtsProvider.DOUBAO -> {
            needKey(AiSpeechCredentialField.DOUBAO_TTS)
            requireConfig(resolved.modelId, "resource_id", ttsProvider = provider)
            requireConfig(settings.doubao.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.doubao.baseUrl)
            if (settings.doubao.legacyAuth) requireConfig(settings.doubao.appId, "app_id", ttsProvider = provider)
        }
        AiTtsProvider.GEMINI -> {
            needKey(AiSpeechCredentialField.GEMINI_TTS)
            requireConfig(resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(settings.gemini.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.gemini.baseUrl)
            checkStyle(settings.gemini.style, provider)
        }
        AiTtsProvider.MINIMAX -> {
            needKey(AiSpeechCredentialField.MINIMAX_TTS)
            requireConfig(resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(settings.minimax.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.minimax.baseUrl)
            if (!settings.minimax.speed.isFinite() || settings.minimax.speed !in 0.5f..2f) {
                throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "speed_range")
            }
        }
        AiTtsProvider.MIMO -> {
            needKey(AiSpeechCredentialField.MIMO_TTS)
            requireConfig(resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(settings.mimoTts.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.mimoTts.baseUrl)
            checkStyle(settings.mimoTts.style, provider)
        }
        AiTtsProvider.DEEPSEEK -> {
            if (!hasProviderDeepSeekKey) needKey(AiSpeechCredentialField.DEEPSEEK_TTS)
            requireConfig(settings.deepseekTts.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.deepseekTts.baseUrl)
        }
        AiTtsProvider.OPENAI_COMPATIBLE -> {
            needKey(AiSpeechCredentialField.OPENAI_TTS)
            requireConfig(resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(settings.openaiTts.voice, "voice", ttsProvider = provider)
            speechBaseUrl(settings.openaiTts.baseUrl)
            if (!settings.openaiTts.speed.isFinite() || settings.openaiTts.speed !in 0.25f..4f) {
                throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "speed_range")
            }
            if (caps.supportsStyle) checkStyle(settings.openaiTts.instructions, provider)
        }
    }
}

/**
 * 校验识别方向配置。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @throws AiSpeechFailure 必填项缺失或参数越界时
 * @author Joker.X
 */
private fun validateRecognition(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    hasProviderDeepSeekKey: Boolean,
) {
    if (!settings.recognitionEnabled) return
    val provider = settings.asrProvider
    if (provider == AiAsrProvider.SYSTEM) return
    val resolved = AiSpeechModelCatalog.resolveAsr(settings)
    fun needKey(field: AiSpeechCredentialField) =
        requireConfig(credentials.value(field), "key_" + field.name.lowercase(), asrProvider = provider)

    when (provider) {
        AiAsrProvider.SYSTEM -> Unit
        AiAsrProvider.QWEN_REALTIME, AiAsrProvider.QWEN_FLASH, AiAsrProvider.QWEN_FILE -> {
            needKey(AiSpeechCredentialField.QWEN_ASR)
            requireConfig(resolved.modelId, "asr_model", asrProvider = provider)
            speechBaseUrl(settings.qwenAsr.endpoint())
            if (provider == AiAsrProvider.QWEN_FILE) validateSpeechOss(settings.oss, credentials)
        }
        AiAsrProvider.DOUBAO -> {
            needKey(AiSpeechCredentialField.DOUBAO_ASR)
            requireConfig(resolved.modelId, "resource_id", asrProvider = provider)
            speechBaseUrl(settings.doubaoAsr.baseUrl)
            if (settings.doubaoAsr.legacyAuth) requireConfig(settings.doubaoAsr.appId, "app_id", asrProvider = provider)
        }
        AiAsrProvider.MIMO -> {
            needKey(AiSpeechCredentialField.MIMO_ASR)
            requireConfig(resolved.modelId, "asr_model", asrProvider = provider)
            speechBaseUrl(settings.mimoAsr.baseUrl)
        }
        AiAsrProvider.DEEPSEEK -> {
            if (!hasProviderDeepSeekKey) needKey(AiSpeechCredentialField.DEEPSEEK_ASR)
            speechBaseUrl(settings.deepseekAsr.baseUrl)
        }
        AiAsrProvider.OPENAI_COMPATIBLE -> {
            needKey(AiSpeechCredentialField.OPENAI_ASR)
            requireConfig(resolved.modelId, "asr_model", asrProvider = provider)
            speechBaseUrl(settings.openaiAsr.baseUrl)
        }
    }
}

/**
 * 校验 OSS 临时存储配置。
 *
 * 只检查 OSS 自身字段：地域、Bucket、目录前缀、HTTPS 地域域名与 AccessKey 对，
 * 供独立配置页保存与千问文件转写预检共用。
 *
 * @param config OSS 配置
 * @param credentials 语音凭据中的 OSS AccessKey
 * @throws AiSpeechFailure 必填项缺失或格式非法时
 * @author Joker.X
 */
internal fun validateSpeechOss(config: AiSpeechOssConfig, credentials: AiSpeechCredentials) {
    val provider = AiAsrProvider.QWEN_FILE
    requireConfig(config.region.trim(), "oss_region", asrProvider = provider)
    requireConfig(config.bucket.trim(), "oss_bucket", asrProvider = provider)
    requireConfig(credentials.ossAccessKeyId.trim(), "oss_key_id", asrProvider = provider)
    requireConfig(credentials.ossAccessKeySecret.trim(), "oss_key_secret", asrProvider = provider)
    speechBaseUrl(config.endpoint.trim())
    if (!Regex("[a-z0-9][a-z0-9-]{1,61}[a-z0-9]").matches(config.bucket.trim()) ||
        config.prefix.split('/').any { it == ".." || it == "." }
    ) {
        throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, asrProvider = provider, detail = "oss_invalid")
    }
}

/**
 * 校验朗读风格长度。
 *
 * @param style 朗读风格
 * @param provider 播报服务商
 * @throws AiSpeechFailure 超过上限时
 */
private fun checkStyle(style: String, provider: AiTtsProvider) {
    style.requireSpeechStyle(provider)
}

/**
 * 校验并规范化语音服务地址。
 *
 * @return 去除结尾斜杠的地址
 * @throws AiSpeechFailure 非 HTTPS、带认证信息、查询参数或片段时
 * @author Joker.X
 */
internal fun speechBaseUrl(value: String): String = value.requireSpeechBaseUrl()

/**
 * 解析模型供应商中可复用的 DeepSeek 凭据。
 *
 * 优先使用当前选中的模型供应商配置；当前配置不是 DeepSeek 时回落首个已配置密钥且来源为 DeepSeek 的配置。
 *
 * @param configs 已保存的模型供应商配置
 * @param selectedConfigId 当前选中配置标识
 * @param resolveSource 解析配置来源类型的函数
 * @param isDeepSeek 判断来源类型是否为 DeepSeek 的函数
 * @return 复用的 API Key 与服务根地址，没有可用配置时为 null
 * @author Joker.X
 */
internal fun resolveDeepSeekProviderCredentials(
    configs: List<Pair<String, String>>,
    selectedConfigId: String?,
    resolveSource: (configId: String) -> String,
    isDeepSeek: (sourceType: String) -> Boolean,
): Pair<String, String>? {
    val candidates = configs.filter { (_, key) -> key.isNotBlank() }
    val selected = candidates.firstOrNull { (id, _) -> id == selectedConfigId }
        ?.takeIf { (id, _) -> isDeepSeek(resolveSource(id)) }
    val provider = selected ?: candidates.firstOrNull { (id, _) -> isDeepSeek(resolveSource(id)) }
    return provider?.let { it.second.trim() to "" }
}
