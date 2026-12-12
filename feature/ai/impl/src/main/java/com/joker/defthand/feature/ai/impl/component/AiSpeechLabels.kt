package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiGeminiTtsModel
import com.joker.defthand.feature.ai.api.datastore.AiMimoAsrLanguage
import com.joker.defthand.feature.ai.api.datastore.AiMiniMaxTtsModel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音设置页文案映射。
 *
 * 服务商、地域、模型与凭据字段的中文名集中在此，下拉菜单、摘要与错误提示共用同一套映射，
 * 避免同一服务商在不同位置出现不一致的名称。
 *
 * @author Joker.X
 */

/**
 * 播报服务商名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiTtsProvider.labelRes(): Int = when (this) {
    AiTtsProvider.NONE -> AiImplRes.string.ai_speech_provider_none
    AiTtsProvider.SYSTEM -> AiImplRes.string.ai_speech_provider_system
    AiTtsProvider.QWEN -> AiImplRes.string.ai_speech_provider_qwen
    AiTtsProvider.DOUBAO -> AiImplRes.string.ai_speech_provider_doubao
    AiTtsProvider.GEMINI -> AiImplRes.string.ai_speech_provider_gemini
    AiTtsProvider.MINIMAX -> AiImplRes.string.ai_speech_provider_minimax
    AiTtsProvider.MIMO -> AiImplRes.string.ai_speech_provider_mimo
    AiTtsProvider.DEEPSEEK -> AiImplRes.string.ai_speech_provider_deepseek
}

/**
 * 识别服务商名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiAsrProvider.labelRes(): Int = when (this) {
    AiAsrProvider.SYSTEM -> AiImplRes.string.ai_speech_asr_system
    AiAsrProvider.QWEN_REALTIME -> AiImplRes.string.ai_speech_asr_qwen_realtime
    AiAsrProvider.QWEN_FLASH -> AiImplRes.string.ai_speech_asr_qwen_flash
    AiAsrProvider.DOUBAO -> AiImplRes.string.ai_speech_asr_doubao
    AiAsrProvider.MIMO -> AiImplRes.string.ai_speech_asr_mimo
    AiAsrProvider.DEEPSEEK -> AiImplRes.string.ai_speech_asr_deepseek
}

/**
 * 语音服务地域名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiSpeechRegion.labelRes(): Int = when (this) {
    AiSpeechRegion.BEIJING -> AiImplRes.string.ai_speech_region_beijing
    AiSpeechRegion.SINGAPORE -> AiImplRes.string.ai_speech_region_singapore
}

/**
 * Gemini 合成模型名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiGeminiTtsModel.labelRes(): Int = when (this) {
    AiGeminiTtsModel.FLASH -> AiImplRes.string.ai_speech_gemini_flash
    AiGeminiTtsModel.FLASH_LITE -> AiImplRes.string.ai_speech_gemini_flash_lite
}

/**
 * MiniMax 合成模型名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiMiniMaxTtsModel.labelRes(): Int = when (this) {
    AiMiniMaxTtsModel.TURBO -> AiImplRes.string.ai_speech_minimax_turbo
    AiMiniMaxTtsModel.HD -> AiImplRes.string.ai_speech_minimax_hd
}

/**
 * MiMo 识别语言名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiMimoAsrLanguage.labelRes(): Int = when (this) {
    AiMimoAsrLanguage.AUTO -> AiImplRes.string.ai_speech_mimo_language_auto
    AiMimoAsrLanguage.CHINESE -> AiImplRes.string.ai_speech_mimo_language_chinese
    AiMimoAsrLanguage.ENGLISH -> AiImplRes.string.ai_speech_mimo_language_english
}

/**
 * 凭据字段名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiSpeechCredentialField.labelRes(): Int = when (this) {
    AiSpeechCredentialField.QWEN_ASR,
    AiSpeechCredentialField.QWEN_TTS,
    -> AiImplRes.string.ai_speech_provider_qwen
    AiSpeechCredentialField.DOUBAO_ASR,
    AiSpeechCredentialField.DOUBAO_TTS,
    -> AiImplRes.string.ai_speech_provider_doubao
    AiSpeechCredentialField.GEMINI_TTS -> AiImplRes.string.ai_speech_provider_gemini
    AiSpeechCredentialField.MINIMAX_TTS -> AiImplRes.string.ai_speech_provider_minimax
    AiSpeechCredentialField.MIMO_ASR,
    AiSpeechCredentialField.MIMO_TTS,
    -> AiImplRes.string.ai_speech_provider_mimo
    AiSpeechCredentialField.DEEPSEEK_ASR,
    AiSpeechCredentialField.DEEPSEEK_TTS,
    -> AiImplRes.string.ai_speech_provider_deepseek
}

/**
 * 播报服务商下拉项。
 *
 * @return 服务商名称列表
 * @author Joker.X
 */
@Composable
internal fun ttsProviderItems(): List<String> =
    AiTtsProvider.entries.map { provider -> stringResource(provider.labelRes()) }

/**
 * 识别服务商下拉项。
 *
 * @return 服务商名称列表
 * @author Joker.X
 */
@Composable
internal fun asrProviderItems(): List<String> =
    AiAsrProvider.entries.map { provider -> stringResource(provider.labelRes()) }

/**
 * 语音语言名称。
 *
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun AiSpeechLanguage.labelRes(): Int = when (this) {
    AiSpeechLanguage.SYSTEM -> AiImplRes.string.ai_speech_language_system
    AiSpeechLanguage.CHINESE -> AiImplRes.string.ai_speech_language_chinese
    AiSpeechLanguage.ENGLISH -> AiImplRes.string.ai_speech_language_english
}

/**
 * 凭据错误提示中的服务商名称。
 *
 * @param failure 语音异常
 * @return 服务商名称，无法定位时为通用文案
 * @author Joker.X
 */
@Composable
internal fun AiSpeechFailure.providerName(): String = when {
    asrProvider != null -> stringResource(asrProvider.labelRes())
    ttsProvider != null -> stringResource(ttsProvider.labelRes())
    else -> stringResource(AiImplRes.string.ai_speech_provider_unknown)
}