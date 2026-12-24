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
 * 屏蔽无障碍页面 ViewModel
 *
 * 列表内的应用在「局部关闭」生效时暂停规则匹配与节点读取，无障碍服务保持连接，
 * 用于缓解界面异常或游戏掉帧。独立列表仅在「跟随匹配屏蔽」关闭时参与判定。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
@HiltViewModel
class RuleBlockA11yAppsViewModel @Inject constructor(
    appSettingsState: AppSettingsState,
    logRepository: RuleLogRepository,
) : BaseAppListViewModel(appSettingsState, logRepository) {

    /** 已屏蔽无障碍的应用数量，统计口径不受搜索与筛选影响。 */
    val blockedCount: StateFlow<Int> = RuleSettingsState.blockA11yAppListFlow
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** 屏蔽列表是否跟随按应用禁用列表。 */
    val followMatch: StateFlow<Boolean> = RuleSettingsState.storeFlow
        .map { it.blockA11yAppListFollowMatch }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        initLoad()
    }

    /**
     * 提供全部已安装应用，并标记是否已屏蔽无障碍。
     *
     * @return 应用行 Flow
     * @author Joker.X
     */
    override fun observeSourceRows(): Flow<List<RuleAppRow>> = combine(
        AppInfoRepository.appInfoMapFlow,
        RuleSettingsState.blockA11yAppListFlow,
    ) { appInfoMap, blockedIds ->
        appInfoMap.values
            .filterNot { it.hidden }
            .map { app ->
                RuleAppRow(
                    appId = app.id,
                    name = app.name,
                    checked = app.id in blockedIds,
                    isSystem = app.isSystem,
                    mtime = app.mtime,
                )
            }
    }

    /**
     * 切换应用是否屏蔽无障碍。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onToggleApp(appId: String) {
        RuleSettingsState.toggleBlockA11yApp(appId)
    }
}
