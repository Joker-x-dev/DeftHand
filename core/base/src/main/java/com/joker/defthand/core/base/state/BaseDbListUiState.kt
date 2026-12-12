package com.joker.defthand.core.base.state

/**
 * 数据库列表UI状态
 *
 * 封装数据库列表页面的四种状态：加载中、成功、错误和空数据。
 * 与网络列表不同，数据库列表由 Room 的 `Flow` 自动推送变更，不区分下拉刷新与加载更多。
 *
 * @author Joker.X
 */
sealed class BaseDbListUiState {
    /** 加载中状态。 */
    data object Loading : BaseDbListUiState()

    /** 成功状态。 */
    data object Success : BaseDbListUiState()

    /** 错误状态。 */
    data object Error : BaseDbListUiState()

    /** 空数据状态。 */
    data object Empty : BaseDbListUiState()
}
