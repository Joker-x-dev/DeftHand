package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.impl.editor.domain.RuleAiAuthoringSession
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用编辑页 ViewModel
 *
 * 编辑模式下应用是规则组的上层容器：页面只管理应用的名称与它下面的规则组，
 * 规则组字段本身在规则组编辑页维护。所有写操作都走「读取最新正文 → 变换 → 写回」的原子入口。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorAppViewModel.Factory::class)
class RuleEditorAppViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditorApp,
    private val subscriptionRepository: SubscriptionRepository,
    private val ruleSnapshotRepository: RuleSnapshotRepository,
    private val aiEngineProvider: AiEngineProvider,
) : BaseViewModel() {

    /** 页面状态：直接由订阅索引推导，应用与规则组变化都会自动刷新。 */
    /** 应用编辑页的 AI 会话：生成结果落在当前应用作用域 */
    private val aiSession = RuleAiAuthoringSession(aiEngineProvider, ruleSnapshotRepository)

    /** 对外暴露的 AI 写规则状态 */
    val aiAuthoring: StateFlow<RuleEditorAuthoringUiState> = aiSession.state

    val uiState: StateFlow<RuleEditorAppUiState> = subscriptionRepository.observeSubsEntries()
        .map { entries -> buildState(entries) }
        // 映射过程遍历该应用的规则组，放到默认调度器执行，避免卡住主线程
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RuleEditorAppUiState(appId = navKey.appId),
        )

    /**
     * 由订阅索引组装页面状态。
     *
     * @param entries 订阅索引
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(entries: List<RuleSubsViewEntry>): RuleEditorAppUiState {
        val subscription = entries.firstOrNull { it.subsItem.id == navKey.subscriptionId }?.subscription
        val app = subscription?.apps?.firstOrNull { it.id == navKey.appId }
        return RuleEditorAppUiState(
            loaded = app != null,
            appId = navKey.appId,
            appName = app?.name,
            groups = app?.groups.orEmpty().map { group ->
                RuleEditorGroupRow(
                    scope = RuleGroupScope.App,
                    appId = navKey.appId,
                    groupKey = group.key,
                    name = group.name,
                    desc = group.desc,
                    ruleCount = group.rules.size,
                    valid = group.valid,
                )
            },
        )
    }

    /**
     * 进入规则组编辑页。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onOpenGroup(row: RuleEditorGroupRow) {
        val id = navKey.subscriptionId ?: run {
            AppSnackbar.show(RuleRes.string.rule_editor_need_subscription)
            return
        }
        RuleNavigator.toRuleEditorGroup(
            subscriptionId = id,
            scope = RuleGroupScope.App,
            appId = navKey.appId,
            groupKey = row.groupKey,
        )
    }

    /**
     * 新建该应用的规则组。
     *
     * @author Joker.X
     */
    /**
     * 让 AI 按关键词为当前应用写一条规则。
     *
     * @param keyword 关键词或目标描述
     * @author Joker.X
     */
    fun onAskAiForRule(keyword: String) {
        viewModelScope.launch {
            aiSession.authorByKeyword(keyword)
        }
    }

    /**
     * 应用 AI 给出的选择器：在当前应用下新建「AI 规则组 N」并放入一条规则。
     *
     * @param selector 已验证的选择器
     * @author Joker.X
     */
    fun onApplyAiSelector(selector: String) {
        viewModelScope.launch {
            val id = navKey.subscriptionId ?: return@launch
            val subscription = subscriptionRepository.getSubscription(id) ?: return@launch
            val groupName = RuleDraftNaming.nextName(
                format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_ai_group_name, index) },
                existing = RuleDraftMutations.siblingGroupNames(
                    subscription,
                    RuleGroupScope.App,
                    navKey.appId,
                    null,
                ),
            )
            val ruleName = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_rule_name, 1)
            subscriptionRepository.mutateSubscription(id) { current ->
                RuleDraftMutations.upsertGroup(
                    subscription = current,
                    draft = GroupDraft(
                        scope = RuleGroupScope.App,
                        appId = navKey.appId,
                        name = groupName,
                        rules = listOf(
                            RuleDraft(
                                scope = RuleGroupScope.App,
                                key = "0",
                                name = ruleName,
                                matches = listOf(selector),
                            ),
                        ),
                    ),
                    originalKey = null,
                    includeRules = true,
                )
            }
            AppSnackbar.show(AppDialogState.resolveString(RuleRes.string.rule_editor_ai_created, groupName))
            aiSession.reset()
        }
    }

    /**
     * 清理 AI 状态（用户取消或已处理）。
     *
     * @author Joker.X
     */
    fun onDismissAi() {
        aiSession.reset()
    }

    fun onAddGroup() {
        val id = navKey.subscriptionId ?: run {
            AppSnackbar.show(RuleRes.string.rule_editor_need_subscription)
            return
        }
        RuleNavigator.toRuleEditorGroup(
            subscriptionId = id,
            scope = RuleGroupScope.App,
            appId = navKey.appId,
            groupKey = null,
        )
    }

    /**
     * 删除规则组。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onDeleteGroup(row: RuleEditorGroupRow) {
        mutate { subscription ->
            RuleDraftMutations.removeGroup(
                subscription = subscription,
                scope = RuleGroupScope.App,
                appId = navKey.appId,
                groupKey = row.groupKey,
            )
        }
    }

    /**
     * 复制规则组。
     *
     * @param row 目标规则组
     * @param copiedName 复制体的规则组名
     * @author Joker.X
     */
    fun onDuplicateGroup(row: RuleEditorGroupRow, copiedName: String?) {
        mutate { subscription ->
            RuleDraftMutations.duplicateGroup(
                subscription = subscription,
                scope = RuleGroupScope.App,
                appId = navKey.appId,
                groupKey = row.groupKey,
                copiedName = copiedName,
            )
        }
    }

    /**
     * 对订阅正文执行一次原子写回。
     *
     * @param transform 正文变换
     * @author Joker.X
     */
    private fun mutate(transform: (com.joker.defthand.feature.rule.api.model.RawSubscription) -> com.joker.defthand.feature.rule.api.model.RawSubscription) {
        val id = navKey.subscriptionId ?: return
        viewModelScope.launch {
            val result = subscriptionRepository.mutateSubscription(id, transform)
            if (result is SubscriptionImportResult.Failure) {
                AppSnackbar.show(RuleRes.string.rule_editor_save_failed)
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
         * 创建 ViewModel。
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: RuleRoutes.RuleEditorApp): RuleEditorAppViewModel
    }

    companion object {
        /** 页面离开后保留状态的时间。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
