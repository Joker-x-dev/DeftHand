package com.joker.defthand.feature.ai.impl.state

/**
 * 语音设置页阶段。
 *
 * 只表达设置读取中、就绪或读取失败；语音设置本体由独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface AiSpeechSettingsUiState {

    /** 正在读取持久化设置。 */
    data object Loading : AiSpeechSettingsUiState

    /** 设置已就绪。 */
    data object Success : AiSpeechSettingsUiState

    /** 设置读取失败。 */
    data object Error : AiSpeechSettingsUiState
}
