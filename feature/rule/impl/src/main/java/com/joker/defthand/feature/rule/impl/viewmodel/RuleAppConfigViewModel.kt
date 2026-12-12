package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.base.state.DbListStateHolder
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleSortOption
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.feature.rule.api.model.launcherAppId
import com.joker.defthand.feature.rule.api.model.ExcludeData
import com.joker.defthand.feature.rule.api.model.RuleSubsEntry
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.model.RuleGroupRow
import com.joker.defthand.feature.rule.api.model.RuleGroupSection
import com.joker.defthand.feature.rule.impl.state.RuleAppConfigUiState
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
import kotlinx.serialization.json.Json
import li.songe.json5.Json5
import li.songe.json5.Json5EncoderConfig
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用规则组配置页面 ViewModel
 *
 * 与 gkd 的应用配置页一致：按订阅分节列出该应用的规则组与适用于该应用的全局规则组，
 * 每个规则组独立开关，开关直接写入所属订阅的用户配置；排序与「显示未启用」筛选共用
 * 应用设置，受白名单或局部关闭限制时在顶部提供一键移除入口。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @param configRepository 规则组用户配置仓库
 * @param logRepository 规则记录仓库，提供各规则组的最近触发时间
 * @param appSettingsState 应用设置状态，提供排序、筛选与白名单
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleAppConfigViewModel.Factory::class)
class RuleAppConfigViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleAppConfig,
    private val subscriptionRepository: SubscriptionRepository,
    private val configRepository: RuleConfigRepository,
    private val logRepository: RuleLogRepository,
    private val appSettingsState: AppSettingsState,
) : BaseViewModel() {

    /** 目标应用包名。 */
    private val appId: String = navKey.appId

    /**
     * 需要在页面打开时定位高亮的规则组。
     *
     * 三元组为「订阅 ID、规则组键、是否全局规则组」，为空表示不定位。
     */
    val focus: Triple<Long, Int, Boolean>? = navKey.focusSubsId?.let { subsId ->
        navKey.focusGroupKey?.let { groupKey -> Triple(subsId, groupKey, navKey.focusGlobal) }
    }

    /** 应用规则组定义索引，键为「订阅 ID to 规则组键」，用于批量复制导出。 */
    private var appGroupIndex: Map<Pair<Long, Int>, RawSubscription.RawAppGroup> = emptyMap()

    /** 应用显示名称，用于批量复制导出。 */
    private var appName: String = navKey.appId

    /** 含该应用规则组的订阅集合，用于分节标题跳转到对应订阅。 */
    private var subsWithAppGroups: Set<Long> = emptySet()

    /** 页面状态可变状态源。 */
    private val _uiState = MutableStateFlow(RuleAppConfigUiState(appId = appId))

    /** 页面状态。 */
    val uiState: StateFlow<RuleAppConfigUiState> = _uiState.asStateFlow()

    /** 订阅正文是否已完成首次合成，未完成前页面保持加载态。 */
    private val _loaded = MutableStateFlow(false)

    /** 列表缺省状态时序，与 ViewModel 同生命周期，界面反复订阅不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /** 列表缺省状态：首次加载保证最短加载时长，之后按是否有可见规则组切换成功或空数据。 */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    /** 当前排序方式。 */
    val sortOption: StateFlow<RuleSortOption> = appSettingsState.uiState
        .map { RuleSortOption.of(it.appRuleSort) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleSortOption.ByDefault)

    /** 是否显示未启用的规则组。 */
    val showDisabledRule: StateFlow<Boolean> = appSettingsState.uiState
        .map { it.showDisabledRule }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 该应用是否已加入应用白名单。 */
    val whitelisted: StateFlow<Boolean> = appSettingsState.whiteListState
        .map { appId in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * 该应用是否被局部关闭禁用规则。
     *
     * 仅在开启「屏蔽无障碍列表」且未跟随白名单时生效，与 gkd 判定一致。
     */
    val partialDisabled: StateFlow<Boolean> = combine(
        RuleSettingsState.storeFlow,
        RuleSettingsState.blockA11yAppListFlow,
    ) { store, blockList ->
        store.enableBlockA11yAppList && !store.blockA11yAppListFollowMatch && appId in blockList
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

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
     * 观察订阅、用户配置与规则记录，合成页面状态。
     *
     * @author Joker.X
     */
    private fun observeContent() {
        viewModelScope.launch {
            combine(
                combine(
                    subscriptionRepository.observeSubsEntries(),
                    configRepository.observeAllAppConfigs(),
                    combine(
                        configRepository.observeAllAppGroupConfigs(),
                        configRepository.observeAllGlobalGroupConfigs(),
                        configRepository.observeAllGlobalGroupExcludes(),
                        configRepository.observeAllCategoryConfigs(),
                    ) { appGroupConfigs, globalGroupConfigs, globalGroupExcludes, categoryConfigs ->
                        RuleGroupConfigs(
                            appGroupConfigs = appGroupConfigs,
                            globalGroupConfigs = globalGroupConfigs,
                            globalGroupExcludes = globalGroupExcludes,
                            categoryConfigs = categoryConfigs,
                        )
                    },
                ) { entries, appConfigs, configs ->
                    RuleConfigBundle(
                        entries = entries,
                        appConfigs = appConfigs,
                        appGroupConfigs = configs.appGroupConfigs,
                        globalGroupConfigs = configs.globalGroupConfigs,
                        globalGroupExcludes = configs.globalGroupExcludes,
                        categoryConfigs = configs.categoryConfigs,
                    )
                },
                combine(
                    AppInfoRepository.appInfoMapFlow,
                    logRepository.observeRecentGroupTriggered(),
                ) { appInfoMap, recentTriggered ->
                    // 系统应用集合用于判定全局规则组是否适用于该系统应用
                    RuleEnvironment(
                        appName = appInfoMap[appId]?.name ?: appId,
                        systemAppIds = appInfoMap.values.filter { it.isSystem }.mapTo(hashSetOf()) { it.id },
                        recentTriggered = recentTriggered,
                    )
                },
                combine(
                    appSettingsState.uiState,
                    appSettingsState.whiteListState,
                ) { settings, _ ->
                    RuleSortOption.of(settings.appRuleSort) to settings.showDisabledRule
                },
            ) { bundle, env, options ->
                val (sort, showDisabled) = options
                buildState(
                    bundle = bundle,
                    appName = env.appName,
                    systemAppIds = env.systemAppIds,
                    recentTriggered = env.recentTriggered,
                    sort = sort,
                    showDisabled = showDisabled,
                )
            }.collect {
                _uiState.value = it
                _loaded.value = true
            }
        }
    }

    /** 跨订阅用户配置的合并载体，避免单次 combine 超过五个 Flow。 */
    private data class RuleGroupConfigs(
        val appGroupConfigs: Map<Triple<Long, String, Int>, Boolean?>,
        val globalGroupConfigs: Map<Pair<Long, Int>, Boolean?>,
        val globalGroupExcludes: Map<Pair<Long, Int>, String>,
        val categoryConfigs: Map<Pair<Long, Int>, Boolean?>,
    )

    /** 应用与规则记录环境。 */
    private data class RuleEnvironment(
        val appName: String,
        val systemAppIds: Set<String>,
        val recentTriggered: Map<String, Long>,
    )

    /** 订阅与用户配置的合并载体，避免单次 combine 超过五个 Flow。 */
    private data class RuleConfigBundle(
        val entries: List<RuleSubsEntry>,
        val appConfigs: Map<Pair<Long, String>, Boolean>,
        val appGroupConfigs: Map<Triple<Long, String, Int>, Boolean?>,
        val globalGroupConfigs: Map<Pair<Long, Int>, Boolean?>,
        val globalGroupExcludes: Map<Pair<Long, Int>, String>,
        val categoryConfigs: Map<Pair<Long, Int>, Boolean?>,
    )

    /**
     * 构建页面状态。
     *
     * 与 gkd 一致：只取启用且含规则的订阅，按订阅顺序分节；应用级开关关闭时该订阅下
     * 不展示该应用的规则组，但全局规则组仍按应用维度单独展示；未启用的规则组默认隐藏。
     *
     * @param bundle 订阅与用户配置
     * @param appName 应用显示名称
     * @param systemAppIds 系统应用包名集合
     * @param recentTriggered 各规则组最近触发时间，键为「订阅|应用|规则组」
     * @param sort 排序方式
     * @param showDisabled 是否显示未启用的规则组
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        bundle: RuleConfigBundle,
        appName: String,
        systemAppIds: Set<String>,
        recentTriggered: Map<String, Long>,
        sort: RuleSortOption,
        showDisabled: Boolean,
    ): RuleAppConfigUiState {
        this.appName = appName
        val groupIndex = LinkedHashMap<Pair<Long, Int>, RawSubscription.RawAppGroup>()
        val subsWithAppGroups = mutableSetOf<Long>()
        val usedEntries = bundle.entries
            .filter { it.subsItem.enable && it.subscription?.hasRule == true }
            .sortedBy { it.subsItem.order }
        val sections = usedEntries.mapNotNull { entry ->
            val subscription = entry.subscription ?: return@mapNotNull null
            val subsId = entry.subsItem.id
            val appEnabled = bundle.appConfigs[subsId to appId] != false
            val rows = buildList {
                subscription.globalGroups.forEach { group ->
                    // 应用页内全局规则组的开关是按应用覆盖，写入排除配置而非规则组总开关
                    val control = RuleGroupPolicy.controlState(
                        subscription = subscription,
                        group = group,
                        appId = appId,
                        configEnable = null,
                        subscriptionEnabled = entry.subsItem.enable,
                        launcherAppId = launcherAppId,
                        systemAppIds = systemAppIds,
                        excludeData = ExcludeData.parse(bundle.globalGroupExcludes[subsId to group.key]),
                    )
                    add(
                        RuleGroupRow(
                            subscriptionId = subsId,
                            appId = appId,
                            groupKey = group.key,
                            name = group.name,
                            desc = group.desc,
                            ruleCount = group.rules.size,
                            checked = control.configuredEnabled,
                            global = true,
                            canEnable = control.canEnable,
                            restriction = control.restriction,
                            customSetting = control.hasCustomSetting,
                        ),
                    )
                }
                if (appEnabled) {
                    if (subscription.getAppGroups(appId).isNotEmpty()) subsWithAppGroups.add(subsId)
                    subscription.getAppGroups(appId).forEach { group ->
                        groupIndex[subsId to group.key] = group
                        val category = subscription.getCategory(group.name)
                        val config = bundle.appGroupConfigs[Triple(subsId, appId, group.key)]
                        val control = RuleGroupPolicy.controlState(
                            subscription = subscription,
                            group = group,
                            appId = appId,
                            configEnable = config,
                            category = category,
                            categoryConfigEnable = category?.let { bundle.categoryConfigs[subsId to it.key] },
                            subscriptionEnabled = entry.subsItem.enable,
                            appEnabled = appEnabled,
                        )
                        add(
                            RuleGroupRow(
                                subscriptionId = subsId,
                                appId = appId,
                                groupKey = group.key,
                                name = group.name,
                                desc = group.desc,
                                ruleCount = group.rules.size,
                                checked = control.configuredEnabled,
                                global = false,
                                canEnable = control.canEnable,
                                restriction = control.restriction,
                                customSetting = control.hasCustomSetting,
                            ),
                        )
                    }
                }
            }
                // 默认只展示已启用的规则组，与 gkd 的「显示未启用」筛选一致
                .filter { showDisabled || it.checked }
                .let { filtered -> sortRows(filtered, sort, recentTriggered) }
            // 该订阅没有可见规则组时不生成空分节
            if (rows.isEmpty()) {
                null
            } else {
                RuleGroupSection(
                    subscriptionId = subsId,
                    appId = appId,
                    title = subscription.name,
                    rows = rows,
                )
            }
        }
        this.appGroupIndex = groupIndex
        this.subsWithAppGroups = subsWithAppGroups
        return RuleAppConfigUiState(appId = appId, title = appName, sections = sections)
    }

    /**
     * 批量设置所选规则组的启用状态。
     *
     * 全局规则组只调整该应用的开关，应用规则组写入所属订阅；与 gkd 的批量设置一致。
     *
     * @param rows 所选规则组
     * @param enable 是否启用，null 表示跟随订阅默认值
     * @author Joker.X
     */
    fun onBatchApply(rows: List<RuleGroupRow>, enable: Boolean?) {
        if (rows.isEmpty()) return
        viewModelScope.launch {
            rows.forEach { row ->
                if (row.global) {
                    configRepository.setGlobalGroupAppOverride(
                        subscriptionId = row.subscriptionId,
                        groupKey = row.groupKey,
                        appId = appId,
                        enable = enable,
                    )
                } else {
                    configRepository.setAppGroupEnabled(row.subscriptionId, appId, row.groupKey, enable)
                }
            }
        }
    }

    /**
     * 生成所选规则组的 JSON5 文本，用于复制到剪贴板。
     *
     * 与 gkd 一致：只导出应用规则组，全局规则组不可复制到应用规则组。
     *
     * @param rows 所选规则组
     * @return JSON5 文本，没有可导出的应用规则组时为 null
     * @author Joker.X
     */
    fun buildSelectedGroupsText(rows: List<RuleGroupRow>): String? {
        val groups = rows
            .filterNot { it.global }
            .mapNotNull { appGroupIndex[it.subscriptionId to it.groupKey] }
        if (groups.isEmpty()) return null
        val element = copyJson.encodeToJsonElement(
            RawSubscription.RawApp.serializer(),
            RawSubscription.RawApp(id = appId, name = appName, groups = groups),
        )
        return Json5.encodeToString(element, copyJson5Config)
    }

    /**
     * 按排序方式排列规则组。
     *
     * 默认顺序保持订阅内原始顺序；按名称升序；按最近触发时间倒序，未触发过的排在最后。
     *
     * @param rows 规则组行
     * @param sort 排序方式
     * @param recentTriggered 各规则组最近触发时间
     * @return 排序后的行
     * @author Joker.X
     */
    private fun sortRows(
        rows: List<RuleGroupRow>,
        sort: RuleSortOption,
        recentTriggered: Map<String, Long>,
    ): List<RuleGroupRow> = when (sort) {
        RuleSortOption.ByDefault -> rows
        RuleSortOption.ByRuleName -> rows.sortedBy { it.name }
        RuleSortOption.ByActionTime -> rows.sortedByDescending { row ->
            recentTriggered["${row.subscriptionId}|${row.appId}|${row.groupKey}"] ?: 0L
        }
    }

    /**
     * 更新排序方式。
     *
     * @param option 排序方式
     * @author Joker.X
     */
    fun onSortChange(option: RuleSortOption) {
        appSettingsState.updateAppRuleSort(option.value)
    }

    /** 切换是否显示未启用的规则组。 */
    fun onToggleShowDisabledRule() {
        appSettingsState.updateShowDisabledRule(!showDisabledRule.value)
    }

    /** 将该应用移出应用白名单。 */
    fun onRemoveFromWhiteList() {
        appSettingsState.updateWhiteListPackages(appSettingsState.whiteListState.value - appId)
    }

    /** 取消该应用的局部关闭。 */
    fun onRemovePartialDisable() {
        RuleSettingsState.toggleBlockA11yApp(appId)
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
                // 应用页内全局规则组只调整该应用的开关，保留规则组总开关
                configRepository.setGlobalGroupAppOverride(
                    subscriptionId = row.subscriptionId,
                    groupKey = row.groupKey,
                    appId = appId,
                    enable = enable,
                )
            } else {
                configRepository.setAppGroupEnabled(
                    subscriptionId = row.subscriptionId,
                    appId = appId,
                    groupKey = row.groupKey,
                    enable = enable,
                )
            }
        }
    }

    /**
     * 打开分节所属订阅的规则组列表。
     *
     * 该订阅含此应用规则组时定位到应用维度，否则定位到全局规则组，与 gkd 的分节标题行为一致。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onOpenSubscription(subscriptionId: Long) {
        if (subscriptionId in subsWithAppGroups) {
            RuleNavigator.toRuleGroups(subscriptionId = subscriptionId, appId = appId)
        } else {
            RuleNavigator.toRuleGroups(subscriptionId = subscriptionId)
        }
    }

    /**
     * 打开规则组详情页面。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onOpenGroupDetail(row: RuleGroupRow) {
        if (row.global) {
            // 全局规则组详情页尚未实现，保留入口避免导航静默
            AppSnackbar.show(RuleRes.string.rule_groups_global_not_ready)
            return
        }
        RuleNavigator.toRuleGroupDetail(
            subscriptionId = row.subscriptionId,
            groupKey = row.groupKey,
            appId = if (row.global) null else appId,
            global = row.global,
        )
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
        fun create(navKey: RuleRoutes.RuleAppConfig): RuleAppConfigViewModel
    }

    companion object {
        /** 复制导出使用的 JSON 配置，忽略默认值与空值字段。 */
        private val copyJson = Json {
            encodeDefaults = false
            explicitNulls = false
        }

        /** 复制导出使用的 JSON5 编码配置，与 gkd 一致。 */
        private val copyJson5Config = Json5EncoderConfig(indent = "  ", trailingComma = true)
    }
}
