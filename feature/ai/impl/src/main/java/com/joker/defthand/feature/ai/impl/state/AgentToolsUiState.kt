package com.joker.defthand.feature.ai.impl.state

/**
 * 工具列表页阶段。
 *
 * 只表达页面处于读取中、就绪还是读取失败；工具分组与开关状态是独立业务数据，
 * 由 ViewModel 的独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface AgentToolsUiState {

    /** 正在读取持久化设置。 */
    data object Loading : AgentToolsUiState

    /** 设置已就绪。 */
    data object Success : AgentToolsUiState

    /** 设置读取失败。 */
    data object Error : AgentToolsUiState
}
