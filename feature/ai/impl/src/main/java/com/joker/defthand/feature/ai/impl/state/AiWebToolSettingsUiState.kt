package com.joker.defthand.feature.ai.impl.state

/**
 * 网页工具设置页阶段。
 *
 * 只表达设置读取中、就绪或读取失败；设置本体由独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface AiWebToolSettingsUiState {

    /** 正在读取持久化设置。 */
    data object Loading : AiWebToolSettingsUiState

    /** 设置已就绪。 */
    data object Success : AiWebToolSettingsUiState

    /** 设置读取失败。 */
    data object Error : AiWebToolSettingsUiState
}
