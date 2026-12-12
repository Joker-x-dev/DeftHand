package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.impl.editor.domain.RuleAiAuthoringSession
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorAutoSaver
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupSwitchField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组编辑页 ViewModel
 *
 * 草稿在进入页面时读取一次，避免用户输入时被订阅索引变化覆盖；
 * 校验所需的同作用域规则组键与名称来自订阅索引，其它层级保存后会自动刷新。
 *
 * 保存与删除都走「读取最新正文 → 变换 → 写回」的原子入口，避免覆盖编辑期间发生的其它改动。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorGroupViewModel.Factory::class)
class RuleEditorGroupViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditorGroup,
    private val subscriptionRepository: SubscriptionRepository,
    private val ruleSnapshotRepository: RuleSnapshotRepository,
    private val aiEngineProvider: AiEngineProvider,
    @ApplicationScope applicationScope: CoroutineScope,
) : BaseViewModel() {

    /**
     * 自动保存调度器。
     *
     * 编辑模式不提供保存按钮，字段改动与列表操作都直接落盘；输入按去抖窗口合并。
     */
    private val autoSaver = RuleEditorAutoSaver(
        scope = applicationScope,
        commit = ::commitDraft,
    )

    /**
     * 规则组编辑会话。
     *
     * @param draft 规则组草稿，为空表示尚未加载
     * @param missing 目标规则组是否已不存在
     * @author Joker.X
     */
    private data class GroupSession(
        val draft: GroupDraft? = null,
        val missing: Boolean = false,
        /** 已落盘的规则组键；新建时首次提交后填入，之后的提交都按它更新同一组。 */
        val committedKey: Int? = null,
    )

    /** 编辑会话可变状态源。 */
    /** 规则组页的 AI 会话：与本组内容绑定，生成结果直接作为本组的新规则 */
    private val aiSession = RuleAiAuthoringSession(aiEngineProvider, ruleSnapshotRepository)

    /** 对外暴露的 AI 写规则状态 */
    val aiAuthoring: StateFlow<RuleEditorAuthoringUiState> = aiSession.state

    private val session = MutableStateFlow(GroupSession())

    /**
     * 会话中的规则列表是否存在未落盘的本地增删：为真时禁止用正文回填，否则会覆盖刚做的改动。
     *
     * 会在提交协程（`mutateSubscription` 的 IO 线程）里写、在主线程组合页面状态时读，
     * 因此必须 volatile，否则可能读到过期值而用正文覆盖掉刚复制/删除的规则。
     */
    @Volatile
    private var rulesDirty = false


    /** 页面状态：编辑会话 + 订阅索引 + 应用名称。 */
    val uiState: StateFlow<RuleEditorGroupUiState> = combine(
        session,
        subscriptionRepository.observeSubsEntries(),
        AppInfoRepository.appInfoMapFlow,
    ) { current, entries, appInfoMap ->
        buildState(current, entries, appInfoMap)
    }
        // 组合过程包含选择器解析、同作用域兄弟键遍历与已安装应用映射，放到默认调度器执行，避免卡住主线程
        .flowOn(Dispatchers.Default)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = RuleEditorGroupUiState(isNew = navKey.groupKey == null, scope = navKey.scope),
    )

    init {
        loadDraft()
        // 规则的新增、复制、删除都会直接写正文（也包括从规则编辑页返回后的写入），
        // 这里按最新正文回填会话中的规则列表：列表即时刷新，且后续字段自动保存不会把改动覆盖回去
        viewModelScope.launch {
            subscriptionRepository.observeSubsEntries().collect {
                // 连续写盘时合并读取，避免每次写入都重新解析订阅正文
                delay(RULE_SYNC_DEBOUNCE_MILLIS)
                syncRulesFromContent()
            }
        }
    }

    /**
     * 按订阅正文同步会话中的规则列表。
     *
     * 只替换规则列表，不动规则组自身字段：那些字段可能正在被用户编辑，被正文覆盖会丢输入。
     * 规则列表在本页不参与编辑（规则字段在规则编辑页维护），因此可以安全地以正文为准。
     *
     * @author Joker.X
     */
    private suspend fun syncRulesFromContent() {
        // 本地规则增删尚未落盘时不能用正文回填，否则刚复制或删除的规则会被回滚
        if (rulesDirty) return
        val currentDraft = session.value.draft ?: return
        val key = session.value.committedKey ?: navKey.groupKey ?: return
        val subscription = subscriptionRepository.getSubscription(navKey.subscriptionId) ?: return
        val latest = RuleDraftMutations.groupDraft(subscription, navKey.scope, navKey.appId, key) ?: return
        if (latest.rules == currentDraft.rules) return
        session.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(rules = latest.rules))
        }
    }

    /**
     * 读取一次订阅正文并定位目标规则组。
     *
     * @author Joker.X
     */
    private fun loadDraft() {
        viewModelScope.launch {
                val subscription = subscriptionRepository.getSubscription(navKey.subscriptionId)
            if (subscription == null) {
                session.update { it.copy(missing = true) }
                AppSnackbar.show(RuleRes.string.rule_editor_load_failed)
                return@launch
            }
            val groupKey = navKey.groupKey
            val draft = if (groupKey == null) {
                newGroupDraft(subscription)
            } else {
                RuleDraftMutations.groupDraft(subscription, navKey.scope, navKey.appId, groupKey)
            }
            if (draft == null) {
                session.update { it.copy(missing = true) }
                return@launch
            }
            session.update { it.copy(draft = draft, missing = false) }
        }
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

    /**
     * 组装页面状态。
     *
     * @param current 编辑会话
     * @param entries 订阅索引与正文
     * @param appInfoMap 应用包名到应用信息的映射
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        current: GroupSession,
        entries: List<RuleSubsViewEntry>,
        appInfoMap: Map<String, AppInfo>,
    ): RuleEditorGroupUiState {
        val draft = current.draft
        if (draft == null) {
            return RuleEditorGroupUiState(
                isNew = navKey.groupKey == null,
                scope = navKey.scope,
                appId = navKey.appId,
                originalKey = navKey.groupKey,
                missing = current.missing,
            )
        }
        val subscription = entries.firstOrNull { it.subsItem.id == navKey.subscriptionId }?.subscription
        // 组内规则由规则编辑页维护，这里始终取最新正文的规则列表，
        // 否则从规则页返回后列表与校验仍停留在进入页面时的旧快照。
        val latestRules = navKey.groupKey?.let { groupKey ->
            subscription?.let { RuleDraftMutations.groupDraft(it, navKey.scope, navKey.appId, groupKey) }
        }?.rules
        // 本地增删（复制/删除规则）尚未落盘时，正文里的规则列表还是旧的：用它覆盖会话草稿会把
        // 刚复制出来的规则立刻抹掉，界面上表现为"点了复制没反应"（见 BUGS.md #13）。
        val effectiveDraft = if (latestRules != null && !rulesDirty) {
            draft.copy(rules = latestRules)
        } else {
            draft
        }
        // 新建规则组在首次自动保存后才拿到键：校验必须用「已落盘的键」而不是 navKey.groupKey，
        // 否则它会把自己的键当成别的组占用，页面出现「规则组编号 0 已被占用」的假阻断，保存被拦。
        val currentKey = current.committedKey ?: navKey.groupKey
        return RuleEditorGroupUiState(
            loaded = true,
            missing = current.missing,
            isNew = currentKey == null,
            scope = draft.scope,
            appId = draft.appId,
            appName = draft.appId?.let { appInfoMap[it]?.name },
            // 规则组页也要给出已安装应用：应用例外与规则级应用例外都要用它。
            // 缺这一项时从规则组页打开应用选择弹层会永远是「没有匹配的应用」。
            installedApps = appInfoMap.values
                .sortedBy { info -> info.name }
                .map { info -> InstalledAppRow(appId = info.id, name = info.name) },
            originalKey = currentKey,
            draft = effectiveDraft,
            validation = RuleDraftValidator.validateGroup(
                draft = effectiveDraft,
                siblingGroupKeys = subscription
                    ?.let { entry ->
                        RuleDraftMutations.siblingGroupKeys(
                            entry,
                            effectiveDraft.scope,
                            effectiveDraft.appId,
                            currentKey,
                        )
                    }
                    .orEmpty(),
                siblingGroupNames = subscription
                    ?.let { entry ->
                        RuleDraftMutations.siblingGroupNames(
                            entry,
                            effectiveDraft.scope,
                            effectiveDraft.appId,
                            currentKey,
                        )
                    }
                    .orEmpty(),
                originalKey = currentKey,
            ),
            appExceptionCount = draft.apps?.size ?: 0,
            rules = effectiveDraft.rules.mapIndexed { index, rule -> rule.toRow(index) },
        )
    }
    /**
     * 把规则草稿映射为列表条目。
     *
     * 选择器摘要取首个已填写的选择器并截断，避免超长表达式撑破列表行。
     *
     * @return 规则条目
     * @author Joker.X
     */
    private fun RuleDraft.toRow(index: Int): RuleEditorRuleRow {
        val preview = (matches + anyMatches + excludeMatches + excludeAllMatches)
            .firstOrNull { it.isNotBlank() }
        return RuleEditorRuleRow(
            index = index,
            ruleKey = key?.trim()?.toIntOrNull(),
            name = name?.takeIf { it.isNotBlank() },
            action = action ?: RuleDraft.DEFAULT_ACTION,
            selectorPreview = preview?.let {
                if (it.length > SELECTOR_PREVIEW_LIMIT) it.take(SELECTOR_PREVIEW_LIMIT) + "…" else it
            },
            // 必中/任一选择器一个都没有时规则永远不会触发；这里给出原因，
            // 列表据此标红，避免"看起来正常的规则其实不工作"（原先空列表会被 all{} 判成合法）。
            problemResId = when {
                (matches + anyMatches).none { it.isNotBlank() } -> RuleRes.string.rule_editor_rule_no_selector
                (matches + anyMatches + excludeMatches + excludeAllMatches)
                    .any { it.isNotBlank() && SelectorDiagnostics.diagnose(it) != null } ->
                    RuleRes.string.rule_editor_rule_selector_invalid
                else -> null
            },
            valid = (matches + anyMatches).any { it.isNotBlank() } &&
                (matches + anyMatches + excludeMatches + excludeAllMatches)
                    .filter { it.isNotBlank() }
                    .all { SelectorDiagnostics.diagnose(it) == null },
        )
    }

    /**
     * 新增应用例外。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAppExceptionAdd(appId: String) {
        updateDraft { draft ->
            if (draft.apps?.any { it.id == appId } == true) {
                draft
            } else {
                draft.copy(apps = draft.apps.orEmpty() + GlobalAppDraft(id = appId, enable = true))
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
        updateDraft { draft ->
            draft.copy(apps = draft.apps?.filterNot { it.id == appId })
        }
    }

    /**
     * 新建规则。
     *
     * @author Joker.X
     */
    fun onAddRule() {
        viewModelScope.launch {
            // 新建规则组在第一次写入前没有键：先把规则组落库拿到键，否则跳转会在取键处直接返回
            val groupKey = ensureGroupKey() ?: return@launch
            RuleNavigator.toRuleEditorRule(
                subscriptionId = navKey.subscriptionId,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = groupKey,
                ruleIndex = null,
            )
        }
    }

    /**
     * 打开规则编辑页。
     *
     * @param row 目标规则
     * @author Joker.X
     */
    fun onOpenRule(row: RuleEditorRuleRow) {
        viewModelScope.launch {
            val groupKey = ensureGroupKey() ?: return@launch
            RuleNavigator.toRuleEditorRule(
                subscriptionId = navKey.subscriptionId,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = groupKey,
                ruleIndex = row.index,
            )
        }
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
        viewModelScope.launch {
            // 新建规则组在首次落盘前 navKey 里没有键：先确保拿到键，否则复制会静默失败
            // （与「添加规则」点不动同源，见 BUGS.md #13/#7）。
            val localGroupKey = ensureGroupKey() ?: return@launch
            val source = session.value.draft?.rules?.getOrNull(row.index) ?: return@launch
            // 复制体需要新的规则键：按正文里现有键推算，保证组内唯一
            val newKey = subscriptionRepository.getSubscription(navKey.subscriptionId)
                ?.let { subscription ->
                    RuleDraftMutations.nextRuleKey(
                        subscription = subscription,
                        scope = navKey.scope,
                        appId = navKey.appId,
                        groupKey = localGroupKey,
                    )
                }
            updateRules { rules ->
                rules.toMutableList().also { list ->
                    if (row.index in list.indices) {
                        list.add(
                            row.index + 1,
                            source.copy(
                                key = newKey?.toString(),
                                name = copiedName ?: source.name,
                                // 前置键引用同组其它规则，复制体不继承，避免复制后行为与预期不符
                                preKeys = emptyList(),
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * 确保规则组已落库并返回它的键。
     *
     * 与订阅同理：新建规则组在第一次写入前没有键，任何依赖键的操作（添加规则、打开规则）都必须先把它落盘。
     * 这类操作属于明确的写入意图，因此不走「空草稿不落盘」的拦截——用户点了添加规则就是要建这个组。
     *
     * @return 规则组键，落盘失败时返回空
     * @author Joker.X
     */
    private suspend fun ensureGroupKey(): Int? {
        session.value.committedKey?.let { return it }
        navKey.groupKey?.let { return it }
        val draft = session.value.draft ?: return null
        var createdKey: Int? = null
        val result = subscriptionRepository.mutateSubscription(navKey.subscriptionId) { subscription ->
            val key = RuleDraftMutations.nextGroupKey(subscription, navKey.scope, navKey.appId)
            createdKey = key
            // 这一步是"用户点了添加规则/进入应用"这类明确意图触发的建组：名称为空同样补默认名（同样不回写草稿）
            val resolvedDraft = draft.withDefaultName(subscription, null)
            RuleDraftMutations.upsertGroup(
                subscription = subscription,
                draft = resolvedDraft.copy(key = key.toString()),
                originalKey = null,
            )
        }
        if (result is SubscriptionImportResult.Failure) {
            AppSnackbar.show(RuleRes.string.rule_editor_save_failed)
            return null
        }
        // 记录已落盘的键：后续提交按同一个规则组更新，不会重复追加
        return createdKey?.also { key -> session.update { it.copy(committedKey = key) } }
    }

    /**
     * 修改会话中的规则列表并安排落盘。
     *
     * 规则增删复制直接改会话草稿而不是直接写正文：列表以会话为准，改草稿才能立刻刷新；
     * 同时标记本地改动，落盘之前不允许被正文回填覆盖（否则刚复制或删除的规则会被回滚）。
     *
     * @param transform 规则列表变换
     * @author Joker.X
     */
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

    private fun updateRules(transform: (List<RuleDraft>) -> List<RuleDraft>) {
        // 必须先置脏标记再改会话：页面状态由「会话 + 正文」组合而成，若先改会话，
        // 中间那次重组会带着"还没置脏"的标记，用正文里的旧规则列表把刚做的增删覆盖掉
        // （表现为复制/删除点了没反应，见 BUGS.md #13）。
        rulesDirty = true
        session.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = draft.copy(rules = transform(draft.rules)))
        }
        autoSaver.schedule()
    }

    /**
     * 修改文本或数值字段。
     *
     * @param field 目标字段
     * @param value 输入内容
     * @author Joker.X
     */
    fun onTextChange(field: GroupTextField, value: String) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 修改开关字段。
     *
     * @param field 目标字段
     * @param value 开关状态
     * @author Joker.X
     */
    fun onSwitchChange(field: GroupSwitchField, value: Boolean) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 修改字符串列表字段。
     *
     * @param field 目标字段
     * @param values 列表取值
     * @author Joker.X
     */
    fun onListChange(field: GroupListField, values: List<String>) {
        updateDraft { draft -> field.applyTo(draft, values) }
    }

    /**
     * 修改匹配状态重置时机。
     *
     * @param value 取值，为空表示未声明
     * @author Joker.X
     */
    fun onResetMatchChange(value: String?) {
        updateDraft { draft -> draft.copy(resetMatch = value) }
    }

    /**
     * 修改版本号匹配器。
     *
     * @param matcher 匹配器草稿，为空表示不限制
     * @author Joker.X
     */
    fun onVersionCodeChange(matcher: IntMatcherDraft?) {
        updateDraft { draft -> draft.copy(versionCode = matcher) }
    }

    /**
     * 修改版本名匹配器。
     *
     * @param matcher 匹配器草稿，为空表示不限制
     * @author Joker.X
     */
    fun onVersionNameChange(matcher: StringMatcherDraft?) {
        updateDraft { draft -> draft.copy(versionName = matcher) }
    }

    /**
     * 保存规则组。
     *
     * @author Joker.X
     */
    /**
     * 把当前草稿写回订阅正文。
     *
     * 存在阻断问题时跳过：这类问题会让字段在落盘后被规则引擎丢弃，宁可不写也不能写坏订阅。
     * 新建规则组时在写锁内分配键并记录，避免后续提交把同一份内容重复追加成多个规则组。
     *
     * @author Joker.X
     */
    private suspend fun commitDraft() {
        val draft = session.value.draft ?: return
        // 新建规则组如果什么都没填就不落盘：否则点进新建页再退出会留下一个空规则组
        if (navKey.groupKey == null && !draft.hasUserContent()) {
            return
        }
        subscriptionRepository.mutateSubscription(navKey.subscriptionId) { subscription ->
            val existingKey = session.value.committedKey ?: navKey.groupKey
            // 首次创建且名称为空时补默认名。补名只作用于"写进文件"，不回写会话草稿：
            // 回写会让输入框在用户打字期间被塞进默认值，接着输入得到「全MAESTRO-xx局规则组 1」这种混串（实测踩到）。
            val resolvedDraft = if (existingKey == null) draft.withDefaultName(subscription, null) else draft
            // 阻断问题会让字段在落盘后被丢弃，此时原样返回正文，写入口会跳过本次写盘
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
                return@mutateSubscription subscription
            }
            val key = existingKey
                ?: RuleDraftMutations.nextGroupKey(subscription, navKey.scope, navKey.appId)
            val result = RuleDraftMutations.upsertGroup(
                subscription = subscription,
                draft = resolvedDraft.copy(key = key.toString()),
                originalKey = existingKey,
                // 本地有规则增删（复制/删除）时，必须连带把会话里的规则列表写进正文
                includeRules = rulesDirty,
            )
            // 在写锁内记录已落盘的键：并发提交时后一次会按同一规则组更新而不是再追加一个
            if (session.value.committedKey != key) {
                session.update { it.copy(committedKey = key) }
            }
            // 规则列表已随本次提交落盘，之后允许按正文回填
            rulesDirty = false
            result
        }
    }

    /**
     * 冲刷未落盘的改动，页面离开时调用。
     *
     * @author Joker.X
     */
    /**
     * 让 AI 按关键词为本规则组写一条规则。
     *
     * @param keyword 关键词或目标描述
     * @author Joker.X
     */
    fun onAskAiForRule(keyword: String) {
        viewModelScope.launch {
            val draft = session.value.draft
            aiSession.authorByKeyword(
                keyword = keyword,
                existingSelectors = draft?.rules?.flatMap { rule -> rule.matches + rule.anyMatches }.orEmpty(),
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
        val draft = session.value.draft ?: return
        val nextKey = (draft.rules.mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        val name = RuleDraftNaming.nextName(
            format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_ai_rule_name, index) },
            existing = draft.rules.map { rule -> rule.name },
        )
        updateRules { rules ->
            rules + RuleDraft(
                scope = draft.scope,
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
        aiSession.reset()
    }

    fun flushPendingChanges() {
        autoSaver.flush()
    }

    /**
     * 更新草稿。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private fun updateDraft(transform: (GroupDraft) -> GroupDraft) {
        session.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = transform(draft))
        }
        // 字段改动即时落盘：文本按去抖合并，其它操作同样走这一条路径
        autoSaver.schedule()
    }

    companion object {
        /** 页面离开后保留状态的时间，避免旋转屏幕重新读取订阅正文。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** 正文回流后同步规则列表的去抖窗口，合并连续写盘引起的重复解析。 */
        private const val RULE_SYNC_DEBOUNCE_MILLIS = 120L

        /** 选择器摘要最大字符数。 */
        private const val SELECTOR_PREVIEW_LIMIT = 60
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
 * 判断规则组草稿是否包含用户填写的内容。
 *
 * 用于拦住「点进新建页什么都没写就退出」的情况：这类草稿落盘只会产生一个空规则组，
 * 既没有名称也没有规则，在列表里无法辨认。
 *
 * @return 有任何用户填写内容时返回 true
 * @author Joker.X
 */
private fun GroupDraft.hasUserContent(): Boolean =
    name.isNotBlank() ||
        !desc.isNullOrBlank() ||
        rules.isNotEmpty() ||
        !apps.isNullOrEmpty() ||
        !activityIds.isNullOrEmpty() ||
        !excludeActivityIds.isNullOrEmpty() ||
        versionCode != null ||
        versionName != null ||
        listOf(
            order,
            resetMatch,
            matchTime,
            matchDelay,
            actionCd,
            actionCdKey,
            actionDelay,
            actionMaximum,
            actionMaximumKey,
            forcedTime,
            priorityTime,
            priorityActionMaximum,
            disableIfAppGroupMatch,
        ).any { !it.isNullOrBlank() } ||
        listOf(fastQuery, matchRoot, ignoreGlobalGroupMatch, matchAnyApp, matchSystemApp, matchLauncher)
            .any { it != null }
