package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 语音输入设置页 ViewModel。
 *
 * 只负责语音识别方向的设置与凭据，不读取朗读状态；页面阶段与共享字段由基类承担。
 *
 * @param speechSettingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechInputSettingsViewModel @Inject constructor(
    speechSettingsState: AiSpeechSettingsState,
    credentialsState: AiSpeechCredentialsState,
) : AiSpeechSettingsViewModelBase(
    speechSettingsState = speechSettingsState,
    credentialsState = credentialsState,
)
