package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.runtime.voice.AiDeepSeekSpeechProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechAccountVoicesClient
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * 语音朗读设置页 ViewModel。
 *
 * 在共享草稿与保存能力之上补充试听状态与试听动作，试听使用当前页面草稿，不写入已保存设置。
 *
 * @param speechSettingsState 已保存的语音设置状态
 * @param credentialsState 已保存的语音凭据状态
 * @param accountVoicesClient 账号音色拉取客户端
 * @param recognitionController 语音识别运行时
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @param ttsPlayer 朗读控制器，提供试听
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechOutputSettingsViewModel @Inject constructor(
    speechSettingsState: AiSpeechSettingsState,
    credentialsState: AiSpeechCredentialsState,
    accountVoicesClient: AiSpeechAccountVoicesClient,
    recognitionController: AiSpeechRecognitionController,
    deepSeekProvider: AiDeepSeekSpeechProvider,
    private val ttsPlayer: AiTtsPlayer,
) : AiSpeechSettingsViewModelBase(
    speechSettingsState = speechSettingsState,
    credentialsState = credentialsState,
    accountVoicesClient = accountVoicesClient,
    recognitionController = recognitionController,
    deepSeekProvider = deepSeekProvider,
    isSynthesisPage = true,
) {


    /** 试听状态。 */
    val previewState: StateFlow<AiTtsPreviewState> = ttsPlayer.previewState

    /** 试听失败。 */
    val previewFailure: StateFlow<AiSpeechFailure?> = ttsPlayer.previewFailure

    /**
     * 用当前草稿配置试听示例文本。
     *
     * @param text 示例文本
     * @author Joker.X
     */
    fun preview(text: String) {
        if (previewState.value != AiTtsPreviewState.IDLE) return
        launchExternalFormAction(
            state = previewState,
            active = { it != AiTtsPreviewState.IDLE },
            start = {
                ttsPlayer.preview(text, draft.value.settings, draft.value.credentials)
                previewState.value != AiTtsPreviewState.IDLE
            },
            stop = { ttsPlayer.stopPreview() },
        )
    }

    /** 停止试听。 */
    fun stopPreview() = cancelFormAction()

}
