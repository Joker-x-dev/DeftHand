package com.joker.defthand.feature.ai.impl.state

/**
 * 子智能体设置页阶段。
 *
 * 只表达设置读取中、就绪或读取失败；设置本体、模型选项与思考强度由独立状态流暴露。
 */
internal sealed interface SubagentSettingsUiState {

    /** 正在读取持久化设置与模型配置。 */
    data object Loading : SubagentSettingsUiState

    /** 设置已就绪。 */
    data object Success : SubagentSettingsUiState

    /** 设置读取失败。 */
    data object Error : SubagentSettingsUiState
}
