package com.joker.defthand.feature.rule.impl.viewmodel

import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.impl.base.BaseAppListViewModel
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 局部无障碍白名单页面 ViewModel
 *
 * 白名单内的应用在自动化模式下改用无障碍执行。列表基于本机已安装应用，
 * 未安装的应用不会出现在白名单中。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
@HiltViewModel
class RuleScopeAppsViewModel @Inject constructor(
    appSettingsState: AppSettingsState,
    logRepository: RuleLogRepository,
) : BaseAppListViewModel(appSettingsState, logRepository) {

    init {
        initLoad()
    }

    /**
     * 提供全部已安装应用，并标记是否已加入白名单。
     *
     * @return 应用行 Flow
     * @author Joker.X
     */
    override fun observeSourceRows(): Flow<List<RuleAppRow>> = combine(
        AppInfoRepository.appInfoMapFlow,
        RuleSettingsState.a11yScopeAppListFlow,
    ) { appInfoMap, scopeAppIds ->
        appInfoMap.values
            .filterNot { it.hidden }
            .map { app ->
                RuleAppRow(
                    appId = app.id,
                    name = app.name,
                    checked = app.id in scopeAppIds,
                    isSystem = app.isSystem,
                    mtime = app.mtime,
                )
            }
    }

    /**
     * 切换应用是否加入白名单。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onToggleApp(appId: String) {
        RuleSettingsState.toggleA11yScopeApp(appId)
    }
}
