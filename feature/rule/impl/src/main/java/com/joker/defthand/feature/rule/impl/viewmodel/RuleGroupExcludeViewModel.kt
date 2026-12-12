package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.ExcludeData
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.ui.component.state.TriState
import com.joker.defthand.core.ui.component.state.next
import com.joker.defthand.feature.rule.api.model.RuleExcludeAppRow
import com.joker.defthand.feature.rule.api.model.RuleExcludePageRow
import com.joker.defthand.feature.rule.impl.state.RuleGroupExcludeUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch




/**
 * 规则组排除配置页面 ViewModel
 *
 * 维护规则组的排除配置：应用维度使用三态开关（默认 / 强制启用 / 排除），页面维度按
 * 规则组声明的界面清单逐个开关。全局规则组规则可作用于任意应用，无法枚举界面，
 * 因此只提供应用维度的排除。
 *
 * @param subscriptionRepository 订阅仓库
 * @param configRepository 规则配置仓库
 * @param navKey 导航参数
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleGroupExcludeViewModel.Factory::class)
class RuleGroupExcludeViewModel @AssistedInject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val configRepository: RuleConfigRepository,
    @Assisted private val navKey: RuleRoutes.RuleGroupExclude,
) : BaseViewModel() {

    /** 最近一次组合出的排除配置，用于在三态切换时基于当前值计算下一个状态。 */
    private var currentExclude: ExcludeData = ExcludeData.parse(null)

    /** 规则组所属应用包名，全局规则组为 null；由规则组键在订阅内唯一解析得出。 */
    private var resolvedAppId: String? = null

    /** 搜索关键词可变状态源。 */
    private val queryFlow = MutableStateFlow("")

    /** 搜索关键词，仅用于过滤全局规则组的应用列表。 */
    val query: StateFlow<String> = queryFlow.asStateFlow()

    /** 页面状态。 */
    val uiState: StateFlow<RuleGroupExcludeUiState> = combine(
        subscriptionRepository.observeSubsEntries(),
        excludeTextFlow(),
        AppInfoRepository.appInfoMapFlow,
        queryFlow,
    ) { entries, excludeText, appInfoMap, query ->
        buildState(entries, excludeText, appInfoMap, query)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleGroupExcludeUiState())

    /**
     * 切换应用的三态排除状态。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onToggleApp(appId: String) {
        val next = currentStateOf(appId).next()
        val appIds = currentExclude.appIds.toMutableMap()
        when (next) {
            // 默认表示不写入配置，回落为订阅自带的启用策略
            TriState.DEFAULT -> appIds.remove(appId)
            TriState.ENABLED -> appIds[appId] = false
            TriState.DISABLED -> appIds[appId] = true
        }
        persist(currentExclude.copy(appIds = appIds))
    }

    /**
     * 切换页面的排除状态。
     *
     * @param activityId 界面完整类名
     * @author Joker.X
     */
    fun onTogglePage(activityId: String) {
        // 页面级排除只存在于应用规则组
        val appId = resolvedAppId ?: return
        persist(currentExclude.switch(appId, activityId))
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
     * 读取指定应用的当前三态状态。
     *
     * @param appId 应用包名
     * @return 三态状态
     * @author Joker.X
     */
    private fun currentStateOf(appId: String): TriState = when (currentExclude.appIds[appId]) {
        null -> TriState.DEFAULT
        false -> TriState.ENABLED
        true -> TriState.DISABLED
    }

    /**
     * 持久化排除配置。
     *
     * @param exclude 排除配置
     * @author Joker.X
     */
    private fun persist(exclude: ExcludeData) {
        currentExclude = exclude
        val text = exclude.stringify()
        viewModelScope.launch {
            val appId = resolvedAppId
            if (appId != null) {
                configRepository.setAppGroupExclude(
                    subscriptionId = navKey.subscriptionId,
                    appId = appId,
                    groupKey = navKey.groupKey,
                    exclude = text,
                )
            } else {
                configRepository.setGlobalGroupExclude(
                    subscriptionId = navKey.subscriptionId,
                    groupKey = navKey.groupKey,
                    exclude = text,
                )
            }
        }
    }

    /**
     * 目标规则组的排除配置文本流。
     *
     * @return 排除配置文本流，未配置时为空
     * @author Joker.X
     */
    private fun excludeTextFlow(): Flow<String?> =
        combine(
            configRepository.observeAppGroupExcludes(navKey.subscriptionId),
            configRepository.observeGlobalGroupExcludes(navKey.subscriptionId),
        ) { appExcludes, globalExcludes ->
            val appId = resolvedAppId
            if (appId != null) {
                appExcludes[appId to navKey.groupKey]
            } else {
                globalExcludes[navKey.groupKey]
            }
        }

    /**
     * 构建页面状态。
     *
     * @param entries 订阅组合项
     * @param excludeText 排除配置文本
     * @param appInfoMap 应用信息
     * @param query 搜索关键词
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        entries: List<RuleSubsViewEntry>,
        excludeText: String?,
        appInfoMap: Map<String, AppInfo>,
        query: String,
    ): RuleGroupExcludeUiState {
        val subscription = entries.firstOrNull { it.subsItem.id == navKey.subscriptionId }
            ?.subscription ?: return RuleGroupExcludeUiState()
        val exclude = ExcludeData.parse(excludeText)
        currentExclude = exclude
        // 应用规则组的键只在所属应用内唯一，跨应用可重名；已知归属时按 (appId, groupKey) 精确查找
        var ownerAppId: String? = null
        var group: RawSubscription.RawGroupProps? = null
        val candidates = navKey.appId
            ?.let { id -> subscription.apps.filter { it.id == id } }
            ?: subscription.apps
        for (app in candidates) {
            val found = app.groups.find { it.key == navKey.groupKey }
            if (found != null) {
                ownerAppId = app.id
                group = found
                break
            }
        }
        // 显式指定应用时不再回退到全局规则组，避免打开同名键的另一个规则组
        if (group == null && navKey.appId == null) {
            group = subscription.globalGroups.find { it.key == navKey.groupKey }
        }
        val resolvedGroup = group ?: return RuleGroupExcludeUiState()
        resolvedAppId = ownerAppId

        val candidateApps = if (ownerAppId != null) {
            listOf(ownerAppId)
        } else {
            subscription.apps.filter { it.groups.isNotEmpty() }.map { it.id }
        }
        val apps = candidateApps
            .filter { id -> query.isBlank() || (appInfoMap[id]?.name ?: id).contains(query, true) }
            .map { id ->
                RuleExcludeAppRow(
                    appId = id,
                    appName = appInfoMap[id]?.name ?: id,
                    state = when (exclude.appIds[id]) {
                        null -> TriState.DEFAULT
                        false -> TriState.ENABLED
                        true -> TriState.DISABLED
                    },
                )
            }
            .sortedBy { it.appName }

        // 应用规则组的规则声明了界面清单，可作为页面排除候选；全局规则组不声明界面
        val pages = if (ownerAppId != null) {
            // 只有应用规则声明生效界面，全局规则不声明
            resolvedGroup.rules.filterIsInstance<RawSubscription.RawAppRule>()
                .flatMap { it.activityIds.orEmpty() }
                .distinct()
                .map { activityId ->
                    RuleExcludePageRow(
                        appId = ownerAppId,
                        activityId = activityId,
                        checked = (ownerAppId to activityId) in exclude.activityIds,
                    )
                }
                .sortedBy { it.activityId }
        } else {
            emptyList()
        }

        return RuleGroupExcludeUiState(
            title = resolvedGroup.name,
            isGlobal = ownerAppId == null,
            apps = apps,
            pages = pages,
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
        fun create(navKey: RuleRoutes.RuleGroupExclude): RuleGroupExcludeViewModel
    }
}
