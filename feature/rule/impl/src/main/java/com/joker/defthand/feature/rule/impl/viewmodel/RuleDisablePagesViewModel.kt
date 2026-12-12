package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.state.disabledPageKey
import com.joker.defthand.feature.rule.api.state.parseDisabledPageKey
import com.joker.defthand.feature.rule.api.model.RuleDisabledPageRow
import com.joker.defthand.feature.rule.impl.state.RuleDisablePagesUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn



/**
 * 按页面禁用页面 ViewModel
 *
 * 按「应用 + 界面」维度关闭规则执行，用于屏蔽某个页面内的误触发。已禁用页面独立存放，
 * 候选页面来自界面日志记录的顶层界面，避免用户手工输入类名。
 *
 * @param logRepository 规则记录仓库，提供界面日志中的候选页面
 * @author Joker.X
 */
@HiltViewModel
class RuleDisablePagesViewModel @Inject constructor(
    private val logRepository: RuleLogRepository,
) : BaseViewModel() {

    /** 页面状态。 */
    val uiState: StateFlow<RuleDisablePagesUiState> = combine(
        RuleSettingsState.disabledPageListFlow,
        logRepository.observeActivityRecords(),
        AppInfoRepository.appInfoMapFlow,
    ) { disabledKeys, records, appInfoMap ->
        val nameOf = { appId: String -> appInfoMap[appId]?.name ?: appId }
        RuleDisablePagesUiState(
            disabled = disabledKeys
                .mapNotNull { key -> parseDisabledPageKey(key) }
                .map { (appId, activityId) ->
                    RuleDisabledPageRow(appId, nameOf(appId), activityId)
                }
                .sortedWith(compareBy({ it.appName }, { it.activityId })),
            // 候选页面按应用与界面去重，并排除已禁用项
            candidates = records
                .filter { !it.activityId.isNullOrEmpty() }
                .distinctBy { it.appId to it.activityId }
                .filterNot { disabledPageKey(it.appId, it.activityId!!) in disabledKeys }
                .map { RuleDisabledPageRow(it.appId, it.appName, it.activityId!!) }
                .sortedWith(compareBy({ it.appName }, { it.activityId })),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleDisablePagesUiState())

    /**
     * 切换指定页面的规则禁用状态。
     *
     * @param appId 应用包名
     * @param activityId 界面完整类名
     * @author Joker.X
     */
    fun onTogglePage(appId: String, activityId: String) {
        RuleSettingsState.toggleDisabledPage(appId, activityId)
    }
}
