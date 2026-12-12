package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 语音链路失败原因。
 *
 * 只表达可被界面翻译的语义类别；具体服务商的错误码写入 [AiSpeechFailure.detail]，由日志记录，
 * 不直接展示给用户。
 *
 * @author Joker.X
 */
internal enum class AiSpeechErrorCode {

    /** 服务商或参数未配置。 */
    CONFIGURATION,

    /** 缺少 API Key 等凭据。 */
    CREDENTIALS,

    /** 麦克风权限被拒绝。 */
    PERMISSION,

    /** 录音或播放设备不可用。 */
    AUDIO,

    /** 网络不可达。 */
    NETWORK,

    /** 请求超时。 */
    TIMEOUT,

    /** 鉴权失败。 */
    AUTHENTICATION,

    /** 触发频率限制。 */
    RATE_LIMITED,

    /** 服务端返回失败。 */
    SERVER,

    /** 响应协议不符合预期。 */
    PROTOCOL,

    /** 没有识别到语音。 */
    NO_SPEECH,

    /** 用户取消。 */
    CANCELLED,
}

/**
 * 语音链路异常。
 *
 * 携带失败类别与相关服务商，界面据此拼出「请先配置千问播报 API Key」这类明确提示；
 * [detail] 只用于日志，不包含凭据。
 *
 * @param code 失败类别
 * @param ttsProvider 出错的播报服务商
 * @param asrProvider 出错的识别服务商
 * @param detail 服务商返回的具体错误码或状态，可为空
 * @author Joker.X
 */
internal class AiSpeechFailure(
    val code: AiSpeechErrorCode,
    val ttsProvider: AiTtsProvider? = null,
    val asrProvider: AiAsrProvider? = null,
    val detail: String = "",
) : IOException(code.name) {

    /**
     * 异常文本，仅包含类别与可选细节，凭据不会进入消息。
     *
     * @return 调试文本
     * @author Joker.X
     */
    override fun toString(): String = "AiSpeechFailure(code=$code, tts=$ttsProvider, asr=$asrProvider, detail=$detail)"
}

/**
 * 把任意异常收敛为语音链路异常。
 *
 * @param ttsProvider 当前播报服务商
 * @param asrProvider 当前识别服务商
 * @return 语音链路异常
 * @author Joker.X
 */
internal fun Throwable.toSpeechFailure(
    ttsProvider: AiTtsProvider? = null,
    asrProvider: AiAsrProvider? = null,
): AiSpeechFailure = when (this) {
    is AiSpeechFailure -> this
    is TimeoutCancellationException -> AiSpeechFailure(AiSpeechErrorCode.TIMEOUT, ttsProvider, asrProvider)
    is SecurityException -> AiSpeechFailure(AiSpeechErrorCode.PERMISSION, ttsProvider, asrProvider)
    is IOException -> AiSpeechFailure(AiSpeechErrorCode.NETWORK, ttsProvider, asrProvider, message.orEmpty())
    else -> AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, ttsProvider, asrProvider, message.orEmpty())
}

/**
 * 校验凭据非空。
 *
 * @param ttsProvider 播报服务商
 * @param asrProvider 识别服务商
 * @return 去除首尾空白的凭据
 * @throws AiSpeechFailure 凭据为空时
 * @author Joker.X
 */
internal fun String.requireSpeechKey(
    ttsProvider: AiTtsProvider? = null,
    asrProvider: AiAsrProvider? = null,
): String {
    if (isBlank()) throw AiSpeechFailure(AiSpeechErrorCode.CREDENTIALS, ttsProvider, asrProvider)
    return trim()
}

/**
 * 校验服务地址为 HTTPS 且不含认证信息与查询参数。
 *
 * @param ttsProvider 播报服务商
 * @param asrProvider 识别服务商
 * @return 不含结尾斜杠的地址
 * @throws AiSpeechFailure 地址非法时
 * @author Joker.X
 */
internal fun String.requireSpeechBaseUrl(
    ttsProvider: AiTtsProvider? = null,
    asrProvider: AiAsrProvider? = null,
): String {
    val url = trim().toHttpUrlOrNull()
    if (url == null || !url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
        url.query != null || url.fragment != null
    ) {
        throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, ttsProvider, asrProvider, "invalid_base_url")
    }
    return url.toString().trimEnd('/')
}

/**
 * 校验音色非空。
 *
 * @param provider 播报服务商
 * @return 去除首尾空白的音色
 * @throws AiSpeechFailure 音色为空时
 * @author Joker.X
 */
internal fun String.requireSpeechVoice(provider: AiTtsProvider): String {
    if (isBlank()) throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "missing_voice")
    return trim()
}

/**
 * 校验朗读风格长度。
 *
 * @param provider 播报服务商
 * @return 去除首尾空白的风格文本，空字符串表示不设置风格
 * @throws AiSpeechFailure 超过长度上限时
 * @author Joker.X
 */
internal fun String.requireSpeechStyle(provider: AiTtsProvider): String {
    val style = trim()
    if (style.length > MAX_STYLE_LENGTH) {
        throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, provider, detail = "style_too_long")
    }
    return style
}

/** 朗读风格长度上限。 */
internal const val MAX_STYLE_LENGTH = 500

/**
 * HTTPS 地址转为 WebSocket 地址。
 *
 * @return wss 地址
 * @author Joker.X
 */
internal fun String.toWebSocketUrl(): String = replaceFirst("https://", "wss://")
