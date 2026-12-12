package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * 语音朗读设置页 ViewModel。
 *
 * 在共享语音设置之上补充试听状态与试听动作，试听只作用于朗读方向，不读取识别状态。
 *
 * @param speechSettingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @param ttsPlayer 朗读控制器，提供试听
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechOutputSettingsViewModel @Inject constructor(
    speechSettingsState: AiSpeechSettingsState,
    credentialsState: AiSpeechCredentialsState,
    private val ttsPlayer: AiTtsPlayer,
) : AiSpeechSettingsViewModelBase(
    speechSettingsState = speechSettingsState,
    credentialsState = credentialsState,
) {

    /** 试听状态。 */
    val previewState: StateFlow<AiTtsPreviewState> = ttsPlayer.previewState

    /** 试听失败。 */
    val previewFailure: StateFlow<AiSpeechFailure?> = ttsPlayer.previewFailure

    /**
     * 用当前配置试听示例文本。
     *
     * @param text 示例文本
     * @author Joker.X
     */
    fun preview(text: String) {
        ttsPlayer.preview(text)
    }

    /** 停止试听。 */
    fun stopPreview() {
        ttsPlayer.stopPreview()
    }
}
