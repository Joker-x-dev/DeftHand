package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupSwitchField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.feature.rule.impl.editor.domain.RuleAiAuthoringSession
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorSnapshotGateway
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupMeta
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组编辑页辅助任务标识。
 *
 * 辅助任务与保存互斥，任务运行期间锁定表单输入与跳转。
 *
 * @author Joker.X
 */
enum class GroupEditorActionKey : FormActionKey {
    /** AI 按关键词生成规则选择器。 */
    AuthorRule,
}

/**
 * 规则组表单校验上下文。
 *
 * 规则组校验依赖当前作用域下其它规则组的键与名称，这些值来自订阅索引；
 * 该上下文以未限定作用域方式注入，每个页面实例独享一份。
 *
 * @author Joker.X
 */
internal class RuleEditorGroupFormState @Inject constructor() {
    /** 页面元信息，提供编辑前的规则组键。 */
    var meta: RuleEditorGroupMeta = RuleEditorGroupMeta()

    /** 当前订阅正文，提供同作用域兄弟规则组的键与名称。 */
    var subscription: RawSubscription? = null

    /** 最近一次组内规则校验对应的规则列表引用。 */
    private var cachedRules: List<RuleDraft>? = null

    /** 最近一次组内规则校验对应的作用域。 */
    private var cachedRulesScope: RuleGroupScope? = null

    /** 最近一次组内规则校验结果，规则列表未变化时复用。 */
    private var cachedRulesValidation: RuleEditorValidation? = null

    /**
     * 校验规则组草稿并按字段产出可读错误。
     *
     * @param draft 规则组草稿
     * @return 按页面展示顺序排列的字段错误
     * @author Joker.X
     */
    fun validate(draft: GroupDraft): Map<GroupField, String> {
        val currentSubscription = subscription
        val fields = RuleDraftValidator.validateGroupFields(
            draft = draft,
            siblingGroupKeys = currentSubscription
                ?.let { entry ->
                    RuleDraftMutations.siblingGroupKeys(entry, draft.scope, draft.appId, meta.originalKey)
                }
                .orEmpty(),
            siblingGroupNames = currentSubscription
                ?.let { entry ->
                    RuleDraftMutations.siblingGroupNames(entry, draft.scope, draft.appId, meta.originalKey)
                }
                .orEmpty(),
            originalKey = meta.originalKey,
        )
        val validation = RuleDraftValidator.mergeGroupValidation(
            fields = fields,
            rules = rulesValidation(draft),
        )
        return RuleDraftValidator.groupFieldIssues(validation, RuleEditorIssueLevel.Error)
            .mapValues { (_, issue) -> issue.resolveMessage() }
    }

    /**
     * 获取组内规则校验结果，规则列表引用未变化时复用上次结果。
     *
     * 规则组字段输入只修改草稿中的组字段，规则列表仍保持同一引用，因此无需重复校验全部规则。
     *
     * @param draft 规则组草稿
     * @return 组内规则校验结果
     * @author Joker.X
     */
    private fun rulesValidation(draft: GroupDraft): RuleEditorValidation {
        val cached = cachedRulesValidation
        if (cached != null && cachedRules === draft.rules && cachedRulesScope == draft.scope) {
            return cached
        }
        val computed = RuleDraftValidator.validateGroupRules(draft.rules, draft.scope)
        cachedRules = draft.rules
        cachedRulesScope = draft.scope
        cachedRulesValidation = computed
        return computed
    }
}

/**
 * 规则组编辑页 ViewModel。
 *
 * 草稿、校验、保存锁、未保存与确认状态统一由 [BaseFormViewModel] 持有；显式保存时把草稿写回订阅，
 * 保存成功后返回上一页或跳转下级规则页，失败保留草稿。规则增删直接修改草稿并随规则组一起保存。
 * 进入规则编辑页前先校验并保存当前规则组，返回后从订阅正文重新加载规则列表。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @param snapshotGateway 规则快照能力
 * @param aiEngineProvider AI 引擎提供者
 * @param formState 表单校验上下文
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorGroupViewModel.Factory::class)
internal open class RuleEditorGroupViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditorGroup,
    private val subscriptionRepository: SubscriptionRepository,
    private val snapshotGateway: RuleEditorSnapshotGateway,
    private val aiEngineProvider: AiEngineProvider,
    private val formState: RuleEditorGroupFormState,
) : BaseFormViewModel<GroupDraft, GroupField, String>(
    initial = GroupDraft(scope = navKey.scope, appId = navKey.appId),
    validator = formState::validate,
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<RuleEditorGroupUiState>(RuleEditorGroupUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<RuleEditorGroupUiState> = _uiState.asStateFlow()

    /** 页面元信息可变状态源。 */
    private val _meta = MutableStateFlow(
        RuleEditorGroupMeta(
            isNew = navKey.groupKey == null,
            scope = navKey.scope,
            appId = navKey.appId,
            originalKey = navKey.groupKey,
        ),
    )

    /** 对外暴露的页面元信息。 */
    val meta: StateFlow<RuleEditorGroupMeta> = _meta.asStateFlow()

    /** 进入下级页前保存校验失败后待定位的首错字段。 */
    private val _focusField = MutableStateFlow<GroupField?>(null)

    /** 对外暴露的待定位首错字段。 */
    val focusField: StateFlow<GroupField?> = _focusField.asStateFlow()

    /** 当前订阅正文，用于计算同作用域兄弟规则组的键与名称并同步规则列表。 */
    private val currentSubscription = MutableStateFlow<RawSubscription?>(null)

    /** 规则组页的 AI 会话：与本组内容绑定，生成结果直接作为本组的新规则。 */
    private val aiSession = RuleAiAuthoringSession(aiEngineProvider, snapshotGateway)

    /** 对外暴露的 AI 写规则状态。 */
    val aiAuthoring: StateFlow<RuleEditorAuthoringUiState> = aiSession.state

    /**
     * 规则列表是否存在尚未随规则组保存的本地增删。
     *
     * 本地增删尚未落盘时禁止用订阅正文回填规则列表，否则刚复制或删除的规则会被回滚。
     */
    @Volatile
    private var rulesDirty = false

    /** 待保存完成后执行的下级页面跳转。 */
    private var pendingNavigation: PendingNavigation? = null

    /** 组字段校验结果，输入组字段时只重算这一部分。 */
    private val groupFieldsValidation: Flow<RuleEditorValidation> = combine(
        draft.map { current -> current.copy(rules = emptyList()) }.distinctUntilChanged(),
        meta,
        currentSubscription,
    ) { currentDraft, currentMeta, subscription ->
        RuleDraftValidator.validateGroupFields(
            draft = currentDraft,
            siblingGroupKeys = subscription
                ?.let { entry ->
                    RuleDraftMutations.siblingGroupKeys(
                        entry,
                        currentDraft.scope,
                        currentDraft.appId,
                        currentMeta.originalKey,
                    )
                }
                .orEmpty(),
            siblingGroupNames = subscription
                ?.let { entry ->
                    RuleDraftMutations.siblingGroupNames(
                        entry,
                        currentDraft.scope,
                        currentDraft.appId,
                        currentMeta.originalKey,
                    )
                }
                .orEmpty(),
            originalKey = currentMeta.originalKey,
        )
    }

    /** 组内规则校验结果，仅在规则列表或作用域变化时重算。 */
    private val groupRulesValidation: Flow<RuleEditorValidation> = draft
        .map { current -> current.rules to current.scope }
        .distinctUntilChanged()
        .map { (rules, scope) -> RuleDraftValidator.validateGroupRules(rules, scope) }

    /** 完整校验结果，供字段提示与规则列表问题汇总使用。 */
    private val validation: StateFlow<RuleEditorValidation> = combine(
        groupFieldsValidation,
        groupRulesValidation,
    ) { fields, rules -> RuleDraftValidator.mergeGroupValidation(fields, rules) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RuleEditorValidation(),
        )

    /** 字段提示文案，按展示顺序聚合首条提醒。 */
    val fieldWarnings: StateFlow<Map<GroupField, String>> = validation
        .map { current ->
            RuleDraftValidator.groupFieldIssues(current, RuleEditorIssueLevel.Warning)
                .mapValues { (_, issue) -> issue.resolveMessage() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap(),
        )

    /** 组内规则列表条目，仅在规则列表变化时重新生成摘要。 */
    val rules: StateFlow<List<RuleEditorRuleRow>> = groupRulesFlow(draft)
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    init {
        observeSubscription()
        observeInstalledApps()
    }

    /**
     * 观察当前订阅正文：首次发射定位目标规则组，后续正文变化时同步规则列表。
     *
     * 只订阅当前订阅索引项，避免解析全部订阅正文；同步直接复用本次发射的正文，不重复读盘。
     *
     * @author Joker.X
     */
    private fun observeSubscription() {
        viewModelScope.launch {
            subscriptionRepository.observeSubsEntry(navKey.subscriptionId).collect { entry ->
                val subscription = entry?.subscription
                if (subscription == null) {
                    currentSubscription.value = null
                    formState.subscription = null
                    if (_uiState.value == RuleEditorGroupUiState.Loading) {
                        _uiState.value = RuleEditorGroupUiState.Missing
                        if (entry == null) AppSnackbar.show(RuleRes.string.rule_editor_load_failed)
                    }
                    return@collect
                }
                currentSubscription.value = subscription
                formState.subscription = subscription
                if (_uiState.value == RuleEditorGroupUiState.Loading) {
                    initializeDraft(subscription)
                } else {
                    // 连续写盘时合并读取，避免每次写入都重新同步规则列表
                    delay(RULE_SYNC_DEBOUNCE_MILLIS)
                    syncRulesFromContent(subscription)
                }
            }
        }
    }

    /**
     * 根据订阅正文初始化目标规则组草稿。
     *
     * @param subscription 订阅正文
     * @author Joker.X
     */
    private fun initializeDraft(subscription: RawSubscription) {
        val groupKey = navKey.groupKey
        val draft = if (groupKey == null) {
            newGroupDraft(subscription)
        } else {
            RuleDraftMutations.groupDraft(subscription, navKey.scope, navKey.appId, groupKey)
        }
        if (draft == null) {
            _uiState.value = RuleEditorGroupUiState.Missing
            return
        }
        formState.meta = _meta.value
        form.load(draft)
        _uiState.value = RuleEditorGroupUiState.Ready
    }

    /**
     * 构造新建规则组的初始草稿。
     *
     * 规则组键在此刻预分配：页面需要展示最终会写入的键，用户也可以手动改写。
     *
     * @param subscription 订阅正文
     * @return 规则组草稿
     * @author Joker.X
     */
    private fun newGroupDraft(subscription: RawSubscription): GroupDraft {
        val key = RuleDraftMutations.nextGroupKey(subscription, navKey.scope, navKey.appId)
        return GroupDraft(
            scope = navKey.scope,
            appId = navKey.appId,
            key = key.toString(),
            enable = true,
        )
    }

    /** 观察已安装应用，供规则组应用例外选择使用。 */
    private fun observeInstalledApps() {
        viewModelScope.launch {
            AppInfoRepository.appInfoMapFlow.collect { appInfoMap ->
                _meta.update { current ->
                    current.copy(
                        appName = current.appId?.let { appId -> appInfoMap[appId]?.name },
                        installedApps = appInfoMap.values
                            .sortedBy { info -> info.name }
                            .map { info -> InstalledAppRow(appId = info.id, name = info.name) },
                    )
                }
            }
        }
    }

    /**
     * 按订阅正文同步当前规则组草稿。
     *
     * 规则列表在本页不直接编辑（规则字段在规则编辑页维护），从规则页返回后以正文为准重新加载，
     * 避免旧草稿回填覆盖规则编辑页写入的规则变化。
     *
     * @author Joker.X
     */
    private suspend fun syncRulesFromContent(subscription: RawSubscription) {
        if (rulesDirty) return
        if (saving.value || _uiState.value != RuleEditorGroupUiState.Ready) return
        val currentKey = _meta.value.originalKey ?: return
        val currentDraft = draft.value
        val latest = RuleDraftMutations.groupDraft(
            subscription = subscription,
            scope = navKey.scope,
            appId = navKey.appId,
            groupKey = currentKey,
        ) ?: return
        if (latest == currentDraft) return
        if (!isDirty.value) {
            // 从规则编辑页返回且当前没有未保存字段时，以最新正文作为新的编辑基准
            form.load(latest)
        } else if (latest.rules != currentDraft.rules) {
            // 保留用户正在编辑的字段，只同步规则列表
            form.update(currentDraft.copy(rules = latest.rules))
        }
    }


    /**
     * 新增应用例外。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAppExceptionAdd(appId: String) {
        updateDraft { current ->
            if (current.apps?.any { it.id == appId } == true) {
                current
            } else {
                current.copy(apps = current.apps.orEmpty() + GlobalAppDraft(id = appId, enable = true))
            }
        }
    }

    /**
     * 删除应用例外。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAppExceptionRemove(appId: String) {
        updateDraft { current ->
            current.copy(apps = current.apps?.filterNot { it.id == appId })
        }
    }

    /**
     * 新建规则。
     *
     * 进入规则编辑页前先校验并保存当前规则组，保存失败停留本页。
     *
     * @author Joker.X
     */
    fun onAddRule() {
        saveThenNavigate(PendingNavigation.AddRule)
    }

    /**
     * 打开规则编辑页。
     *
     * @param row 目标规则
     * @author Joker.X
     */
    fun onOpenRule(row: RuleEditorRuleRow) {
        saveThenNavigate(PendingNavigation.OpenRule(row.index))
    }

    /**
     * 消费待定位首错字段。
     */
    fun onFocusFieldConsumed() {
        _focusField.value = null
    }

    /**
     * 删除规则。
     *
     * @param row 目标规则
     * @author Joker.X
     */
    fun onDeleteRule(row: RuleEditorRuleRow) {
        updateRules { rules -> rules.filterIndexed { index, _ -> index != row.index } }
    }

    /**
     * 复制规则。
     *
     * @param row 目标规则
     * @param copiedName 复制体的规则名，由页面按当前语言生成
     * @author Joker.X
     */
    fun onDuplicateRule(row: RuleEditorRuleRow, copiedName: String?) {
        val source = draft.value.rules.getOrNull(row.index) ?: return
        val newKey = (draft.value.rules.mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        updateRules { rules ->
            rules.toMutableList().also { list ->
                if (row.index in list.indices) {
                    list.add(
                        row.index + 1,
                        source.copy(
                            key = newKey.toString(),
                            name = copiedName ?: source.name,
                            // 前置键引用同组其它规则，复制体不继承，避免复制后行为与预期不符
                            preKeys = emptyList(),
                        ),
                    )
                }
            }
        }
    }

    /**
     * 保存当前规则组后跳转下级规则页。
     *
     * 新建规则组或存在未保存修改时先显式保存；校验或保存失败停留本页。
     *
     * @param navigation 保存成功后要执行的跳转
     * @author Joker.X
     */
    private fun saveThenNavigate(navigation: PendingNavigation) {
        if (saving.value || actionRunning.value || confirmation.value != FormConfirmation.None) return
        _focusField.value = null
        val existingKey = _meta.value.originalKey
        if (existingKey != null && !isDirty.value) {
            navigateTo(navigation, existingKey)
            return
        }
        pendingNavigation = navigation
        val firstError = save()
        if (firstError != null) {
            pendingNavigation = null
            _focusField.value = firstError
        }
    }

    /**
     * 执行保存成功后的下级页面跳转。
     *
     * @param navigation 待执行跳转
     * @param groupKey 实际落盘的规则组键
     * @author Joker.X
     */
    private fun navigateTo(navigation: PendingNavigation, groupKey: Int) {
        when (navigation) {
            PendingNavigation.AddRule -> navigateToRuleEditorRule(
                subscriptionId = navKey.subscriptionId,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = groupKey,
                ruleIndex = null,
            )
            is PendingNavigation.OpenRule -> navigateToRuleEditorRule(
                subscriptionId = navKey.subscriptionId,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = groupKey,
                ruleIndex = navigation.index,
            )
        }
    }

    /**
     * 跳转到规则编辑页。
     *
     * 独立为可覆写方法，便于测试验证保存完成后的目标路由与实际规则组键。
     *
     * @param subscriptionId 订阅 ID
     * @param scope 规则组作用域
     * @param appId 所属应用包名
     * @param groupKey 实际落盘的规则组键
     * @param ruleIndex 规则下标，为空表示新建
     * @author Joker.X
     */
    protected open fun navigateToRuleEditorRule(
        subscriptionId: Long,
        scope: RuleGroupScope,
        appId: String?,
        groupKey: Int,
        ruleIndex: Int?,
    ) {
        RuleNavigator.toRuleEditorRule(
            subscriptionId = subscriptionId,
            scope = scope,
            appId = appId,
            groupKey = groupKey,
            ruleIndex = ruleIndex,
        )
    }

    /**
     * 给尚未命名的规则组草稿补一个默认名称（只在首次创建前调用）。
     *
     * 名称按作用域生成：全局规则组为「全局规则组 N」，应用下的规则组为「应用规则组 N」，
     * 序号在该作用域内取最小未占用值。
     *
     * @param subscription 当前订阅正文，用于读取同作用域已有的规则组名称
     * @param originalKey 编辑前的规则组键，新建时为 null
     * @return 补好名称的草稿；已有名称时原样返回
     * @author Joker.X
     */
    private fun GroupDraft.withDefaultName(
        subscription: RawSubscription,
        originalKey: Int?,
    ): GroupDraft {
        if (name.isNotBlank()) return this
        return copy(
            name = RuleDraftNaming.nextName(
                format = { index ->
                    AppDialogState.resolveString(
                        when (scope) {
                            RuleGroupScope.Global -> RuleRes.string.rule_editor_default_global_group_name
                            RuleGroupScope.App -> RuleRes.string.rule_editor_default_app_group_name
                        },
                        index,
                    )
                },
                existing = RuleDraftMutations.siblingGroupNames(subscription, scope, appId, originalKey),
            ),
        )
    }

    /**
     * 修改会话中的规则列表。
     *
     * 规则增删复制直接改草稿而不是写正文：列表以草稿为准，改草稿才能立刻刷新；
     * 同时标记本地改动，保存之前不允许被正文回填覆盖。
     *
     * @param transform 规则列表变换
     * @author Joker.X
     */
    private fun updateRules(transform: (List<RuleDraft>) -> List<RuleDraft>) {
        if (saving.value || actionRunning.value) return
        // 先置脏标记再改草稿：同步任务看到脏标记时不会用正文覆盖刚做的增删
        rulesDirty = true
        val current = draft.value
        form.update(current.copy(rules = transform(current.rules)))
    }

    /**
     * 修改文本或数值字段。
     *
     * @param field 目标字段
     * @param value 输入内容
     * @author Joker.X
     */
    fun onTextChange(field: GroupTextField, value: String) {
        updateDraft { current -> field.applyTo(current, value) }
    }

    /**
     * 修改开关字段。
     *
     * @param field 目标字段
     * @param value 开关状态
     * @author Joker.X
     */
    fun onSwitchChange(field: GroupSwitchField, value: Boolean) {
        updateDraft { current -> field.applyTo(current, value) }
    }

    /**
     * 修改字符串列表字段。
     *
     * @param field 目标字段
     * @param values 列表取值
     * @author Joker.X
     */
    fun onListChange(field: GroupListField, values: List<String>) {
        updateDraft { current -> field.applyTo(current, values) }
    }

    /**
     * 修改匹配状态重置时机。
     *
     * @param value 取值，为空表示未声明
     * @author Joker.X
     */
    fun onResetMatchChange(value: String?) {
        updateDraft { current -> current.copy(resetMatch = value) }
    }

    /**
     * 修改版本号匹配器。
     *
     * @param matcher 匹配器草稿，为空表示不限制
     * @author Joker.X
     */
    fun onVersionCodeChange(matcher: IntMatcherDraft?) {
        updateDraft { current -> current.copy(versionCode = matcher) }
    }

    /**
     * 修改版本名匹配器。
     *
     * @param matcher 匹配器草稿，为空表示不限制
     * @author Joker.X
     */
    fun onVersionNameChange(matcher: StringMatcherDraft?) {
        updateDraft { current -> current.copy(versionName = matcher) }
    }

    /**
     * 让 AI 按关键词为本规则组写一条规则。
     *
     * @param keyword 关键词或目标描述
     * @author Joker.X
     */
    fun onAskAiForRule(keyword: String) {
        launchFormAction(GroupEditorActionKey.AuthorRule) {
            val currentDraft = draft.value
            aiSession.authorByKeyword(
                keyword = keyword,
                existingSelectors = currentDraft.rules.flatMap { rule -> rule.matches + rule.anyMatches },
            )
        }
    }

    /**
     * 应用 AI 给出的选择器：在本规则组里新建一条规则。
     *
     * @param selector 已验证的选择器
     * @author Joker.X
     */
    fun onApplyAiSelector(selector: String) {
        if (saving.value) return
        val currentDraft = draft.value
        val nextKey = (currentDraft.rules.mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        val name = RuleDraftNaming.nextName(
            format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_ai_rule_name, index) },
            existing = currentDraft.rules.map { rule -> rule.name },
        )
        updateRules { rules ->
            rules + RuleDraft(
                scope = currentDraft.scope,
                key = nextKey.toString(),
                name = name,
                matches = listOf(selector),
            )
        }
        AppSnackbar.show(AppDialogState.resolveString(RuleRes.string.rule_editor_ai_created, name))
        aiSession.reset()
    }

    /**
     * 清理 AI 状态（用户取消或已处理）。
     *
     * @author Joker.X
     */
    fun onDismissAi() {
        if (activeAction.value == GroupEditorActionKey.AuthorRule) cancelFormAction()
        aiSession.reset()
    }

    /** 返回前先取消辅助任务，再进入未保存确认流程。 */
    override fun requestBack() {
        cancelFormAction()
        if (aiSession.state.value.running) aiSession.reset()
        super.requestBack()
    }

    /** 离开页面前取消辅助任务。 */
    override fun onExit() {
        cancelFormAction()
        if (aiSession.state.value.running) aiSession.reset()
        super.onExit()
    }

    /**
     * 更新草稿。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private fun updateDraft(transform: (GroupDraft) -> GroupDraft) {
        if (saving.value || actionRunning.value) return
        val current = draft.value
        form.update(transform(current))
    }

    /**
     * 把当前草稿写回订阅正文。
     *
     * 新建规则组在写锁内分配键并补默认名；存在阻断问题时抛出异常，保留草稿并提示失败。
     * 写回成功后记录实际键与草稿，作为新的编辑基准。
     *
     * @param snapshot 校验通过的草稿快照
     * @return 实际保存的草稿
     * @author Joker.X
     */
    override suspend fun persist(snapshot: GroupDraft): GroupDraft {
        val existingKey = _meta.value.originalKey
        var savedDraft: GroupDraft? = null
        val result = subscriptionRepository.mutateSubscription(navKey.subscriptionId) { subscription ->
            val resolvedDraft = if (existingKey == null) snapshot.withDefaultName(subscription, null) else snapshot
            // 写锁内按最新正文复验，避免编辑期间其它页面写入导致重复键
            if (RuleDraftValidator.validateGroup(
                    draft = resolvedDraft,
                    siblingGroupKeys = RuleDraftMutations.siblingGroupKeys(
                        subscription,
                        navKey.scope,
                        navKey.appId,
                        existingKey,
                    ),
                    siblingGroupNames = RuleDraftMutations.siblingGroupNames(
                        subscription,
                        navKey.scope,
                        navKey.appId,
                        existingKey,
                    ),
                    originalKey = existingKey,
                ).hasBlockingIssue
            ) {
                throw IllegalStateException("Blocking validation issue")
            }
            val key = existingKey
                ?: RuleDraftMutations.nextGroupKey(subscription, navKey.scope, navKey.appId)
            val actual = resolvedDraft.copy(key = key.toString())
            val upsertResult = RuleDraftMutations.upsertGroup(
                subscription = subscription,
                draft = actual,
                originalKey = existingKey,
                includeRules = true,
            )
            savedDraft = actual
            upsertResult
        }
        if (result is SubscriptionImportResult.Failure) {
            throw IllegalStateException("Failed to save group: ${result.detail}")
        }
        val saved = savedDraft ?: throw IllegalStateException("Failed to save group")
        rulesDirty = false
        _meta.update { current ->
            current.copy(
                isNew = false,
                originalKey = saved.key?.trim()?.toIntOrNull(),
            )
        }
        formState.meta = _meta.value
        return saved
    }

    /**
     * 处理保存结果：成功时返回上一页或继续待执行的下级跳转，失败时保留草稿并提示。
     *
     * @param result 保存结果
     * @author Joker.X
     */
    override fun onResult(result: Result<GroupDraft>) {
        showFormFeedback(
            result = result,
            success = RuleRes.string.rule_editor_group_saved,
            failure = RuleRes.string.rule_editor_save_failed,
        )
        val navigation = pendingNavigation
        pendingNavigation = null
        result.onSuccess { saved ->
            val groupKey = saved.key?.trim()?.toIntOrNull() ?: _meta.value.originalKey
            if (navigation != null && groupKey != null) {
                navigateTo(navigation, groupKey)
            } else if (navigation == null) {
                onExit()
            }
        }
    }

    companion object {
        /** 页面离开后保留状态的时间，避免旋转屏幕重新读取订阅正文。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** 正文回流后同步规则列表的去抖窗口，合并连续写盘引起的重复解析。 */
        private const val RULE_SYNC_DEBOUNCE_MILLIS = 120L

    }

    /**
     * 保存完成后要执行的下级页面跳转。
     *
     * @author Joker.X
     */
    private sealed interface PendingNavigation {
        /** 新建规则。 */
        data object AddRule : PendingNavigation

        /** 打开指定下标的规则。 */
        data class OpenRule(val index: Int) : PendingNavigation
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
        fun create(navKey: RuleRoutes.RuleEditorGroup): RuleEditorGroupViewModel
    }
}

/**
 * 解析校验问题文案，先把标签引用解析成当前语言文本。
 *
 * @return 当前语言下的完整文案
 * @author Joker.X
 */
/**
 * 组内规则列表流：仅在规则列表变化时重新生成摘要，组名称等无关字段变化不触发映射。
 *
 * @param draft 规则组草稿流
 * @return 规则条目列表流
 * @author Joker.X
 */
/** 选择器摘要最大字符数。 */
private const val SELECTOR_PREVIEW_LIMIT = 60

internal fun groupRulesFlow(draft: Flow<GroupDraft>): Flow<List<RuleEditorRuleRow>> =
    draft
        .map { current -> current.rules }
        .distinctUntilChanged()
        .map { currentRules -> currentRules.mapIndexed { index, rule -> rule.toRow(index) } }

/**
 * 把规则草稿映射为列表条目。
 *
 * 选择器摘要取首个已填写的选择器并截断，避免超长表达式撑破列表行；
 * 选择器诊断只执行一次并复用于问题原因与有效性判断。
 *
 * @return 规则条目
 * @author Joker.X
 */
private fun RuleDraft.toRow(index: Int): RuleEditorRuleRow {
    val includeSelectors = matches + anyMatches
    val selectors = includeSelectors + excludeMatches + excludeAllMatches
    val preview = selectors.firstOrNull { it.isNotBlank() }
    val hasInclude = includeSelectors.any { it.isNotBlank() }
    val invalidSelector = selectors.any { it.isNotBlank() && SelectorDiagnostics.diagnose(it) != null }
    return RuleEditorRuleRow(
        index = index,
        ruleKey = key?.trim()?.toIntOrNull(),
        name = name?.takeIf { it.isNotBlank() },
        action = action ?: RuleDraft.DEFAULT_ACTION,
        selectorPreview = preview?.let {
            if (it.length > SELECTOR_PREVIEW_LIMIT) it.take(SELECTOR_PREVIEW_LIMIT) + "…" else it
        },
        // 必中/任一选择器一个都没有时规则永远不会触发，列表据此给出原因提示
        problemResId = when {
            !hasInclude -> RuleRes.string.rule_editor_rule_no_selector
            invalidSelector -> RuleRes.string.rule_editor_rule_selector_invalid
            else -> null
        },
        valid = hasInclude && !invalidSelector,
    )
}

private fun RuleEditorIssue.resolveMessage(): String {
    val resolvedArgs = formatArgs.map { arg ->
        if (arg is RuleEditorLabelRef) {
            AppDialogState.resolveString(arg.labelResId, *arg.args.toTypedArray())
        } else {
            arg
        }
    }.toTypedArray()
    return AppDialogState.resolveString(messageResId, *resolvedArgs)
}
