package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.base.state.DbListStateHolder
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.feature.rule.api.model.RuleRow
import com.joker.defthand.feature.rule.impl.state.RuleGroupDetailUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch



/**
 * 规则组详情页面 ViewModel
 *
 * 展示规则组的归属、启用状态与全部规则。规则组的启用状态决定其下所有规则是否参与匹配，
 * 单条规则不单独开关，与 gkd 保持一致。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @param configRepository 规则组用户配置仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleGroupDetailViewModel.Factory::class)
class RuleGroupDetailViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleGroupDetail,
    private val subscriptionRepository: SubscriptionRepository,
    private val configRepository: RuleConfigRepository,
) : BaseViewModel() {

    /** 订阅 ID。 */
    val subscriptionId: Long = navKey.subscriptionId

    /** 规则组键。 */
    private val groupKey: Int = navKey.groupKey

    /** 规则组归属是否为全局规则组；为空表示按「先应用、再全局」回退解析。 */
    private val knownGlobal: Boolean? = navKey.global

    /** 规则组所属应用包名；为空表示全局规则组或未知归属。 */
    private val knownAppId: String? = navKey.appId

    /** 解析得到的应用规则组归属包名，为空表示该规则组为全局规则组。 */
    private var resolvedAppId: String? = null

    /** 页面状态可变状态源。 */
    private val _uiState = MutableStateFlow(RuleGroupDetailUiState())

    /** 页面状态。 */
    val uiState: StateFlow<RuleGroupDetailUiState> = _uiState.asStateFlow()

    /** 订阅正文是否已完成首次合成，未完成前页面保持加载态。 */
    private val _loaded = MutableStateFlow(false)

    /** 列表缺省状态时序，与 ViewModel 同生命周期，返回页面不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /**
     * 页面缺省状态。
     *
     * 订阅正文未就绪时为加载态；就绪但订阅内不存在该规则组时为空数据，
     * 避免未加载完成时直接渲染出「规则 0 条」的误导页面。
     */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    init {
        listStateHolder.bind(
            combine(_uiState, _loaded) { state, loaded ->
                loaded to (state.title.isNotEmpty() || state.rules.isNotEmpty())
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
                configRepository.observeAppGroupConfigs(subscriptionId),
                configRepository.observeGlobalGroupConfigs(subscriptionId),
                configRepository.observeCategoryConfigs(subscriptionId),
                AppInfoRepository.appInfoMapFlow,
            ) { entries, appGroupConfigs, globalGroupConfigs, categoryConfigs, appInfoMap ->
                val subscription = entries.firstOrNull { it.subsItem.id == subscriptionId }?.subscription
                buildState(
                    subscription = subscription,
                    appGroupConfigs = appGroupConfigs,
                    globalGroupConfigs = globalGroupConfigs,
                    categoryConfigs = categoryConfigs,
                    appInfoName = { id -> appInfoMap[id]?.name ?: id },
                )
            }.collect {
                _uiState.value = it
                _loaded.value = true
            }
        }
    }

    /**
     * 构建页面状态。
     *
     * @param subscription 订阅数据
     * @param appGroupConfigs 应用规则组用户配置
     * @param globalGroupConfigs 全局规则组用户配置
     * @param categoryConfigs 类别用户配置
     * @param appInfoName 应用名解析函数
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        subscription: RawSubscription?,
        appGroupConfigs: Map<Pair<String, Int>, Boolean?>,
        globalGroupConfigs: Map<Int, Boolean?>,
        categoryConfigs: Map<Int, Boolean?>,
        appInfoName: (String) -> String,
    ): RuleGroupDetailUiState {
        if (subscription == null) return RuleGroupDetailUiState()

        // 应用规则组的键只在所属应用内唯一，跨应用可重名；已知归属时必须按 (appId, groupKey) 精确查找
        resolvedAppId = null
        if (knownGlobal != true) {
            val candidates = knownAppId
                ?.let { id -> subscription.apps.filter { it.id == id } }
                ?: subscription.apps
            candidates.forEach { app ->
                val group = app.groups.find { it.key == groupKey }
                if (group != null) {
                    resolvedAppId = app.id
                    val category = subscription.getCategory(group.name)
                    return RuleGroupDetailUiState(
                        title = group.name,
                        desc = group.desc,
                        owner = appInfoName(app.id),
                        checked = RuleGroupPolicy.getGroupEnabled(
                            group = group,
                            configEnable = appGroupConfigs[app.id to groupKey],
                            category = category,
                            categoryConfigEnable = category?.let { categoryConfigs[it.key] },
                        ),
                        rules = appRules(group),
                    )
                }
            }
        }
        if (knownGlobal == false || knownAppId != null) return RuleGroupDetailUiState()
        subscription.globalGroups.find { it.key == groupKey }?.let { group ->
            return RuleGroupDetailUiState(
                title = group.name,
                desc = group.desc,
                owner = "全局",
                checked = RuleGroupPolicy.getGlobalGroupSwitchChecked(
                    group = group,
                    configEnable = globalGroupConfigs[groupKey],
                ),
                rules = group.rules.map { rule ->
                    RuleRow(
                        name = rule.name ?: "规则 ${rule.key ?: "-"}",
                        action = rule.action,
                        selectors = rule.getAllSelectorStrings(),
                    )
                },
            )
        }
        return RuleGroupDetailUiState()
    }

    /**
     * 将应用规则转换为展示行。
     *
     * @param group 应用规则组
     * @return 规则行列表
     * @author Joker.X
     */
    private fun appRules(group: RawSubscription.RawAppGroup): List<RuleRow> =
        group.rules.map { rule ->
            RuleRow(
                name = rule.name ?: "规则 ${rule.key ?: "-"}",
                action = rule.action,
                selectors = rule.getAllSelectorStrings(),
            )
        }

    /**
     * 打开规则组排除配置页面。
     *
     * @author Joker.X
     */
    fun onOpenExclude() {
        RuleNavigator.toRuleGroupExclude(
            subscriptionId = navKey.subscriptionId,
            groupKey = navKey.groupKey,
            appId = resolvedAppId,
        )
    }

    /**
     * 切换规则组启用状态。
     *
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleGroup(enable: Boolean) {
        val appId = resolvedAppId
        viewModelScope.launch {
            if (appId != null) {
                configRepository.setAppGroupEnabled(subscriptionId, appId, groupKey, enable)
            } else {
                configRepository.setGlobalGroupEnabled(subscriptionId, groupKey, enable)
            }
        }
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
        fun create(navKey: RuleRoutes.RuleGroupDetail): RuleGroupDetailViewModel
    }
}
