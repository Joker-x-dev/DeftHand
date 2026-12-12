package com.joker.defthand.feature.rule.impl.viewmodel

import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.impl.base.BaseAppListViewModel
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 应用白名单页面 ViewModel
 *
 * 维护「允许使用规则」的应用白名单，复用规则模块统一的应用列表基类，
 * 因此与其它应用列表页共享排序、分组、白名单筛选与缺省状态。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组、白名单筛选与白名单数据
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
@HiltViewModel
class RuleWhiteListViewModel @Inject constructor(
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
        appSettingsState.whiteListState,
    ) { appInfoMap, whiteList ->
        appInfoMap.values
            .filterNot { it.hidden }
            .map { app ->
                RuleAppRow(
                    appId = app.id,
                    name = app.name,
                    checked = app.id in whiteList,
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
        val current = appSettingsState.whiteListState.value
        val next = if (appId in current) current - appId else current + appId
        appSettingsState.updateWhiteListPackages(next)
    }
}
