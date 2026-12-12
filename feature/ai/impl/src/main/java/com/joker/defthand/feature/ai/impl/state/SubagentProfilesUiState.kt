package com.joker.defthand.feature.ai.impl.state

/**
 * 子代理档案页阶段。
 *
 * 只表达页面处于读取中、就绪还是读取失败；档案列表、编辑草稿、表单错误与操作提示都是独立业务数据，
 * 由 ViewModel 的独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface SubagentProfilesUiState {

    /** 正在读取持久化档案。 */
    data object Loading : SubagentProfilesUiState

    /** 档案已就绪。 */
    data object Success : SubagentProfilesUiState

    /** 档案读取失败。 */
    data object Error : SubagentProfilesUiState
}
