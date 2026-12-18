package com.joker.defthand.feature.ai.impl.state

/**
 * 本地 MCP 服务设置页阶段。
 *
 * 只表达页面处于读取中、就绪或读取失败；服务配置、运行状态、访问令牌、可用分级与通知状态
 * 均为独立业务数据，由 ViewModel 的独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface McpServerHostUiState {

    /** 正在读取持久化配置与访问令牌。 */
    data object Loading : McpServerHostUiState

    /** 配置与令牌已就绪。 */
    data object Success : McpServerHostUiState

    /** 配置或令牌读取失败。 */
    data object Error : McpServerHostUiState
}
