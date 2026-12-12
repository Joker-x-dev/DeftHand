package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotDetailUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn


/**
 * 快照详情页面 ViewModel
 *
 * @param repository 快照仓库
 * @param navKey 导航参数
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleSnapshotDetailViewModel.Factory::class)
class RuleSnapshotDetailViewModel @AssistedInject constructor(
    repository: RuleSnapshotRepository,
    @Assisted private val navKey: RuleRoutes.RuleSnapshotDetail,
) : BaseViewModel() {

    /** 页面状态。 */
    val uiState: StateFlow<RuleSnapshotDetailUiState> = repository
        .observeSnapshot(navKey.snapshotId)
        .map { RuleSnapshotDetailUiState(snapshot = it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            RuleSnapshotDetailUiState(),
        )

    /**
     * Assisted Factory
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel 实例
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: RuleRoutes.RuleSnapshotDetail): RuleSnapshotDetailViewModel
    }
}
