package com.joker.defthand.feature.rule.impl.base

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.impl.runtime.domain.applyAppListOptions
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 规则模块应用列表页面基类
 *
 * 规则模块有多个「展示应用并逐个开关」的页面（应用列表、按应用禁用、屏蔽无障碍、局部无障碍白名单等），
 * 它们的数据来源、排序、分组、白名单筛选与搜索逻辑完全一致，只有标题、数据范围与开关语义不同。
 * 本基类统一承载这套逻辑，子类只需提供应用行来源与开关行为，页面即可获得一致的筛选排序与缺省状态。
 *
 * 列表状态（加载中 / 空 / 错误）由 [BaseDbListViewModel] 提供。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
abstract class BaseAppListViewModel(
    protected val appSettingsState: AppSettingsState,
    private val logRepository: RuleLogRepository,
) : BaseDbListViewModel<RuleAppRow>() {

    /** 搜索关键词可变状态源。 */
    private val queryFlow = MutableStateFlow("")

    /** 搜索关键词。 */
    val query: StateFlow<String> = queryFlow.asStateFlow()

    /** 当前排序方式。 */
    val sortOption: StateFlow<AppSortOption> = appSettingsState.uiState
        .map { AppSortOption.of(it.appSortOption) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSortOption.ByAppName)

    /** 当前分组标记。 */
    val groupFlags: StateFlow<Int> = appSettingsState.uiState
        .map { it.appGroupFlags }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DEFAULT_GROUP_FLAGS)

    /** 是否仅展示白名单应用。 */
    val showWhiteListOnly: StateFlow<Boolean> = appSettingsState.uiState
        .map { it.showWhiteListOnly }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * 子类提供应用行来源，行内已包含勾选状态与用于展示的摘要。
     *
     * @return 应用行 Flow
     * @author Joker.X
     */
    protected abstract fun observeSourceRows(): Flow<List<RuleAppRow>>

    /**
     * 组合应用行与排序、分组、白名单、搜索条件。
     *
     * @return 加工后的应用行 Flow
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleAppRow>> = combine(
        observeSourceRows(),
        combine(
            logRepository.observeRecentAppVisits(),
            logRepository.observeRecentTriggered(),
        ) { visits, triggered -> visits to triggered },
        combine(
            appSettingsState.uiState,
            appSettingsState.whiteListState,
            queryFlow,
        ) { settings, whiteList, searchQuery -> Triple(settings, whiteList, searchQuery) },
    ) { rows, recent, options ->
        val (recentVisits, recentTriggered) = recent
        val (settings, whiteList, searchQuery) = options
        applyAppListOptions(
            rows = rows,
            groupFlags = settings.appGroupFlags,
            whiteListOnly = settings.showWhiteListOnly,
            whiteList = whiteList,
            query = searchQuery,
            sort = AppSortOption.of(settings.appSortOption),
            recentVisits = recentVisits,
            recentTriggered = recentTriggered,
        )
    }

    /**
     * 更新排序方式。
     *
     * @param option 排序方式
     * @author Joker.X
     */
    fun onSortChange(option: AppSortOption) {
        appSettingsState.updateAppSortOption(option.value)
    }

    /**
     * 更新分组标记。
     *
     * @param flags 分组标记
     * @author Joker.X
     */
    fun onGroupFlagsChange(flags: Int) {
        appSettingsState.updateAppGroupFlags(flags)
    }

    /** 切换是否仅展示白名单应用。 */
    fun onToggleWhiteList() {
        appSettingsState.updateShowWhiteListOnly(!showWhiteListOnly.value)
    }

    /**
     * 更新搜索关键词。
     *
     * @param value 最新输入内容
     * @author Joker.X
     */
    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    companion object {
        /** 默认分组：系统应用与用户应用。 */
        const val DEFAULT_GROUP_FLAGS = 3
    }
}
