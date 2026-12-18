package com.joker.defthand.feature.ai.impl.state

/**
 * 本地 MCP 服务调用记录页阶段。
 *
 * 调用记录作为独立业务数据由 ViewModel 的只读状态流暴露；记录列表为空时仍处于就绪阶段，
 * 由页面内容渲染空态说明。
 *
 * @author Joker.X
 */
internal sealed interface McpServerCallsUiState {

    /** 正在准备调用记录。 */
    data object Loading : McpServerCallsUiState

    /** 调用记录已就绪。 */
    data object Success : McpServerCallsUiState

    /** 读取调用记录失败。 */
    data object Error : McpServerCallsUiState
}
