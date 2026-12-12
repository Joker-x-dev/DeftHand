package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogRow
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
 * 无障碍事件日志页面 ViewModel
 *
 * 展示无障碍服务收到的原始事件，用于排查规则为何没有命中。记录来自 Room，数据变化自动刷新，
 * 因此复用数据库列表基类处理加载中、空数据与错误状态；记录开关默认关闭，关闭时引擎不产生日志开销。
 *
 * @param logRepository 规则记录仓库
 * @author Joker.X
 */
@HiltViewModel
class RuleA11yEventLogViewModel @Inject constructor(
    private val logRepository: RuleLogRepository,
) : BaseDbListViewModel<RuleA11yEventLogRow>() {

    /** 事件记录开关是否开启。 */
    val loggingEnabled: StateFlow<Boolean> = RuleSettingsState.storeFlow
        .map { it.enableA11yEventLog }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        initLoad()
    }

    /**
     * 提供无障碍事件记录查询。
     *
     * @return 事件记录 Flow，按时间倒序
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleA11yEventLogRow>> =
        logRepository.observeA11yEventRecords()

    /**
     * 切换事件记录开关。
     *
     * @author Joker.X
     */
    fun onToggleLogging() {
        RuleSettingsState.toggleA11yEventLog()
    }

    /**
     * 清空全部事件记录。
     *
     * @author Joker.X
     */
    fun onClear() {
        viewModelScope.launch { logRepository.clearA11yEventRecords() }
    }
}
