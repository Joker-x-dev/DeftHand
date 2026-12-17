package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.runtime.voice.AiDeepSeekSpeechProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechAccountVoicesClient
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 语音输入设置页 ViewModel。
 *
 * 只负责语音识别方向的设置草稿、保存校验与识别测试，不读取朗读状态；页面阶段与草稿由基类承担。
 *
 * @param speechSettingsState 已保存的语音设置状态
 * @param credentialsState 已保存的语音凭据状态
 * @param accountVoicesClient 账号音色拉取客户端
 * @param recognitionController 语音识别运行时
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechInputSettingsViewModel @Inject constructor(
    speechSettingsState: AiSpeechSettingsState,
    credentialsState: AiSpeechCredentialsState,
    accountVoicesClient: AiSpeechAccountVoicesClient,
    recognitionController: AiSpeechRecognitionController,
    deepSeekProvider: AiDeepSeekSpeechProvider,
) : AiSpeechSettingsViewModelBase(
    speechSettingsState = speechSettingsState,
    credentialsState = credentialsState,
    accountVoicesClient = accountVoicesClient,
    recognitionController = recognitionController,
    deepSeekProvider = deepSeekProvider,
) {

    /** 本页只保存识别方向配置。 */
    override val isSynthesisPage: Boolean = false
}
