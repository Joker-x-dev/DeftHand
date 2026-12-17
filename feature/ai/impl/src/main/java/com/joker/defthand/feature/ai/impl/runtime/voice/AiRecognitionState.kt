package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 语音识别运行状态。
 *
 * 与页面阶段无关，供输入栏展示当前服务商、实时文本、音量与失败原因；状态变化由识别控制器驱动。
 *
 * @author Joker.X
 */
internal sealed interface AiRecognitionState {

    /** 空闲。 */
    data object Idle : AiRecognitionState

    /** 正在建立录音或连接。 */
    data class Preparing(val provider: AiAsrProvider) : AiRecognitionState

    /** 正在识别。 */
    data class Listening(
        val provider: AiAsrProvider,
        val partial: String,
        val level: Float,
    ) : AiRecognitionState

    /** 已结束录音，等待最终结果。 */
    data class Finishing(val provider: AiAsrProvider, val partial: String) : AiRecognitionState

    /** 识别失败。 */
    data class Error(val provider: AiAsrProvider, val failure: AiSpeechFailure) : AiRecognitionState
}

/**
 * 语音识别会话归属。
 *
 * 输入栏与悬浮球共用同一个识别控制器，事件按归属分发，避免一方的识别结果被另一方消费。
 */
internal enum class AiSpeechOwner {
    /** 对话输入栏。 */
    CHAT,

    /** 悬浮球按住说话。 */
    FLOATING_BALL,

    /** 语音设置页的识别测试，结果不进入对话输入栏。 */
    SPEECH_TEST,
}

/**
 * 识别结果。
 *
 * @param text 最终文本
 * @param autoSend 是否由停顿判定触发，需要自动发送
 * @param owner 发起本次识别的入口
 * @author Joker.X
 */
internal data class AiRecognitionOutcome(
    val text: String,
    val autoSend: Boolean,
    val owner: AiSpeechOwner = AiSpeechOwner.CHAT,
)

/**
 * 读取状态中的实时文本。
 *
 * @return 实时文本，没有时为空白
 * @author Joker.X
 */
internal val AiRecognitionState.partialText: String
    get() = when (this) {
        is AiRecognitionState.Listening -> partial
        is AiRecognitionState.Finishing -> partial
        else -> ""
    }
