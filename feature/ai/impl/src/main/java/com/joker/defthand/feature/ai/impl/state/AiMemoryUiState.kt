package com.joker.defthand.feature.ai.impl.state

/**
 * 记忆管理页阶段。
 *
 * 只表达页面当前处于加载、有内容、空内容还是读取失败阶段；作用域条目、选中作用域、编辑草稿、
 * 保存状态与操作提示都由 ViewModel 的独立状态流提供。
 *
 * @author Joker.X
 */
internal sealed interface AiMemoryUiState {

    /** 首屏读取中。 */
    data object Loading : AiMemoryUiState

    /** 至少一个作用域存有记忆内容。 */
    data object Success : AiMemoryUiState

    /** 尚未有任何作用域写入记忆。 */
    data object Empty : AiMemoryUiState

    /** 读取失败，页面展示失败提示并提供重试。 */
    data object Error : AiMemoryUiState
}
