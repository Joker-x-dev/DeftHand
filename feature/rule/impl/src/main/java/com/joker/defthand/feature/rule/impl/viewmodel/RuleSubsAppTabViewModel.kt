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
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.feature.rule.impl.runtime.domain.applyAppListOptions
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.feature.rule.impl.state.RuleSubsAppTabUiState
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
 * 订阅应用规则标签页 ViewModel
 *
 * 读取订阅中的应用与用户配置，并按全局应用列表设置中的排序、分组与白名单筛选组织展示数据，
 * 与应用列表页保持完全一致。应用开关是单个应用的总开关，关闭后该应用下的全部规则组都不会参与匹配。
 *
 * @param subscriptionId 订阅 ID
 * @param subscriptionRepository 订阅仓库
 * @param configRepository 规则组用户配置仓库
 * @param logRepository 规则记录仓库，提供应用最近使用与最近触发时间
 * @param appSettingsState 应用设置状态，提供排序、分组与白名单筛选
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleSubsAppTabViewModel.Factory::class)
class RuleSubsAppTabViewModel @AssistedInject constructor(
    @Assisted private val subscriptionId: Long?,
    private val subscriptionRepository: SubscriptionRepository,
    private val configRepository: RuleConfigRepository,
    private val logRepository: RuleLogRepository,
    private val appSettingsState: AppSettingsState,
) : BaseViewModel() {

    /** 当前订阅可变状态源，加载完成前为空。 */
    private val subscriptionFlow = MutableStateFlow<RawSubscription?>(null)

    private val _isLoaded = MutableStateFlow(false)

    /** 订阅数据是否已加载完成，用于区分加载中与空数据。 */
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    /** 应用启用配置可变状态源。 */
    private val appConfigsFlow = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    /** 当前排序方式。 */
    val sortOption: StateFlow<AppSortOption> = appSettingsState.uiState
        .map { AppSortOption.of(it.appSortOption) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSortOption.ByAppName)

    /** 当前分组标记。 */
    val groupFlags: StateFlow<Int> = appSettingsState.uiState
        .map { it.appGroupFlags }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppGroupOption.SystemApp.flag)

    /** 是否仅展示白名单应用。 */
    val showWhiteListOnly: StateFlow<Boolean> = appSettingsState.uiState
        .map { it.showWhiteListOnly }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 最近使用与最近触发时间，合并为一个 Flow 以控制 combine 数量。 */
    private val recentFlow = combine(
        logRepository.observeRecentAppVisits(),
        logRepository.observeRecentTriggered(),
    ) { visits, triggered -> visits to triggered }

    /** 排序、分组与白名单筛选条件，来自全局应用列表设置。 */
    private val filterFlow = combine(
        appSettingsState.uiState,
        appSettingsState.whiteListState,
    ) { settings, whiteList -> settings to whiteList }

    /** 页面状态。 */
    val uiState: StateFlow<RuleSubsAppTabUiState> = combine(
        subscriptionFlow,
        appConfigsFlow,
        AppInfoRepository.appInfoMapFlow,
        recentFlow,
        filterFlow,
    ) { subscription, appConfigs, appInfoMap, recent, filters ->
        val (recentVisits, recentTriggered) = recent
        val (settings, whiteList) = filters
        val sort = AppSortOption.of(settings.appSortOption)

        val rows = subscription?.apps.orEmpty()
            .map { app ->
                val info = appInfoMap[app.id]
                RuleAppRow(
                    appId = app.id,
                    name = app.name ?: info?.name ?: app.id,
                    totalGroups = app.groups.size,
                    enabledGroups = app.groups.size,
                    checked = RuleGroupPolicy.getAppSwitchChecked(appConfigs[app.id]),
                    isSystem = info?.isSystem == true,
                    installed = info != null,
                    mtime = info?.mtime ?: 0L,
                )
            }
            .let { list ->
                applyAppListOptions(
                    rows = list,
                    groupFlags = settings.appGroupFlags,
                    whiteListOnly = settings.showWhiteListOnly,
                    whiteList = whiteList,
                    query = "",
                    sort = sort,
                    recentVisits = recentVisits,
                    recentTriggered = recentTriggered,
                )
            }

        RuleSubsAppTabUiState(rows = rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleSubsAppTabUiState())

    /** 列表缺省状态时序，与 ViewModel 同生命周期，返回页面不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /** 列表缺省状态：首次加载保证最短加载时长，之后按是否有可见应用切换成功或空数据。 */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    init {
        listStateHolder.bind(
            combine(_isLoaded, uiState) { loaded, state -> loaded to state.rows.isNotEmpty() },
        )
        loadSubscription()
        observeConfigs()
    }

    /** 读取订阅数据。 */
    private fun loadSubscription() {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            // 订阅正文以 Flow 读取，编辑或更新订阅后应用行自动跟随
            subscriptionRepository.observeSubsEntries().collect { entries ->
                subscriptionFlow.value = entries.firstOrNull { it.subsItem.id == id }?.subscription
                // 首次发射即视为已加载，正文读取失败时进入空态而不是永久停留加载中
                _isLoaded.value = true
            }
        }
    }

    /** 观察用户配置变化。 */
    private fun observeConfigs() {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            configRepository.observeAppConfigs(id).collect { configs ->
                appConfigsFlow.value = configs
            }
        }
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

    /**
     * 切换是否仅展示白名单应用。
     *
     * @author Joker.X
     */
    fun onToggleWhiteList() {
        appSettingsState.updateShowWhiteListOnly(!showWhiteListOnly.value)
    }

    /**
     * 切换应用启用状态。
     *
     * @param appId 应用包名
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleApp(appId: String, enable: Boolean) {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            configRepository.setAppEnabled(id, appId, enable)
        }
    }

    /**
     * 打开该应用的规则组列表。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onOpenApp(appId: String) {
        val id = subscriptionId ?: return
        RuleNavigator.toRuleGroups(subscriptionId = id, appId = appId)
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
         * @param subscriptionId 订阅 ID
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(subscriptionId: Long?): RuleSubsAppTabViewModel
    }
}
