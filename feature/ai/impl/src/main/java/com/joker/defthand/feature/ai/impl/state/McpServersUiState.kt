package com.joker.defthand.feature.ai.impl.state

/**
 * MCP 服务器页阶段。
 *
 * 只表达页面处于读取中、就绪还是读取失败；服务器列表、编辑草稿与连接测试结果是独立业务数据，
 * 由 ViewModel 的独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface McpServersUiState {

    /** 正在读取持久化配置。 */
    data object Loading : McpServersUiState

    /** 配置已就绪。 */
    data object Success : McpServersUiState

    /** 配置读取失败。 */
    data object Error : McpServersUiState
}
