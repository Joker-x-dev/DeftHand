package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionOutcome
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 语音输入 ViewModel。
 *
 * 输入栏只从这里读取识别开关、运行状态与最终结果：开关来自语音设置，运行状态与结果来自识别
 * 控制器，输入栏本身不访问录音、网络或设置存储。
 *
 * @param controller 语音识别运行时
 * @param settingsState 语音设置状态
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechInputViewModel @Inject constructor(
    private val controller: AiSpeechRecognitionController,
    settingsState: AiSpeechSettingsState,
) : BaseViewModel() {

    /** 识别运行状态。 */
    val state: StateFlow<AiRecognitionState> = controller.state

    /** 识别最终结果。 */
    val outcomes: SharedFlow<AiRecognitionOutcome> = controller.outcomes

    /** 语音识别是否启用。 */
    val enabled: StateFlow<Boolean> = settingsState.settings
        .map { settings -> settings.recognitionEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 开始识别。 */
    fun start() = controller.start()

    /** 结束识别并等待最终结果。 */
    fun stop() = controller.stop()

    /** 取消识别并丢弃结果。 */
    fun cancel() = controller.cancel()

    /** 关闭失败提示。 */
    fun dismiss() = controller.cancel()
}
