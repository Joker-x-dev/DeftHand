package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionOutcome
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechOwner
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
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

    /** 识别运行状态：悬浮球发起的会话对输入栏表现为空闲，避免串写输入框。 */
    val state: StateFlow<AiRecognitionState> = combine(controller.state, controller.activeOwner) { state, owner ->
        if (owner == AiSpeechOwner.CHAT) state else AiRecognitionState.Idle
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiRecognitionState.Idle)

    /** 识别最终结果：只转发输入栏发起的会话结果。 */
    val outcomes: SharedFlow<AiRecognitionOutcome> = controller.outcomes
        .filter { outcome -> outcome.owner == AiSpeechOwner.CHAT }
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 0)

    /** 语音识别是否启用。 */
    val enabled: StateFlow<Boolean> = settingsState.settings
        .map { settings -> settings.recognitionEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * 开始识别。
     *
     * 等待设置与凭据完成首次水合后校验并开始采集。
     *
     * @return 校验通过并开始采集时为 true
     */
    suspend fun start(): Boolean = controller.start()

    /** 结束识别并等待最终结果。 */
    fun stop() = controller.stop()

    /** 取消识别并丢弃结果。 */
    fun cancel() = controller.cancel()

    /** 关闭失败提示。 */
    fun dismiss() = controller.dismissError()
}
