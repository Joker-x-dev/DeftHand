package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.ai.api.rule.RuleSelectorAuthoring
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleInheritSwitchField
import com.joker.defthand.feature.rule.api.model.RuleListField
import com.joker.defthand.feature.rule.api.model.RuleSelectorField
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.model.RuleTextField
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SwipeDraft
import com.joker.defthand.feature.rule.api.model.formatPercent
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotMatcher
import com.joker.defthand.feature.rule.api.snapshot.flatten
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorSnapshotGateway
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringSuggestion
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleMeta
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorSnapshotOption
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑页辅助任务入口。
 *
 * 试匹配、快照采集与 AI 写选择器共用同一任务所有者，保存与任一辅助任务互斥。
 *
 * @author Joker.X
 */
enum class RuleEditorActionKey : FormActionKey {
    /** 采集当前页面快照。 */
    CaptureSnapshot,

    /** 在选中快照上试匹配选择器。 */
    TestSelector,

    /** 调用 AI 为目标节点生成选择器。 */
    AuthorSelector,
}

/**
 * 规则表单校验上下文。
 *
 * 规则校验需要同组规则与编辑前的键，这些值在订阅加载完成后才可用；
 * 该上下文以未限定作用域方式注入，每个页面实例独享一份。
 *
 * @author Joker.X
 */
internal class RuleEditorRuleFormState @Inject constructor() {
    /** 所属规则组草稿。 */
    var group: GroupDraft? = null

    /** 编辑前的规则键，用于判断下标是否仍指向同一条规则。 */
    var originalKey: Int? = null

    /**
     * 校验规则草稿并按字段产出可读错误。
     *
     * @param draft 规则草稿
     * @return 按页面展示顺序排列的字段错误
     */
    fun validate(draft: RuleDraft): Map<RuleField, String> {
        val group = group ?: return emptyMap()
        return RuleDraftValidator.validateRuleFieldErrors(
            draft = draft,
            group = group,
            originalKey = originalKey,
        ).mapValues { (_, issue) -> issue.resolveMessage() }
    }
}

/**
 * 规则编辑页 ViewModel。
 *
 * 草稿、校验、保存锁、未保存与确认状态统一由 [BaseFormViewModel] 持有；显式保存时把草稿写回订阅，
 * 保存成功后返回上一页并更新基准，失败保留草稿。试匹配、快照采集与 AI 写选择器作为独立辅助任务运行，
 * 与保存互斥，离开页面或返回时取消。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @param snapshotGateway 快照能力
 * @param aiEngineProvider AI 引擎提供者
 * @param formState 表单校验上下文
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorRuleViewModel.Factory::class)
internal open class RuleEditorRuleViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditorRule,
    private val subscriptionRepository: SubscriptionRepository,
    private val snapshotGateway: RuleEditorSnapshotGateway,
    private val aiEngineProvider: AiEngineProvider,
    private val formState: RuleEditorRuleFormState,
) : BaseFormViewModel<RuleDraft, RuleField, String>(
    initial = RuleDraft(scope = navKey.scope),
    validator = formState::validate,
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<RuleEditorRuleUiState>(RuleEditorRuleUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<RuleEditorRuleUiState> = _uiState.asStateFlow()

    /** 页面静态元信息可变状态源。 */
    private val _meta = MutableStateFlow(
        RuleEditorRuleMeta(
            isNew = navKey.ruleIndex == null,
            scope = navKey.scope,
            appId = navKey.appId,
            groupKey = navKey.groupKey,
            installedApps = currentInstalledApps(),
        ),
    )

    /** 对外暴露的静态元信息。 */
    val meta: StateFlow<RuleEditorRuleMeta> = _meta.asStateFlow()

    /** 当前规则在组内的下标；新建保存后更新为实际写入位置。 */
    private var ruleIndex: Int? = navKey.ruleIndex

    /**
     * 试匹配会话。
     *
     * @param selectedSnapshotId 选中的快照主键
     * @param running 是否正在匹配
     * @param matchedCount 命中节点数量
     * @param hasResult 是否已产出结果
     * @param oldFormat 选中的快照是否缺少全保真节点数据
     * @param fragments 命中的选择器片段
     * @param rows 节点树行
     * @param truncated 节点树是否被截断
     * @author Joker.X
     */
    private data class MatchSession(
        val selectedSnapshotId: Long? = null,
        val running: Boolean = false,
        val matchedCount: Int = 0,
        val hasResult: Boolean = false,
        val oldFormat: Boolean = false,
        val fragments: List<String> = emptyList(),
        val rows: List<RuleEditorMatchRow> = emptyList(),
        val truncated: Boolean = false,
    )

    /** 试匹配会话可变状态源。 */
    private val matchSession = MutableStateFlow(MatchSession())

    /** 快照列表，供试匹配选择与状态组装复用。 */
    private val snapshotRows = MutableStateFlow<List<RuleSnapshotRow>>(emptyList())

    /** AI 写选择器状态。 */
    private val authoring = MutableStateFlow(RuleEditorAuthoringUiState())

    /** 对外暴露的 AI 写选择器状态。 */
    val authoringState: StateFlow<RuleEditorAuthoringUiState> = authoring.asStateFlow()

    /** 试匹配状态。 */
    val matchState: StateFlow<RuleEditorMatchUiState> = combine(
        matchSession,
        snapshotRows,
    ) { match, rows ->
        RuleEditorMatchUiState(
            snapshots = rows.map { row ->
                RuleEditorSnapshotOption(id = row.id, label = row.appName.ifBlank { row.appId })
            },
            selectedSnapshotId = match.selectedSnapshotId,
            running = match.running,
            matchedCount = match.matchedCount,
            hasResult = match.hasResult,
            oldFormatSnapshot = match.oldFormat,
            fragments = match.fragments,
            rows = match.rows,
            truncated = match.truncated,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RuleEditorMatchUiState(),
        )

    /** 完整校验结果，供字段警告提示使用。 */
    val validation: StateFlow<RuleEditorValidation> = combine(
        draft,
        meta,
    ) { currentDraft, currentMeta ->
        val group = currentMeta.group ?: return@combine RuleEditorValidation()
        RuleDraftValidator.validateRule(
            draft = currentDraft,
            group = group,
            originalKey = currentMeta.originalKey,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = RuleEditorValidation(),
        )

    /** 字段警告文案，按字段聚合首条。 */
    val fieldWarnings: StateFlow<Map<RuleField, String>> = combine(
        validation,
        meta,
    ) { currentValidation, _ ->
        RuleDraftValidator.ruleFieldIssues(currentValidation, com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel.Warning)
            .mapValues { (_, issue) -> issue.resolveMessage() }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap(),
        )

    init {
        loadDraft()
        observeSnapshots()
        observeInstalledApps()
    }

    /**
     * 观察快照列表。
     *
     * 试匹配需要按时间倒序的快照列表，采集新快照后应当立即出现在选择器里。
     */
    private fun observeSnapshots() {
        viewModelScope.launch {
            snapshotGateway.observeSnapshots().collect { rows -> snapshotRows.value = rows }
        }
    }

    /** 观察已安装应用，供规则级应用例外选择使用。 */
    private fun observeInstalledApps() {
        viewModelScope.launch {
            AppInfoRepository.appInfoMapFlow.collect { map ->
                _meta.update { current -> current.copy(installedApps = map.toInstalledApps()) }
            }
        }
    }

    /** 读取一次订阅正文并定位目标规则。 */
    private fun loadDraft() {
        viewModelScope.launch {
            val subscription = subscriptionRepository.getSubscription(navKey.subscriptionId)
            if (subscription == null) {
                _uiState.value = RuleEditorRuleUiState.Missing
                AppSnackbar.show(RuleRes.string.rule_editor_load_failed)
                return@launch
            }
            val group = RuleDraftMutations.groupDraft(
                subscription = subscription,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
            )
            if (group == null) {
                _uiState.value = RuleEditorRuleUiState.Missing
                return@launch
            }
            val index = navKey.ruleIndex
            val draft = if (index == null) {
                newRuleDraft(group)
            } else {
                RuleDraftMutations.ruleDraft(
                    subscription = subscription,
                    scope = navKey.scope,
                    appId = navKey.appId,
                    groupKey = navKey.groupKey,
                    ruleIndex = index,
                )
            }
            if (draft == null) {
                _uiState.value = RuleEditorRuleUiState.Missing
                return@launch
            }
            // 规则下标可能因规则组页增删而偏移，原始键用于保存时校验下标是否仍指向同一条规则
            val originalKey = index?.let { group.rules.getOrNull(it)?.key?.trim()?.toIntOrNull() }
            // 前置候选键优先取最新正文中的规则列表，取不到时退回会话内的规则组
            val latestRules = RuleDraftMutations.groupDraft(
                subscription = subscription,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
            )?.rules ?: group.rules
            val availablePreKeys = latestRules
                .mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }
                .filter { key -> key != originalKey }
            formState.group = group
            formState.originalKey = originalKey
            _meta.value = RuleEditorRuleMeta(
                isNew = index == null,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
                groupName = group.name,
                originalKey = originalKey,
                group = group,
                availablePreKeys = availablePreKeys,
                installedApps = currentInstalledApps(),
            )
            form.load(draft)
            _uiState.value = RuleEditorRuleUiState.Ready
        }
    }

    /**
     * 构造新建规则的初始草稿。
     *
     * 规则键在此刻预分配并展示，用户也可以手动改写。
     *
     * @param group 所属规则组草稿
     * @return 规则草稿
     */
    private fun newRuleDraft(group: GroupDraft): RuleDraft {
        val newKey = (group.rules.mapNotNull { it.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        return RuleDraft(scope = navKey.scope, key = newKey.toString())
    }

    /** 用当前选择器在选中的快照上试匹配。 */
    fun onTestSelector(selectorText: String) {
        if (selectorText.isBlank()) {
            AppSnackbar.show(RuleRes.string.rule_editor_match_needs_selector)
            return
        }
        val rows = snapshotRows.value
        if (rows.isEmpty()) {
            AppSnackbar.show(RuleRes.string.rule_editor_match_no_snapshot)
            return
        }
        val target = rows.firstOrNull { it.id == matchSession.value.selectedSnapshotId } ?: rows.first()
        launchFormAction(RuleEditorActionKey.TestSelector) {
            matchSession.update { it.copy(running = true, selectedSnapshotId = target.id) }
            val node = target.nodeSnapshot()
            if (node == null) {
                // 旧格式快照没有全保真节点数据，无法离线匹配
                coroutineContext.ensureActive()
                matchSession.update {
                    it.copy(running = false, hasResult = true, oldFormat = true, matchedCount = 0, rows = emptyList())
                }
                return@launchFormAction
            }
            val result = NodeSnapshotMatcher.match(node, selectorText)
            coroutineContext.ensureActive()
            val matched = result.matchedNodes
            val flattened = node.flatten().take(MATCH_ROW_LIMIT)
            matchSession.update {
                it.copy(
                    running = false,
                    hasResult = true,
                    oldFormat = false,
                    matchedCount = matched.size,
                    fragments = matchedFragments(selectorText, result.matchedRanges),
                    rows = flattened.mapIndexed { index, (item, depth) ->
                        RuleEditorMatchRow(
                            index = index,
                            text = item.toMatchRowText(),
                            depth = depth,
                            matched = matched.any { hit -> hit === item },
                        )
                    },
                    truncated = node.flatten().size > MATCH_ROW_LIMIT,
                )
            }
        }
    }

    /** 采集当前页面快照。 */
    fun onCaptureSnapshot() {
        launchFormAction(RuleEditorActionKey.CaptureSnapshot) {
            val captured = snapshotGateway.capture()
            coroutineContext.ensureActive()
            AppSnackbar.show(
                if (captured) RuleRes.string.rule_editor_snapshot_captured
                else RuleRes.string.rule_editor_snapshot_capture_failed,
            )
        }
    }

    /**
     * 用 AI 为目标节点写选择器。
     *
     * 目标节点用试匹配列表里的下标指定（与快照前序遍历同一套顺序）；
     * 模型给出的候选会在本地用同一份快照验证，只有命中该节点的才会回到页面。
     *
     * @param nodeIndex 目标节点在快照前序遍历里的下标
     * @param intent 用户对目标的自然语言描述
     */
    fun onAuthorSelectorForNode(nodeIndex: Int, intent: String) {
        launchFormAction(RuleEditorActionKey.AuthorSelector) {
            authoring.update {
                it.copy(running = true, targetNodeIndex = nodeIndex, suggestions = emptyList(), message = null)
            }
            val rows = snapshotRows.value
            val row = rows.firstOrNull { it.id == matchSession.value.selectedSnapshotId } ?: rows.firstOrNull()
            val root = row?.nodeSnapshot()
            val target = root?.flatten()?.getOrNull(nodeIndex)?.first
            if (root == null || target == null) {
                coroutineContext.ensureActive()
                authoring.update {
                    it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_snapshot))
                }
                return@launchFormAction
            }
            generateForTarget(root, target, intent)
        }
    }

    /**
     * 用关键词定位目标节点并让 AI 写选择器。
     *
     * @param keyword 关键词或目标描述
     */
    fun onAuthorSelectorByKeyword(keyword: String) {
        launchFormAction(RuleEditorActionKey.AuthorSelector) {
            authoring.update {
                it.copy(running = true, targetNodeIndex = null, targetText = null, suggestions = emptyList(), message = null)
            }
            val rows = snapshotRows.value
            val row = rows.firstOrNull { it.id == matchSession.value.selectedSnapshotId } ?: rows.firstOrNull()
            val root = row?.nodeSnapshot()
            if (root == null) {
                coroutineContext.ensureActive()
                authoring.update {
                    it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_snapshot))
                }
                return@launchFormAction
            }
            val target = RuleSelectorAuthoring.resolveTargetByKeyword(root, keyword)
            if (target == null) {
                coroutineContext.ensureActive()
                authoring.update {
                    it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_target, keyword))
                }
                return@launchFormAction
            }
            generateForTarget(root, target, keyword)
        }
    }

    /**
     * 针对已确定的目标节点生成候选并验证。
     *
     * @param root 快照根节点
     * @param target 目标节点
     * @param intent 用户对目标的描述
     */
    private suspend fun generateForTarget(
        root: NodeSnapshot,
        target: NodeSnapshot,
        intent: String,
    ) {
        authoring.update { it.copy(targetText = target.toAuthoringTargetText()) }
        val currentDraft = draft.value
        val outcome = RuleSelectorAuthoring.suggest(
            engineProvider = aiEngineProvider,
            root = root,
            target = target,
            intent = intent,
            existingSelectors = currentDraft.matches + currentDraft.anyMatches,
        )
        coroutineContext.ensureActive()
        authoring.update {
            it.copy(
                running = false,
                suggestions = outcome.suggestions.map { suggestion ->
                    RuleEditorAuthoringSuggestion(
                        selector = suggestion.selector,
                        matchCount = suggestion.matchCount,
                    )
                },
                message = if (outcome.suggestions.isEmpty()) {
                    resolveAuthoringMessage(
                        RuleRes.string.rule_editor_ai_no_suggestion,
                        outcome.rejected.firstOrNull().orEmpty(),
                    )
                } else {
                    null
                },
            )
        }
    }

    /**
     * 目标节点的可读描述：优先取用户能看到的文本，其次是标识。
     *
     * @return 形如 `text="跳过"` 的描述
     */
    private fun NodeSnapshot.toAuthoringTargetText(): String {
        ATTRIBUTE_LABELS.forEach { attribute ->
            val value = attributes[attribute]
            if (!value.isNullOrBlank()) return attribute + "=\"" + value + "\""
        }
        return name.orEmpty()
    }

    /** 目标节点描述优先使用的属性：都是用户能直接看到或说出来的字段。 */
    private val ATTRIBUTE_LABELS = listOf("text", "desc", "vid", "id")

    /** 清理 AI 写选择器状态（候选已处理或用户取消）。 */
    fun onDismissAuthoring() {
        if (activeAction.value == RuleEditorActionKey.AuthorSelector) cancelFormAction()
        authoring.value = RuleEditorAuthoringUiState()
    }

    /**
     * 解析 AI 提示文案。
     *
     * @param resId 文案资源 ID
     * @param args 格式化参数
     * @return 当前语言下的文案
     */
    private fun resolveAuthoringMessage(resId: Int, vararg args: Any): String =
        AppDialogState.resolveString(resId, *args)

    /** 切换试匹配使用的快照，切换后清空上一次结果。 */
    fun onSelectSnapshot(snapshotId: Long) {
        if (actionRunning.value) return
        matchSession.update {
            it.copy(
                selectedSnapshotId = snapshotId,
                hasResult = false,
                matchedCount = 0,
                fragments = emptyList(),
                rows = emptyList(),
                oldFormat = false,
            )
        }
    }

    /** 关闭试匹配区域。 */
    fun onDismissMatch() {
        if (activeAction.value == RuleEditorActionKey.TestSelector) cancelFormAction()
        matchSession.value = MatchSession()
    }

    /** 取消当前辅助任务并复位运行标记。 */
    fun onCancelAction() {
        cancelFormAction()
        resetTransientActionState()
    }

    /** 复位辅助任务遗留的运行标记，避免取消后仍展示进行中。 */
    private fun resetTransientActionState() {
        authoring.update { current ->
            if (current.running) RuleEditorAuthoringUiState() else current
        }
        matchSession.update { current ->
            if (current.running) current.copy(running = false) else current
        }
    }

    /** 返回前先取消辅助任务，再交给未保存确认流程。 */
    override fun requestBack() {
        cancelFormAction()
        resetTransientActionState()
        super.requestBack()
    }

    /** 离开页面时取消辅助任务并返回上一页。 */
    override fun onExit() {
        cancelFormAction()
        resetTransientActionState()
        navigateBack()
    }

    /**
     * 提取命中的选择器片段。
     *
     * @param selectorText 选择器原文
     * @param ranges 命中区间
     * @return 去重后的片段列表
     */
    private fun matchedFragments(
        selectorText: String,
        ranges: List<com.joker.defthand.feature.rule.api.selector.SourceRange>,
    ): List<String> = ranges
        .mapNotNull { range ->
            val start = range.start.coerceIn(0, selectorText.length)
            val end = range.end.coerceIn(start, selectorText.length)
            selectorText.substring(start, end).trim().takeIf { fragment -> fragment.isNotEmpty() }
        }
        .distinct()
        .take(MATCH_FRAGMENT_LIMIT)

    /**
     * 生成节点在结果列表中的摘要文本。
     *
     * @return 节点摘要
     */
    private fun NodeSnapshot.toMatchRowText(): String {
        val shortName = name?.substringAfterLast('.')?.takeIf { it.isNotBlank() } ?: MATCH_NODE_FALLBACK_NAME
        val identity = attributes["vid"]?.takeIf { it.isNotBlank() }
            ?: attributes["id"]?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val text = attributes["text"]?.takeIf { it.isNotBlank() }?.let { value -> "text=\"" + value.take(MATCH_TEXT_LIMIT) + "\"" }
        val desc = attributes["desc"]?.takeIf { it.isNotBlank() }?.let { value -> "desc=\"" + value.take(MATCH_TEXT_LIMIT) + "\"" }
        val width = attributes["width"]?.takeIf { it.isNotBlank() }
        val height = attributes["height"]?.takeIf { it.isNotBlank() }
        val size = if (width != null && height != null) width + "x" + height else null
        return listOfNotNull(shortName, identity?.let { "#" + it }, text, desc, size).joinToString(" ")
    }

    /** 保存成功时用实际落盘草稿更新基准，并返回上一页。 */
    override fun onResult(result: Result<RuleDraft>) {
        showFormFeedback(
            result = result,
            success = RuleRes.string.rule_editor_rule_saved,
            failure = RuleRes.string.rule_editor_rule_save_failed,
        )
        if (result.isSuccess) onExit()
    }

    /**
     * 显式保存：读取最新正文、补默认名称并写回订阅。
     *
     * @param snapshot 校验通过的不可变草稿
     * @return 实际保存的规则草稿
     */
    override suspend fun persist(snapshot: RuleDraft): RuleDraft {
        val currentMeta = _meta.value
        val index = ruleIndex
        var savedDraft: RuleDraft? = null
        var savedGroup: GroupDraft? = null
        var savedIndex: Int? = null
        val result = subscriptionRepository.mutateSubscription(navKey.subscriptionId) { subscription ->
            val resolvedDraft = if (currentMeta.isNew) {
                snapshot.withDefaultName(subscription)
            } else {
                snapshot
            }
            val updated = RuleDraftMutations.upsertRule(
                subscription = subscription,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
                draft = resolvedDraft,
                ruleIndex = index,
                originalKey = currentMeta.originalKey,
            )
            val group = RuleDraftMutations.groupDraft(
                subscription = updated,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
            )
            val savedRules = group?.rules.orEmpty()
            val targetIndex = if (index == null) savedRules.lastIndex else index.coerceIn(0, savedRules.lastIndex)
            savedDraft = savedRules.getOrNull(targetIndex) ?: savedRules.lastOrNull()
            savedGroup = group
            savedIndex = targetIndex.takeIf { it >= 0 }
            updated
        }
        if (result !is SubscriptionImportResult.Success) {
            throw IllegalStateException("Failed to save rule: " + (result as? SubscriptionImportResult.Failure)?.detail)
        }
        val saved = savedDraft ?: throw IllegalStateException("Saved rule not found")
        val savedKey = saved.key?.trim()?.toIntOrNull()
        ruleIndex = savedIndex
        formState.group = savedGroup
        formState.originalKey = savedKey
        val savedRules = savedGroup?.rules.orEmpty()
        _meta.update { current ->
            current.copy(
                isNew = false,
                originalKey = savedKey,
                group = savedGroup,
                availablePreKeys = savedRules
                    .mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }
                    .filter { key -> key != savedKey },
            )
        }
        return saved
    }

    /**
     * 新建规则名称留空时补默认名称。
     *
     * @param subscription 最新订阅正文
     * @return 补全名称后的草稿
     */
    private fun RuleDraft.withDefaultName(subscription: RawSubscription): RuleDraft {
        if (!name.isNullOrBlank()) return this
        val existing = RuleDraftMutations.groupDraft(
            subscription = subscription,
            scope = navKey.scope,
            appId = navKey.appId,
            groupKey = navKey.groupKey,
        )?.rules?.map { rule -> rule.name }.orEmpty()
        val generated = RuleDraftNaming.nextName(
            format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_default_rule_name, index) },
            existing = existing,
        )
        return copy(name = generated)
    }

    /** 读取当前已安装应用映射，按名称排序。 */
    private fun currentInstalledApps(): List<InstalledAppRow> =
        AppInfoRepository.appInfoMapFlow.value.toInstalledApps()

    /** 把应用信息映射转换为已安装应用行。 */
    private fun Map<String, com.joker.defthand.core.model.entity.AppInfo>.toInstalledApps(): List<InstalledAppRow> =
        values.sortedBy { info -> info.name }.map { info -> InstalledAppRow(appId = info.id, name = info.name) }

    /** 规则草稿编辑：辅助任务运行期间拒绝修改，避免与异步结果交错。 */
    private fun updateDraft(transform: (RuleDraft) -> RuleDraft) {
        if (actionRunning.value) return
        form.update(transform(draft.value))
    }

    /** 修改文本字段。 */
    fun onTextChange(field: RuleTextField, value: String) {
        updateDraft { current -> field.applyTo(current, value) }
    }

    /** 修改继承数值字段。 */
    fun onInheritNumberChange(field: RuleInheritNumberField, value: String) {
        updateDraft { current -> field.applyTo(current, value) }
    }

    /** 修改继承开关字段。 */
    fun onInheritSwitchChange(field: RuleInheritSwitchField, value: Boolean?) {
        updateDraft { current -> field.applyTo(current, value) }
    }

    /** 修改应用例外覆盖开关。 */
    fun onAppsOverrideChange(override: Boolean) {
        updateDraft { current -> current.copy(apps = if (override) emptyList() else null) }
    }

    /** 添加应用例外，重复包名不追加。 */
    fun onAppExceptionAdd(appId: String) {
        updateDraft { current ->
            if (current.apps?.any { it.id == appId } == true) {
                current
            } else {
                current.copy(apps = current.apps.orEmpty() + GlobalAppDraft(id = appId))
            }
        }
    }

    /** 移除应用例外。 */
    fun onAppExceptionRemove(appId: String) {
        updateDraft { current ->
            current.copy(apps = current.apps?.filterNot { it.id == appId })
        }
    }

    /** 修改执行动作。 */
    fun onActionChange(action: String) {
        updateDraft { current -> current.copy(action = action) }
    }

    /** 启用或停用坐标点击；启用时使用默认位置。 */
    fun onPositionEnabledChange(enabled: Boolean) {
        updateDraft { current ->
            current.copy(position = if (enabled) current.position ?: defaultPosition() else null)
        }
    }

    /** 修改坐标表达式。 */
    fun onPositionChange(position: PositionDraft) {
        updateDraft { current -> current.copy(position = position) }
    }

    /** 启用或停用滑动；停用时清空参数。 */
    fun onSwipeEnabledChange(enabled: Boolean) {
        updateDraft { current -> if (enabled) current else current.copy(swipeArg = null) }
    }

    /** 修改滑动参数。 */
    fun onSwipeChange(swipeArg: SwipeDraft) {
        updateDraft { current -> current.copy(swipeArg = swipeArg) }
    }

    /** 修改选择器列表。 */
    fun onSelectorChange(field: RuleSelectorField, values: List<String>) {
        updateDraft { current -> field.applyTo(current, values) }
    }

    /** 修改前置规则键列表。 */
    fun onPreKeysChange(values: List<String>) {
        updateDraft { current -> current.copy(preKeys = values) }
    }

    /** 修改列表字段；传空表示恢复继承规则组。 */
    fun onListChange(field: RuleListField, values: List<String>?) {
        updateDraft { current -> field.applyTo(current, values) }
    }

    /** 修改版本号匹配器。 */
    fun onVersionCodeChange(value: IntMatcherDraft?) {
        updateDraft { current -> current.copy(versionCode = value) }
    }

    /** 修改版本名匹配器。 */
    fun onVersionNameChange(value: StringMatcherDraft?) {
        updateDraft { current -> current.copy(versionName = value) }
    }

    /** 默认坐标点击位置：横向 90%、纵向 10%。 */
    private fun defaultPosition(): PositionDraft = PositionDraft(
        left = "width * " + formatPercent(0.9f),
        top = "height * " + formatPercent(0.1f),
    )

    /**
     * 创建 ViewModel 实例的辅助工厂。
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
        fun create(navKey: RuleRoutes.RuleEditorRule): RuleEditorRuleViewModel
    }

    companion object {
        /** 无订阅者时保留状态流的超时时间。 */
        private const val STOP_TIMEOUT_MILLIS = 5000L

        /** 试匹配节点树最多展示的行数。 */
        private const val MATCH_ROW_LIMIT = 60

        /** 试匹配最多展示的命中片段数。 */
        private const val MATCH_FRAGMENT_LIMIT = 5

        /** 节点摘要中文本的最大长度。 */
        private const val MATCH_TEXT_LIMIT = 24

        /** 节点缺少类名时的回退名称。 */
        private const val MATCH_NODE_FALLBACK_NAME = "node"
    }
}

/**
 * 解析校验问题文案，先把标签引用解析成当前语言文本。
 *
 * @return 当前语言下的完整文案
 */
private fun com.joker.defthand.feature.rule.api.model.RuleEditorIssue.resolveMessage(): String {
    val resolvedArgs = formatArgs.map { arg ->
        if (arg is RuleEditorLabelRef) {
            AppDialogState.resolveString(arg.labelResId, *arg.args.toTypedArray())
        } else {
            arg
        }
    }.toTypedArray()
    return AppDialogState.resolveString(messageResId, *resolvedArgs)
}
