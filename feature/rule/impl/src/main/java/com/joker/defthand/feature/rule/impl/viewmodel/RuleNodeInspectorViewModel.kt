package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.feature.rule.impl.state.RuleNodeInspectorUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.joker.defthand.core.accessibility.NodeTreeEntry
import com.joker.defthand.core.accessibility.expandActiveWindowTree


/**
 * 节点检查页面 ViewModel
 *
 * 读取当前活动窗口的节点树，展示类名、文本、资源 ID 与可点击性，
 * 用于排查规则选择器为何未命中。节点展开逻辑与快照审查共用。
 *
 * @author Joker.X
 */
@HiltViewModel
class RuleNodeInspectorViewModel @Inject constructor() : BaseViewModel() {

    /** 当前页面节点树可变状态源，仅由刷新动作写入。 */
    private val rowsFlow = MutableStateFlow<List<NodeTreeEntry>>(emptyList())

    /** 页面状态。 */
    val uiState: StateFlow<RuleNodeInspectorUiState> = combine(
        RuleAccessibilityService.isRunning,
        rowsFlow,
    ) { running, rows ->
        RuleNodeInspectorUiState(available = running, rows = rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleNodeInspectorUiState())

    init {
        refresh()
    }

    /**
     * 重新采集当前页面的节点树。
     *
     * @author Joker.X
     */
    fun refresh() {
        val service = RuleAccessibilityService.instance
        rowsFlow.value = if (service == null) emptyList() else service.expandActiveWindowTree()
    }
}
