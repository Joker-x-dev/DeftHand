package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.impl.base.BaseAppListViewModel
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 按应用禁用页面 ViewModel
 *
 * 列表中的应用不执行任何规则，应用规则与全局规则都会被跳过，用于处理个别应用
 * 被规则干扰的情况。与「局部无障碍白名单」的区别：白名单决定哪些应用在自动化
 * 模式下改用无障碍执行，本页决定哪些应用完全不跑规则。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
@HiltViewModel
class RuleDisableAppsViewModel @Inject constructor(
    appSettingsState: AppSettingsState,
    logRepository: RuleLogRepository,
) : BaseAppListViewModel(appSettingsState, logRepository) {

    /** 已禁用规则的应用数量，统计口径不受搜索与筛选影响。 */
    val disabledCount: StateFlow<Int> = RuleSettingsState.blockMatchAppListFlow
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        initLoad()
    }

    /**
     * 提供全部已安装应用，并标记是否已禁用规则。
     *
     * @return 应用行 Flow
     * @author Joker.X
     */
    override fun observeSourceRows(): Flow<List<RuleAppRow>> = combine(
        AppInfoRepository.appInfoMapFlow,
        RuleSettingsState.blockMatchAppListFlow,
    ) { appInfoMap, disabledIds ->
        appInfoMap.values
            .filterNot { it.hidden }
            .map { app ->
                RuleAppRow(
                    appId = app.id,
                    name = app.name,
                    checked = app.id in disabledIds,
                    isSystem = app.isSystem,
                    mtime = app.mtime,
                )
            }
    }

    /**
     * 切换应用是否禁用规则。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onToggleApp(appId: String) {
        RuleSettingsState.toggleBlockMatchApp(appId)
    }
}
