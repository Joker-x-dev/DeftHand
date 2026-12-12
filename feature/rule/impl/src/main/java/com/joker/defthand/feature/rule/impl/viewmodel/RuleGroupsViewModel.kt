package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.base.state.DbListStateHolder
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.core.model.entity.AppGroupOption
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.api.model.RuleGroupRow
import com.joker.defthand.feature.rule.api.model.RuleGroupSection
import com.joker.defthand.feature.rule.impl.state.RuleGroupsUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch




/**
 * 规则组列表页面 ViewModel
 *
 * 承载三种进入方式：规则类别、应用、全局规则。选择状态由用户配置与规则组默认值共同决定，
 * 写入后经 `RuleSummaryBuilder` 立即影响生效规则。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @param configRepository 规则组用户配置仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleGroupsViewModel.Factory::class)
class RuleGroupsViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleGroups,
    private val subscriptionRepository: SubscriptionRepository,
    private val configRepository: RuleConfigRepository,
    private val logRepository: RuleLogRepository,
    private val appSettingsState: AppSettingsState,
) : BaseViewModel() {

    /** 订阅 ID。 */
    val subscriptionId: Long = navKey.subscriptionId

    /** 规则类别键，为空表示不是按类别进入。 */
    private val categoryKey: Int? = navKey.categoryKey

    /** 应用包名，为空表示不是按应用进入。 */
    private val appId: String? = navKey.appId

    /** 当前订阅可变状态源，供切换启用状态时定位规则组。 */
    private val subscription = MutableStateFlow<RawSubscription?>(null)

    /** 页面状态可变状态源。 */
    private val _uiState = MutableStateFlow(RuleGroupsUiState())

    /** 页面状态。 */
    val uiState: StateFlow<RuleGroupsUiState> = _uiState.asStateFlow()

    /** 订阅正文是否已完成首次合成，未完成前页面保持加载态。 */
    private val _loaded = MutableStateFlow(false)

    /** 列表缺省状态时序，与 ViewModel 同生命周期，界面反复订阅不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /** 列表缺省状态：首次加载保证最短加载时长，之后按是否有可见规则组切换成功或空数据。 */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    /** 搜索关键词可变状态源。 */
    private val queryFlow = MutableStateFlow("")

    /** 搜索关键词。 */
    val query: StateFlow<String> = queryFlow.asStateFlow()

    /** 当前排序方式，与应用列表共用全局设置。 */
    val sortOption: StateFlow<AppSortOption> = appSettingsState.uiState
        .map { AppSortOption.of(it.appSortOption) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSortOption.ByAppName)

    /** 当前分组标记，与应用列表共用全局设置。 */
    val groupFlags: StateFlow<Int> = appSettingsState.uiState
        .map { it.appGroupFlags }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 3)

    /** 是否仅展示白名单应用。 */
    val showWhiteListOnly: StateFlow<Boolean> = appSettingsState.uiState
        .map { it.showWhiteListOnly }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 三类用户配置合并为一个 Flow，避免组合超过五个 Flow。 */
    private val configFlow = combine(
        configRepository.observeAppGroupConfigs(subscriptionId),
        configRepository.observeGlobalGroupConfigs(subscriptionId),
        configRepository.observeCategoryConfigs(subscriptionId),
    ) { appGroupConfigs, globalGroupConfigs, categoryConfigs ->
        Triple(appGroupConfigs, globalGroupConfigs, categoryConfigs)
    }

    /** 排序、分组、白名单与搜索条件，与应用列表共用全局设置。 */
    private val optionsFlow = combine(
        appSettingsState.uiState,
        appSettingsState.whiteListState,
        queryFlow,
    ) { settings, whiteList, searchQuery -> Triple(settings, whiteList, searchQuery) }

    init {
        // 首次加载完成后不再回到加载态，分页容器回收标签页后返回不会重复加载
        listStateHolder.bind(
            combine(_uiState, _loaded) { state, loaded ->
                loaded to state.sections.isNotEmpty()
            },
        )
        observeContent()
    }

    /**
     * 观察订阅正文与用户配置，合成页面状态。
     *
     * @author Joker.X
     */
    private fun observeContent() {
        viewModelScope.launch {
            combine(
                subscriptionRepository.observeSubsEntries(),
                configFlow,
                AppInfoRepository.appInfoMapFlow,
                optionsFlow,
                logRepository.observeRecentAppVisits(),
            ) { entries, configs, appInfoMap, options, recentVisits ->
                val current = entries.firstOrNull { it.subsItem.id == subscriptionId }?.subscription
                subscription.value = current
                val (settings, whiteList, searchQuery) = options
                val state = buildState(
                    subscription = current,
                    appGroupConfigs = configs.first,
                    globalGroupConfigs = configs.second,
                    categoryConfigs = configs.third,
                    appInfoMap = appInfoMap,
                )
                applyOptions(
                    state = state,
                    sort = AppSortOption.of(settings.appSortOption),
                    groupFlags = settings.appGroupFlags,
                    whiteListOnly = settings.showWhiteListOnly,
                    whiteList = whiteList,
                    query = searchQuery,
                    recentVisits = recentVisits,
                )
            }.collect {
                _uiState.value = it
                _loaded.value = true
            }
        }
    }

    /**
     * 根据进入方式构建页面状态。
     *
     * @param subscription 订阅数据
     * @param appGroupConfigs 应用规则组用户配置
     * @param globalGroupConfigs 全局规则组用户配置
     * @param categoryConfigs 类别用户配置
     * @param appInfoMap 应用信息
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        subscription: RawSubscription?,
        appGroupConfigs: Map<Pair<String, Int>, Boolean?>,
        globalGroupConfigs: Map<Int, Boolean?>,
        categoryConfigs: Map<Int, Boolean?>,
        appInfoMap: Map<String, com.joker.defthand.core.model.entity.AppInfo>,
    ): RuleGroupsUiState {
        if (subscription == null) return RuleGroupsUiState()
        val appNameOf: (String) -> String = { id -> appInfoMap[id]?.name ?: id }
        return when {
            appId != null -> {
                val groups = subscription.getAppGroups(appId)
                RuleGroupsUiState(
                    title = appNameOf(appId),
                    subtitle = subscription.name,
                    sections = listOf(
                        RuleGroupSection(
                            appId = appId,
                            title = appNameOf(appId),
                            rows = groups.map { group ->
                                appGroupRow(
                                    appId = appId,
                                    group = group,
                                    subscription = subscription,
                                    categoryConfigs = categoryConfigs,
                                    appGroupConfigs = appGroupConfigs,
                                )
                            },
                        ),
                    ),
                )
            }

            categoryKey != null -> {
                val category = subscription.getSafeCategory(categoryKey)
                RuleGroupsUiState(
                    title = category.name,
                    subtitle = subscription.name,
                    sections = subscription.getCategoryApps(categoryKey).map { app ->
                        RuleGroupSection(
                            appId = app.id,
                            title = appNameOf(app.id),
                            rows = app.groups.map { group ->
                                appGroupRow(
                                    appId = app.id,
                                    group = group,
                                    subscription = subscription,
                                    categoryConfigs = categoryConfigs,
                                    appGroupConfigs = appGroupConfigs,
                                )
                            },
                        )
                    },
                )
            }

            else -> RuleGroupsUiState(
                title = subscription.name,
                subtitle = null,
                sections = listOf(
                    RuleGroupSection(
                        appId = null,
                        title = "",
                        rows = subscription.globalGroups.map { group ->
                            RuleGroupRow(
                                appId = null,
                                groupKey = group.key,
                                name = group.name,
                                desc = group.desc,
                                ruleCount = group.rules.size,
                                checked = RuleGroupPolicy.getGlobalGroupSwitchChecked(
                                    group = group,
                                    configEnable = globalGroupConfigs[group.key],
                                ),
                                global = true,
                            )
                        },
                    ),
                ),
            )
        }
    }

    /**
     * 构建单个应用规则组的行数据。
     *
     * @param appId 应用包名
     * @param group 规则组定义
     * @param subscription 订阅数据
     * @param categoryConfigs 类别用户配置
     * @param appGroupConfigs 规则组用户配置
     * @return 行数据
     * @author Joker.X
     */
    private fun appGroupRow(
        appId: String,
        group: RawSubscription.RawAppGroup,
        subscription: RawSubscription,
        categoryConfigs: Map<Int, Boolean?>,
        appGroupConfigs: Map<Pair<String, Int>, Boolean?>,
    ): RuleGroupRow {
        val category = subscription.getCategory(group.name)
        return RuleGroupRow(
            appId = appId,
            groupKey = group.key,
            name = group.name,
            desc = group.desc,
            ruleCount = group.rules.size,
            checked = RuleGroupPolicy.getGroupEnabled(
                group = group,
                configEnable = appGroupConfigs[appId to group.key],
                category = category,
                categoryConfigEnable = category?.let { categoryConfigs[it.key] },
            ),
            global = false,
        )
    }

    /**
     * 更新排序字段。
     *
     * @param sort 排序字段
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

    /**
     * 按排序与搜索条件处理分组结果。
     *
     * 排序选项与 gkd 一致：默认顺序、按最近触发、按规则名称。
     * 只保留仍有匹配规则组的分组，避免搜索后出现空分组标题。
     *
     * @param state 原始页面状态
     * @param sort 排序字段
     * @param query 搜索关键词
     * @param triggered 各规则组的最近触发时间，键为「订阅|应用|规则组」
     * @return 处理后的页面状态
     * @author Joker.X
     */
    private fun applyOptions(
        state: RuleGroupsUiState,
        sort: AppSortOption,
        groupFlags: Int,
        whiteListOnly: Boolean,
        whiteList: Set<String>,
        query: String,
        recentVisits: Map<String, Long>,
    ): RuleGroupsUiState {
        val sections = state.sections
            // 全局规则组不属于任何应用，始终保留
            .filter { section ->
                val appId = section.appId ?: return@filter true
                val info = AppInfoRepository.appInfoMapFlow.value[appId]
                val option = when {
                    info == null -> AppGroupOption.UninstalledApp
                    info.isSystem -> AppGroupOption.SystemApp
                    else -> AppGroupOption.UserApp
                }
                option.include(groupFlags) && (!whiteListOnly || whiteList.contains(appId))
            }
            .mapNotNull { section ->
                val filtered = section.rows
                    .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
                if (filtered.isEmpty()) null else section.copy(rows = filtered)
            }
            .let { list ->
                when (sort) {
                    AppSortOption.ByAppName -> list.sortedBy { it.title }
                    AppSortOption.ByUsedTime -> list.sortedByDescending { section ->
                        recentVisits[section.appId.orEmpty()] ?: 0L
                    }
                    AppSortOption.ByActionTime -> list.sortedByDescending { section ->
                        recentVisits[section.appId.orEmpty()] ?: 0L
                    }
                }
            }
        return state.copy(sections = sections, sort = sort)
    }

    /**
     * 切换规则组启用状态。
     *
     * @param row 目标规则组
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleGroup(row: RuleGroupRow, enable: Boolean) {
        viewModelScope.launch {
            if (row.global) {
                configRepository.setGlobalGroupEnabled(subscriptionId, row.groupKey, enable)
            } else {
                val targetAppId = row.appId ?: return@launch
                configRepository.setAppGroupEnabled(
                    subscriptionId = subscriptionId,
                    appId = targetAppId,
                    groupKey = row.groupKey,
                    enable = enable,
                )
            }
        }
    }

    /**
     * 打开规则组详情页面。
     *
     * 应用规则组与全局规则组共用详情页：详情页按 [RuleGroupRow.global] 解析归属，
     * 全局规则组的启用状态读取全局规则组配置。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onOpenGroupDetail(row: RuleGroupRow) {
        RuleNavigator.toRuleGroupDetail(
            subscriptionId = subscriptionId,
            groupKey = row.groupKey,
            appId = row.appId,
            global = row.global,
        )
    }

    /**
     * 重新加载列表依赖的应用信息。
     *
     * 分组与白名单筛选按已安装应用判定，重新拉取应用信息后筛选结果随状态流刷新。
     *
     * @author Joker.X
     */
    fun onRetry() {
        AppInfoRepository.requestRefresh()
    }

    /**
     * Assisted Factory
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel 实例
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: RuleRoutes.RuleGroups): RuleGroupsViewModel
    }
}
