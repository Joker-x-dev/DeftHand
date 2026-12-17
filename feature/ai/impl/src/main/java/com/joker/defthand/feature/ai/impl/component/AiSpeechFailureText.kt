package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SPEECH_CONFIG_MISSING_PREFIX
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音异常文案。
 *
 * 失败类别翻译为面向用户的说明；缺少凭据时带上具体服务商名称，保存或识别预检缺少字段时
 * 指出具体缺失项；详细错误码只进入日志。
 *
 * @return 展示文案
 * @author Joker.X
 */
@Composable
internal fun AiSpeechFailure.message(): String = when (code) {
    AiSpeechErrorCode.CREDENTIALS -> if (asrProvider != null) {
        stringResource(AiImplRes.string.ai_speech_error_missing_key_asr, providerName())
    } else {
        stringResource(AiImplRes.string.ai_speech_error_missing_key_tts, providerName())
    }
    AiSpeechErrorCode.CONFIGURATION -> when {
        detail == "no_provider" -> stringResource(AiImplRes.string.ai_speech_error_no_provider)
        detail == "system_9_service_permission" -> stringResource(AiImplRes.string.ai_speech_error_system_unavailable)
        detail.startsWith(SPEECH_CONFIG_MISSING_PREFIX) -> stringResource(
            AiImplRes.string.ai_speech_config_required,
            stringResource(speechConfigFieldLabelRes(detail.removePrefix(SPEECH_CONFIG_MISSING_PREFIX))),
        )
        else -> stringResource(AiImplRes.string.ai_speech_error_configuration)
    }
    AiSpeechErrorCode.PERMISSION -> stringResource(AiImplRes.string.ai_speech_error_permission)
    AiSpeechErrorCode.AUDIO -> stringResource(AiImplRes.string.ai_speech_error_audio)
    AiSpeechErrorCode.NETWORK -> stringResource(AiImplRes.string.ai_speech_error_network)
    AiSpeechErrorCode.TIMEOUT -> stringResource(AiImplRes.string.ai_speech_error_timeout)
    AiSpeechErrorCode.AUTHENTICATION -> stringResource(AiImplRes.string.ai_speech_error_auth)
    AiSpeechErrorCode.RATE_LIMITED -> stringResource(AiImplRes.string.ai_speech_error_rate)
    AiSpeechErrorCode.SERVER -> stringResource(AiImplRes.string.ai_speech_error_server)
    AiSpeechErrorCode.PROTOCOL -> stringResource(AiImplRes.string.ai_speech_error_protocol)
    AiSpeechErrorCode.NO_SPEECH -> stringResource(AiImplRes.string.ai_speech_error_no_speech)
    AiSpeechErrorCode.CANCELLED -> stringResource(AiImplRes.string.ai_speech_error_cancelled)
}
