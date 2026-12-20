package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider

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

/** 语音表单字段，声明顺序与各页显示顺序一致。 */
internal enum class SpeechField {
    /** 模型或资源标识。 */
    Model,
    /** 服务地址。 */
    Endpoint,
    /** 服务密钥。 */
    Key,
    /** 旧版认证应用标识。 */
    AppId,
    /** 音色。 */
    Voice,
    /** 语速。 */
    Speed,
    /** 风格或指令。 */
    Style,
    /** 文件转写存储入口。 */
    Oss,
    /** 存储地域。 */
    Region,
    /** 存储地址。 */
    OssEndpoint,
    /** 存储桶。 */
    Bucket,
    /** 目录前缀。 */
    Prefix,
    /** 访问标识。 */
    AccessId,
    /** 访问密钥。 */
    AccessSecret,
}

/**
 * 运行时保留首错异常，表单校验收集全部字段错误。
 * @param failFast 是否在首个校验错误时抛出异常
 */
private class SpeechChecks(private val failFast: Boolean) {
    /** 按字段归类的配置错误。 */
    val errors = mutableMapOf<SpeechField, AiSpeechFailure>()

    /**
     * 记录指定字段的首个问题。
     * @param field 字段标识
     * @param failure 配置异常
     */
    fun report(field: SpeechField, failure: AiSpeechFailure) {
        if (failFast) throw failure
        errors.putIfAbsent(field, failure)
    }

    /**
     * 复用运行时校验规则并保留原始错误。
     * @param field 对应输入项
     * @param check 校验操作
     */
    fun validate(field: SpeechField, check: () -> Unit) {
        try {
            check()
        } catch (failure: AiSpeechFailure) {
            report(field, failure)
        }
    }
}

/**
 * 校验必填文本非空。
 *
 * @param field 表单字段
 * @param value 待校验文本
 * @param key 缺失字段标识
 * @param ttsProvider 播报服务商
 * @param asrProvider 识别服务商
 */
private fun SpeechChecks.requireConfig(
    field: SpeechField,
    value: String,
    key: String,
    ttsProvider: AiTtsProvider? = null,
    asrProvider: AiAsrProvider? = null,
) {
    if (value.isBlank()) report(field, missingConfig(key, ttsProvider, asrProvider))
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
    val checks = SpeechChecks(failFast = true)
    if (synthesis) checks.validateSynthesis(settings, credentials, hasProviderDeepSeekKey)
    else checks.validateRecognition(settings, credentials, hasProviderDeepSeekKey)
}

/**
 * 校验页面草稿是否可保存。
 *
 * 播报服务为关闭时无需云端配置，空配置也能保存以保留关闭状态；启用播报时按
 * [validateSpeechSettings] 校验全部必填项。识别方向未启用时直接通过。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param synthesis true 校验播报，false 校验识别
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @throws AiSpeechFailure 启用方向缺少必填项、地址非法或参数越界时
 * @author Joker.X
 */
internal fun validateSpeechSettingsForSave(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    synthesis: Boolean,
    hasProviderDeepSeekKey: Boolean = false,
) {
    if (synthesis && settings.ttsProvider == AiTtsProvider.NONE) return
    validateSpeechSettings(settings, credentials, synthesis, hasProviderDeepSeekKey)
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
private fun SpeechChecks.validateSynthesis(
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
        requireConfig(SpeechField.Key, credentials.value(field), "key_" + field.name.lowercase(), ttsProvider = provider)

    when (provider) {
        AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> Unit
        AiTtsProvider.QWEN -> {
            needKey(AiSpeechCredentialField.QWEN_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.qwen.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.qwen.endpoint()) }
        }
        AiTtsProvider.DOUBAO -> {
            needKey(AiSpeechCredentialField.DOUBAO_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "resource_id", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.doubao.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.doubao.baseUrl) }
            if (settings.doubao.legacyAuth) requireConfig(SpeechField.AppId, settings.doubao.appId, "app_id", ttsProvider = provider)
        }
        AiTtsProvider.GEMINI -> {
            needKey(AiSpeechCredentialField.GEMINI_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.gemini.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.gemini.baseUrl) }
            checkStyle(settings.gemini.style, provider)
        }
        AiTtsProvider.MINIMAX -> {
            needKey(AiSpeechCredentialField.MINIMAX_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.minimax.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.minimax.baseUrl) }
            if (!settings.minimax.speed.isFinite() || settings.minimax.speed !in 0.5f..2f) {
                report(SpeechField.Speed, AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "speed_range"))
            }
        }
        AiTtsProvider.MIMO -> {
            needKey(AiSpeechCredentialField.MIMO_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.mimoTts.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.mimoTts.baseUrl) }
            checkStyle(settings.mimoTts.style, provider)
        }
        AiTtsProvider.DEEPSEEK -> {
            if (!hasProviderDeepSeekKey) needKey(AiSpeechCredentialField.DEEPSEEK_TTS)
            requireConfig(SpeechField.Voice, settings.deepseekTts.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.deepseekTts.baseUrl) }
        }
        AiTtsProvider.OPENAI_COMPATIBLE -> {
            needKey(AiSpeechCredentialField.OPENAI_TTS)
            requireConfig(SpeechField.Model, resolved.modelId, "tts_model", ttsProvider = provider)
            requireConfig(SpeechField.Voice, settings.openaiTts.voice, "voice", ttsProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.openaiTts.baseUrl) }
            if (!settings.openaiTts.speed.isFinite() || settings.openaiTts.speed !in 0.25f..4f) {
                report(SpeechField.Speed, AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "speed_range"))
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
private fun SpeechChecks.validateRecognition(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    hasProviderDeepSeekKey: Boolean,
) {
    if (!settings.recognitionEnabled) return
    val provider = settings.asrProvider
    if (provider == AiAsrProvider.SYSTEM) return
    val resolved = AiSpeechModelCatalog.resolveAsr(settings)
    fun needKey(field: AiSpeechCredentialField) =
        requireConfig(SpeechField.Key, credentials.value(field), "key_" + field.name.lowercase(), asrProvider = provider)

    when (provider) {
        AiAsrProvider.SYSTEM -> Unit
        AiAsrProvider.QWEN_REALTIME, AiAsrProvider.QWEN_FLASH, AiAsrProvider.QWEN_FILE -> {
            needKey(AiSpeechCredentialField.QWEN_ASR)
            requireConfig(SpeechField.Model, resolved.modelId, "asr_model", asrProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.qwenAsr.endpoint()) }
            if (provider == AiAsrProvider.QWEN_FILE) {
                validate(SpeechField.Oss) { validateSpeechOss(settings.oss, credentials) }
            }
        }
        AiAsrProvider.DOUBAO -> {
            needKey(AiSpeechCredentialField.DOUBAO_ASR)
            requireConfig(SpeechField.Model, resolved.modelId, "resource_id", asrProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.doubaoAsr.baseUrl) }
            if (settings.doubaoAsr.legacyAuth) requireConfig(SpeechField.AppId, settings.doubaoAsr.appId, "app_id", asrProvider = provider)
        }
        AiAsrProvider.MIMO -> {
            needKey(AiSpeechCredentialField.MIMO_ASR)
            requireConfig(SpeechField.Model, resolved.modelId, "asr_model", asrProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.mimoAsr.baseUrl) }
        }
        AiAsrProvider.DEEPSEEK -> {
            if (!hasProviderDeepSeekKey) needKey(AiSpeechCredentialField.DEEPSEEK_ASR)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.deepseekAsr.baseUrl) }
        }
        AiAsrProvider.OPENAI_COMPATIBLE -> {
            needKey(AiSpeechCredentialField.OPENAI_ASR)
            requireConfig(SpeechField.Model, resolved.modelId, "asr_model", asrProvider = provider)
            validate(SpeechField.Endpoint) { speechBaseUrl(settings.openaiAsr.baseUrl) }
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
    SpeechChecks(failFast = true).checkOss(config, credentials)
}

/**
 * 收集独立存储页的字段错误。
 * @param config 存储配置
 * @param credentials 访问凭据
 * @return 页面顺序的错误
 */
internal fun speechOssErrors(config: AiSpeechOssConfig, credentials: AiSpeechCredentials): Map<SpeechField, AiSpeechFailure> =
    SpeechChecks(failFast = false).apply { checkOss(config, credentials) }.errors.toSortedMap()

/**
 * 收集当前语音方向的保存错误，关闭朗读时允许保存。
 * @param settings 设置草稿
 * @param credentials 凭据草稿
 * @param synthesis 是否为朗读页
 * @param hasProviderDeepSeekKey 是否能复用供应商密钥
 * @return 页面顺序的错误
 */
internal fun speechFormErrors(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    synthesis: Boolean,
    hasProviderDeepSeekKey: Boolean,
): Map<SpeechField, AiSpeechFailure> {
    if (synthesis && settings.ttsProvider == AiTtsProvider.NONE) return emptyMap()
    val checks = SpeechChecks(failFast = false)
    if (synthesis) checks.validateSynthesis(settings, credentials, hasProviderDeepSeekKey)
    else checks.validateRecognition(settings, credentials, hasProviderDeepSeekKey)
    return checks.errors.toSortedMap()
}

/**
 * 校验 OSS 表单与文件转写共用的存储参数。
 * @param config 存储配置
 * @param credentials 访问凭据
 */
private fun SpeechChecks.checkOss(config: AiSpeechOssConfig, credentials: AiSpeechCredentials) {
    val provider = AiAsrProvider.QWEN_FILE
    requireConfig(SpeechField.Region, config.region.trim(), "oss_region", asrProvider = provider)
    requireConfig(SpeechField.Bucket, config.bucket.trim(), "oss_bucket", asrProvider = provider)
    requireConfig(SpeechField.AccessId, credentials.ossAccessKeyId.trim(), "oss_key_id", asrProvider = provider)
    requireConfig(SpeechField.AccessSecret, credentials.ossAccessKeySecret.trim(), "oss_key_secret", asrProvider = provider)
    validate(SpeechField.OssEndpoint) { speechBaseUrl(config.endpoint.trim()) }
    if (!Regex("[a-z0-9][a-z0-9-]{1,61}[a-z0-9]").matches(config.bucket.trim())) {
        report(SpeechField.Bucket, AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, asrProvider = provider, detail = "oss_invalid"))
    }
    if (config.prefix.split('/').any { it == ".." || it == "." }) {
        report(SpeechField.Prefix, AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, asrProvider = provider, detail = "oss_invalid"))
    }
}

/**
 * 校验朗读风格长度。
 *
 * @param style 朗读风格
 * @param provider 播报服务商
 * @throws AiSpeechFailure 超过上限时
 */
private fun SpeechChecks.checkStyle(style: String, provider: AiTtsProvider) {
    validate(SpeechField.Style) { style.requireSpeechStyle(provider) }
}

/**
 * 校验并规范化语音服务地址。
 *
 * @return 去除结尾斜杠的地址
 * @throws AiSpeechFailure 非 HTTPS、带认证信息、查询参数或片段时
 * @author Joker.X
 */
internal fun speechBaseUrl(value: String): String = value.requireSpeechBaseUrl()
