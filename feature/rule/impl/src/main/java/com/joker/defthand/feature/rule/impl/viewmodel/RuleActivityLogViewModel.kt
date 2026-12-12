package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.model.RuleActivityLogRow
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 界面日志页面 ViewModel
 *
 * 展示顶层界面切换记录，用于排查规则为何未命中。记录来自 Room，数据变化自动刷新，
 * 因此复用数据库列表基类处理加载中、空数据与错误状态。
 *
 * @param logRepository 规则记录仓库
 * @author Joker.X
 */
@HiltViewModel
class RuleActivityLogViewModel @Inject constructor(
    private val logRepository: RuleLogRepository,
) : BaseDbListViewModel<RuleActivityLogRow>() {

    /** 界面切换日志记录开关是否开启。 */
    val loggingEnabled: StateFlow<Boolean> = RuleSettingsState.storeFlow
        .map { it.enableActivityLog }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        initLoad()
    }

    /** 切换界面切换日志开关。 */
    fun onToggleLogging() {
        RuleSettingsState.toggleEnableActivityLog()
    }

    /**
     * 提供界面切换记录查询。
     *
     * @return 界面切换记录 Flow，按时间倒序
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleActivityLogRow>> =
        logRepository.observeActivityRecords()

    /**
     * 清空全部界面切换记录。
     *
     * @author Joker.X
     */
    fun onClearAll() {
        viewModelScope.launch {
            logRepository.clearActivityRecords()
        }
    }
}
