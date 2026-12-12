package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.model.RuleSummary
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.feature.rule.impl.runtime.domain.applyAppListOptions
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 应用列表页面 ViewModel
 *
 * 与 gkd 的应用页保持一致：列出全部已安装应用，每行展示该应用生效的全局规则组数量与
 * 应用规则组数量，行尾只在「已加入应用白名单」时标记；页面本身不提供规则开关，
 * 点击整行进入该应用跨订阅的规则组配置页。
 *
 * 白名单编辑模式由页面顶栏切换，编辑模式下点行加入/移出白名单。
 *
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @param logRepository 规则记录仓库，提供最近使用与最近触发时间
 * @author Joker.X
 */
@HiltViewModel
class RuleAppsViewModel @Inject constructor(
    private val appSettingsState: AppSettingsState,
    private val logRepository: RuleLogRepository,
) : BaseDbListViewModel<RuleAppRow>() {

    /** 搜索关键词可变状态源。 */
    private val queryFlow = MutableStateFlow("")

    /** 搜索关键词。 */
    val query: StateFlow<String> = queryFlow.asStateFlow()

    /** 白名单编辑模式可变状态源。 */
    private val editWhiteListModeFlow = MutableStateFlow(false)

    /** 是否处于白名单编辑模式。 */
    val editWhiteListMode: StateFlow<Boolean> = editWhiteListModeFlow.asStateFlow()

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

    init {
        initLoad()
    }

    /**
     * 组合全部已安装应用、规则汇总与筛选排序条件。
     *
     * @return 加工后的应用行 Flow
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleAppRow>> = combine(
        AppInfoRepository.appInfoMapFlow,
        RuleSubscriptionState.ruleSummaryFlow,
        combine(
            logRepository.observeRecentAppVisits(),
            logRepository.observeRecentTriggered(),
        ) { visits, triggered -> visits to triggered },
        combine(
            appSettingsState.uiState,
            appSettingsState.whiteListState,
            queryFlow,
        ) { settings, whiteList, searchQuery -> Triple(settings, whiteList, searchQuery) },
    ) { appInfoMap, summary, recent, options ->
        val (recentVisits, recentTriggered) = recent
        val (settings, whiteList, searchQuery) = options
        applyAppListOptions(
            rows = buildRows(appInfoMap, summary, whiteList),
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
     * 构建应用行。
     *
     * 应用集合取全部已安装应用；规则规模来自规则汇总，订阅未启用或应用无规则时为 0。
     *
     * @param appInfoMap 全部已安装应用信息
     * @param summary 当前生效的规则汇总
     * @param whiteList 应用白名单
     * @return 应用行列表
     * @author Joker.X
     */
    private fun buildRows(
        appInfoMap: Map<String, com.joker.defthand.core.model.entity.AppInfo>,
        summary: RuleSummary,
        whiteList: Set<String>,
    ): List<RuleAppRow> = appInfoMap.values
        .filterNot { it.hidden }
        .map { app ->
            RuleAppRow(
                appId = app.id,
                name = app.name,
                globalGroups = summary.appIdToGlobalGroupCount[app.id] ?: 0,
                appGroups = summary.appIdToAllGroups[app.id]?.count { it.enable } ?: 0,
                whitelisted = app.id in whiteList,
                isSystem = app.isSystem,
                installed = true,
                mtime = app.mtime,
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
    fun onToggleWhiteListFilter() {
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

    /** 切换白名单编辑模式。 */
    fun onToggleEditWhiteListMode() {
        editWhiteListModeFlow.value = !editWhiteListModeFlow.value
    }

    /** 退出白名单编辑模式。 */
    fun onCloseEditWhiteListMode() {
        editWhiteListModeFlow.value = false
    }

    /**
     * 切换应用是否加入白名单。
     *
     * 与 gkd 一致：白名单只控制该应用是否执行规则，不改变任何规则组开关配置。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onToggleWhiteList(appId: String) {
        val current = appSettingsState.whiteListState.value
        val next = if (appId in current) current - appId else current + appId
        appSettingsState.updateWhiteListPackages(next)
    }

    /**
     * 打开该应用跨订阅的规则组配置页。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onOpenApp(appId: String) {
        RuleNavigator.toRuleAppConfig(appId)
    }

    /**
     * 打开应用白名单编辑页。
     *
     * @author Joker.X
     */
    fun onOpenWhiteListEdit() {
        RuleNavigator.toRuleWhiteList()
    }

    companion object {
        /** 默认分组：系统应用与用户应用。 */
        const val DEFAULT_GROUP_FLAGS = 3
    }
}
