package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorAutoSaver
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.rule.RuleSelectorAuthoring
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleInheritSwitchField
import com.joker.defthand.feature.rule.api.model.RuleListField
import com.joker.defthand.feature.rule.api.model.RuleSelectorField
import com.joker.defthand.feature.rule.api.model.RuleTextField
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SwipeDraft
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotMatcher
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.rule.api.snapshot.flatten
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringSuggestion
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorSnapshotOption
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
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑页 ViewModel
 *
 * 规则草稿与所属规则组草稿一起加载：规则级的可继承字段需要展示「跟随规则组」时的实际取值，
 * 只加载规则本身无法告诉用户跟随到了什么。保存与删除都走「读取最新正文 → 变换 → 写回」的原子入口。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorRuleViewModel.Factory::class)
class RuleEditorRuleViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditorRule,
    private val subscriptionRepository: SubscriptionRepository,
    private val ruleSnapshotRepository: RuleSnapshotRepository,
    private val aiEngineProvider: AiEngineProvider,
    @ApplicationScope applicationScope: CoroutineScope,
) : BaseViewModel() {

    /**
     * 自动保存调度器。
     *
     * 编辑模式不提供保存按钮，字段改动直接落盘；输入按去抖窗口合并。
     */

    private val autoSaver = RuleEditorAutoSaver(
        scope = applicationScope,
        commit = ::commitDraft,
    )

    /**
     * 规则编辑会话。
     *
     * @param draft 规则草稿，为空表示尚未加载
     * @param group 所属规则组草稿
     * @param missing 目标规则是否已不存在
     * @author Joker.X
     */
    private data class RuleSession(
        val draft: RuleDraft? = null,
        val group: GroupDraft? = null,
        val missing: Boolean = false,
        /** 已落盘的规则下标；新建规则首次提交后填入，之后的提交都按它更新同一条规则。 */
        val committedIndex: Int? = null,
        /** 已落盘的规则键，用于在下标偏移时校验目标规则。 */
        val committedKey: Int? = null,
    )

    /** 编辑会话可变状态源。 */
    private val session = MutableStateFlow(RuleSession())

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

    /** AI 写选择器状态：生成中标记、候选与提示文案。 */
    private val authoring = MutableStateFlow(RuleEditorAuthoringUiState())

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
        // 组合过程包含选择器解析、同作用域兄弟键遍历与已安装应用映射，放到默认调度器执行，避免卡住主线程
        .flowOn(Dispatchers.Default)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = RuleEditorMatchUiState(),
    )

    /** 页面状态：编辑会话 + 订阅索引。 */
    val uiState: StateFlow<RuleEditorRuleUiState> = combine(
        session,
        subscriptionRepository.observeSubsEntries(),
        AppInfoRepository.appInfoMapFlow,
    ) { current, entries, appInfoMap ->
        buildState(current, entries, appInfoMap)
    }
        // 草稿校验要解析整组选择器，放到默认调度器执行，避免卡住主线程
        .flowOn(Dispatchers.Default)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = RuleEditorRuleUiState(
            isNew = navKey.ruleIndex == null,
            scope = navKey.scope,
            appId = navKey.appId,
            groupKey = navKey.groupKey,
        ),
    )

    init {
        loadDraft()
        observeSnapshots()
    }

    /**
     * 观察快照列表。
     *
     * 试匹配需要按时间倒序的快照列表，且采集新快照后应当立即出现在选择器里。
     *
     * @author Joker.X
     */
    private fun observeSnapshots() {
        viewModelScope.launch {
            ruleSnapshotRepository.observeSnapshots().collect { rows -> snapshotRows.value = rows }
        }
    }

    /**
     * 读取一次订阅正文并定位目标规则。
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
            val group = RuleDraftMutations.groupDraft(
                subscription = subscription,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
            )
            if (group == null) {
                session.update { it.copy(missing = true) }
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
                session.update { it.copy(missing = true) }
                return@launch
            }
            session.update { it.copy(draft = draft, group = group, missing = false) }
        }
    }

    /**
     * 构造新建规则的初始草稿。
     *
     * 规则键在此刻预分配并展示，用户也可以手动改写；动作未声明时按节点点击处理，不写入字段。
     *
     * @param group 所属规则组草稿
     * @return 规则草稿
     * @author Joker.X
     */
    private fun newRuleDraft(group: GroupDraft): RuleDraft {
        val newKey = (group.rules.mapNotNull { it.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
        return RuleDraft(scope = navKey.scope, key = newKey.toString())
    }

    /**
     * 组装页面状态。
     *
     * @param current 编辑会话
     * @param entries 订阅索引与正文
     * @return 页面状态
     * @author Joker.X
     */
    private fun buildState(
        current: RuleSession,
        entries: List<RuleSubsViewEntry>,
        appInfoMap: Map<String, com.joker.defthand.core.model.entity.AppInfo>,
    ): RuleEditorRuleUiState {
        val draft = current.draft
        val group = current.group
        if (draft == null || group == null) {
            return RuleEditorRuleUiState(
                isNew = navKey.ruleIndex == null,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
                missing = current.missing,
            )
        }
        val subscription = entries.firstOrNull { it.subsItem.id == navKey.subscriptionId }?.subscription
        // 规则下标可能因为规则组页的删除而偏移，原始键用于保存时校验下标是否仍指向同一条规则
        val originalKey = navKey.ruleIndex
            ?.let { index -> group.rules.getOrNull(index)?.key?.trim()?.toIntOrNull() }
        // 前置候选键取同组规则：规则组页可能刚增删过规则，因此优先用最新正文里的规则列表，
        // 取不到（例如正文尚未包含该组）时退回会话内的规则组。
        val latestRules = subscription
            ?.let { entry -> RuleDraftMutations.groupDraft(entry, navKey.scope, navKey.appId, navKey.groupKey) }
            ?.rules
            ?: group.rules
        val availablePreKeys = latestRules
            .mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }
            .filter { key -> key != originalKey }
        return RuleEditorRuleUiState(
            loaded = true,
            missing = current.missing,
            isNew = navKey.ruleIndex == null,
            scope = navKey.scope,
            appId = navKey.appId,
            groupKey = navKey.groupKey,
            groupName = group.name,
            originalIndex = navKey.ruleIndex,
            originalKey = originalKey,
            draft = draft,
            group = group,
            validation = RuleDraftValidator.validateRule(
                draft = draft,
                group = group,
                originalKey = originalKey,
            ),
            availablePreKeys = availablePreKeys,
            installedApps = appInfoMap.values
                .sortedBy { info -> info.name }
                .map { info -> InstalledAppRow(appId = info.id, name = info.name) },
            authoring = authoring.value,
        )
    }
    /**
     * 用当前选择器在选中的快照上试匹配。
     *
     * 未选择快照时默认用最近一次采集；快照缺少全保真节点数据（旧格式）时给出明确提示，
     * 而不是静默返回未命中。
     *
     * @param selectorText 选择器文本
     * @author Joker.X
     */
    /**
     * 采集当前页面快照。
     *
     * 选择器只能在真实节点上验证，因此编辑选择器时就要能就地采集，不必先去规则设置里绕一圈。
     *
     * @author Joker.X
     */
    fun onCaptureSnapshot() {
        viewModelScope.launch {
            val captured = ruleSnapshotRepository.capture()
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
     * 模型给出的候选会**在本地用同一份快照验证**，只有命中该节点的才会回到页面。
     *
     * @param nodeIndex 目标节点在快照前序遍历里的下标
     * @param intent 用户对目标的自然语言描述
     * @author Joker.X
     */
    fun onAuthorSelectorForNode(nodeIndex: Int, intent: String) {
        viewModelScope.launch {
            authoring.update {
                it.copy(running = true, targetNodeIndex = nodeIndex, suggestions = emptyList(), message = null)
            }
            val rows = snapshotRows.value
            val row = rows.firstOrNull { it.id == matchSession.value.selectedSnapshotId } ?: rows.firstOrNull()
            val root = row?.nodeSnapshot()
            val target = root?.flatten()?.getOrNull(nodeIndex)?.first
            if (root == null || target == null) {
                authoring.update { it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_snapshot)) }
                return@launch
            }
            generateForTarget(root, target, intent)
            val draft = session.value.draft
            val outcome = RuleSelectorAuthoring.suggest(
                engineProvider = aiEngineProvider,
                root = root,
                target = target,
                intent = intent,
                existingSelectors = draft?.let { value -> value.matches + value.anyMatches }.orEmpty(),
            )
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
    }

    /**
     * 用关键词定位目标节点并让 AI 写选择器。
     *
     * 面向"说不出节点属性、只说得清想要什么"的用户：在最近一次快照里按关键词找节点，
     * 找到后与手选节点走同一条生成与验证链路。
     *
     * @param keyword 关键词或目标描述
     * @author Joker.X
     */
    fun onAuthorSelectorByKeyword(keyword: String) {
        viewModelScope.launch {
            authoring.update {
                it.copy(running = true, targetNodeIndex = null, targetText = null, suggestions = emptyList(), message = null)
            }
            val rows = snapshotRows.value
            val row = rows.firstOrNull { it.id == matchSession.value.selectedSnapshotId } ?: rows.firstOrNull()
            val root = row?.nodeSnapshot()
            if (root == null) {
                authoring.update { it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_snapshot)) }
                return@launch
            }
            val target = RuleSelectorAuthoring.resolveTargetByKeyword(root, keyword)
            if (target == null) {
                authoring.update {
                    it.copy(running = false, message = resolveAuthoringMessage(RuleRes.string.rule_editor_ai_no_target, keyword))
                }
                return@launch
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
     * @author Joker.X
     */
    private suspend fun generateForTarget(
        root: NodeSnapshot,
        target: NodeSnapshot,
        intent: String,
    ) {
        authoring.update { it.copy(targetText = target.toAuthoringTargetText()) }
        val draft = session.value.draft
        val outcome = RuleSelectorAuthoring.suggest(
            engineProvider = aiEngineProvider,
            root = root,
            target = target,
            intent = intent,
            existingSelectors = draft?.let { value -> value.matches + value.anyMatches }.orEmpty(),
        )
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
     * @author Joker.X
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

    /**
     * 清理 AI 写选择器状态（候选已处理或用户取消）。
     *
     * @author Joker.X
     */
    fun onDismissAuthoring() {
        authoring.value = RuleEditorAuthoringUiState()
    }

    /**
     * 解析 AI 提示文案。
     *
     * 状态层不持有 Context，文案在 ViewModel 里解析后以字符串进入状态，页面只负责展示。
     *
     * @param resId 文案资源 ID
     * @param args 格式化参数
     * @return 当前语言下的文案
     * @author Joker.X
     */
    private fun resolveAuthoringMessage(resId: Int, vararg args: Any): String =
        AppDialogState.resolveString(resId, *args)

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
        viewModelScope.launch {
            matchSession.update { it.copy(running = true, selectedSnapshotId = target.id) }
            val node = target.nodeSnapshot()
            if (node == null) {
                // 旧格式快照没有全保真节点数据，无法离线匹配
                matchSession.update {
                    it.copy(running = false, hasResult = true, oldFormat = true, matchedCount = 0, rows = emptyList())
                }
                return@launch
            }
            val result = NodeSnapshotMatcher.match(node, selectorText)
            val matched = result.matchedNodes
            val flattened = node.flatten().take(MATCH_ROW_LIMIT)
            matchSession.update {
                it.copy(
                    running = false,
                    hasResult = true,
                    oldFormat = false,
                    matchedCount = matched.size,
                    fragments = matchedFragments(selectorText, result.matchedRanges),
                    rows = flattened.mapIndexed { index, (node, depth) ->
                        RuleEditorMatchRow(
                            index = index,
                            text = node.toMatchRowText(),
                            depth = depth,
                            matched = matched.any { target -> target === node },
                        )
                    },
                    truncated = node.flatten().size > MATCH_ROW_LIMIT,
                )
            }
        }
    }

    /**
     * 切换试匹配使用的快照。
     *
     * 切换后清空上一次结果，避免旧结果与新快照对不上。
     *
     * @param snapshotId 快照主键
     * @author Joker.X
     */
    fun onSelectSnapshot(snapshotId: Long) {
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

    /**
     * 关闭试匹配区域。
     *
     * @author Joker.X
     */
    fun onDismissMatch() {
        matchSession.value = MatchSession()
    }

    /**
     * 提取命中的选择器片段。
     *
     * 把命中单元的字符区间还原成原文片段，便于用户在长选择器里定位是哪一段命中了。
     *
     * @param selectorText 选择器原文
     * @param ranges 命中区间
     * @return 去重后的片段列表
     * @author Joker.X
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
     * 类名取短名，资源 ID 优先用短名，并附上文本、描述与尺寸，便于判断命中的是不是预期节点。
     *
     * @return 摘要文本
     * @author Joker.X
     */
    private fun NodeSnapshot.toMatchRowText(): String = buildString {
        append(name?.substringAfterLast('.') ?: MATCH_NODE_FALLBACK_NAME)
        (attributes["vid"] ?: attributes["id"]?.substringAfterLast('/'))?.let { id -> append(" #").append(id) }
        attributes["text"]?.let { text -> append(" text=\"").append(text.take(MATCH_TEXT_LIMIT)).append('"') }
        attributes["desc"]?.let { desc -> append(" desc=\"").append(desc.take(MATCH_TEXT_LIMIT)).append('"') }
        val width = attributes["width"]
        val height = attributes["height"]
        if (width != null && height != null) append(' ').append(width).append('x').append(height)
    }

    /**
     * 修改规则自身文本字段。
     *
     * @param field 目标字段
     * @param value 输入内容
     * @author Joker.X
     */
    fun onTextChange(field: RuleTextField, value: String) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 修改可继承数值字段，空文本表示重新跟随规则组。
     *
     * @param field 目标字段
     * @param value 输入内容
     * @author Joker.X
     */
    fun onInheritNumberChange(field: RuleInheritNumberField, value: String) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 修改可继承三态开关字段。
     *
     * @param field 目标字段
     * @param value 三态取值，null 表示跟随规则组
     * @author Joker.X
     */
    fun onInheritSwitchChange(field: RuleInheritSwitchField, value: Boolean?) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 启用或停用规则级应用例外覆盖。
     *
     * 规则级 `apps` 未声明时继承规则组；开启覆盖后写入空列表，表示显式覆盖为「无例外」。
     *
     * @param override 是否覆盖规则组的应用例外
     * @author Joker.X
     */
    fun onAppsOverrideChange(override: Boolean) {
        updateDraft { draft -> draft.copy(apps = if (override) emptyList() else null) }
    }

    /**
     * 新增规则级应用例外。
     *
     * gkd 的规则级应用例外没有 enable 语义，因此只维护包名与作用范围字段。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAppExceptionAdd(appId: String) {
        updateDraft { draft ->
            if (draft.apps?.any { it.id == appId } == true) {
                draft
            } else {
                draft.copy(apps = draft.apps.orEmpty() + GlobalAppDraft(id = appId))
            }
        }
    }

    /**
     * 删除规则级应用例外。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAppExceptionRemove(appId: String) {
        updateDraft { draft -> draft.copy(apps = draft.apps?.filterNot { it.id == appId }) }
    }

    /**
     * 修改动作名称。
     *
     * @param action 动作名称
     * @author Joker.X
     */
    fun onActionChange(action: String) {
        updateDraft { draft -> draft.copy(action = action) }
    }

    /**
     * 启用或停用坐标位置。
     *
     * 启用时给出一个靠近常见关闭按钮的默认位置，避免用户面对空表达式。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onPositionEnabledChange(enabled: Boolean) {
        updateDraft { draft ->
            draft.copy(
                position = if (enabled) {
                    draft.position ?: defaultPosition()
                } else {
                    null
                },
            )
        }
    }

    /**
     * 修改坐标位置。
     *
     * @param position 坐标草稿，为空表示停用
     * @author Joker.X
     */
    fun onPositionChange(position: PositionDraft?) {
        updateDraft { draft -> draft.copy(position = position) }
    }

    /**
     * 启用或停用滑动参数。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onSwipeEnabledChange(enabled: Boolean) {
        updateDraft { draft -> if (!enabled) draft.copy(swipeArg = null) else draft }
    }

    /**
     * 修改滑动参数。
     *
     * @param swipeArg 滑动参数草稿
     * @author Joker.X
     */
    fun onSwipeChange(swipeArg: SwipeDraft?) {
        updateDraft { draft -> draft.copy(swipeArg = swipeArg) }
    }

    /**
     * 修改选择器字段。
     *
     * @param field 目标字段
     * @param values 选择器列表
     * @author Joker.X
     */
    fun onSelectorChange(field: RuleSelectorField, values: List<String>) {
        updateDraft { draft -> field.applyTo(draft, values) }
    }

    /**
     * 修改前置键列表。
     *
     * @param preKeys 前置键文本列表
     * @author Joker.X
     */
    fun onPreKeysChange(preKeys: List<String>) {
        updateDraft { draft -> draft.copy(preKeys = preKeys) }
    }

    /**
     * 修改可继承列表字段。
     *
     * @param field 目标字段
     * @param values 列表取值，null 表示重新跟随规则组
     * @author Joker.X
     */
    fun onListChange(field: RuleListField, values: List<String>?) {
        updateDraft { draft -> field.applyTo(draft, values) }
    }

    /**
     * 修改版本号匹配器。
     *
     * @param matcher 匹配器草稿，为空表示重新跟随规则组
     * @author Joker.X
     */
    fun onVersionCodeChange(matcher: IntMatcherDraft?) {
        updateDraft { draft -> draft.copy(versionCode = matcher) }
    }

    /**
     * 修改版本名匹配器。
     *
     * @param matcher 匹配器草稿，为空表示重新跟随规则组
     * @author Joker.X
     */
    fun onVersionNameChange(matcher: StringMatcherDraft?) {
        updateDraft { draft -> draft.copy(versionName = matcher) }
    }

    /**
     * 保存规则。
     *
     * @author Joker.X
     */
    /**
     * 把当前草稿写回订阅正文。
     *
     * 存在阻断问题时跳过本次写盘：这类问题会让字段在落盘后被丢弃。
     * 新建规则时在写锁内确定下标与键，避免后续提交把同一条内容重复追加成多条规则。
     *
     * @author Joker.X
     */
    private suspend fun commitDraft() {
        val draft = session.value.draft ?: return
        // 新建规则如果什么都没填就不落盘：否则点进新建页再退出会在规则组里留下一条空规则
        if (navKey.ruleIndex == null && !draft.hasUserContent()) {
            return
        }
        subscriptionRepository.mutateSubscription(navKey.subscriptionId) { subscription ->
            val index = session.value.committedIndex ?: navKey.ruleIndex
            val originalKey = if (session.value.committedIndex != null) {
                session.value.committedKey
            } else {
                uiState.value.originalKey
            }
            // 所属规则组缺失时没有可写入的位置，直接跳过
            val group = session.value.group ?: return@mutateSubscription subscription
            // 首次创建且名称为空时补默认名：用户可能只填了执行动作、选择器或作用范围，
            // 留空的话规则在列表里只能看到「规则编号 N」（已经创建过的规则不补，允许主动清空）。
            // 首次创建且名称为空时补默认名；补名只作用于"写进文件"，不回写会话草稿（同组页原因）
            val resolvedDraft = if (index == null) draft.withDefaultName(subscription) else draft
            if (RuleDraftValidator.validateRule(
                    draft = resolvedDraft,
                    group = group,
                    originalKey = originalKey,
                ).hasBlockingIssue
            ) {
                return@mutateSubscription subscription
            }
            val result = RuleDraftMutations.upsertRule(
                subscription = subscription,
                scope = navKey.scope,
                appId = navKey.appId,
                groupKey = navKey.groupKey,
                draft = resolvedDraft,
                ruleIndex = index,
                originalKey = originalKey,
            )
            // 在写锁内记录落盘位置与实际写入的键：新建时键可能由引擎分配，
            // 后续提交必须按同一个键更新，否则会把已分配的键抹掉并让 preKeys 引用失效。
            val savedRules = RuleDraftMutations
                .groupDraft(result, navKey.scope, navKey.appId, navKey.groupKey)
                ?.rules
            val savedIndex = session.value.committedIndex ?: savedRules?.lastIndex
            if (savedIndex != null && session.value.committedIndex != savedIndex) {
                session.update {
                    it.copy(
                        committedIndex = savedIndex,
                        committedKey = savedRules?.getOrNull(savedIndex)?.key?.trim()?.toIntOrNull(),
                    )
                }
            }
            result
        }
    }

    /**
     * 给尚未命名的规则草稿补一个默认名称（只在首次创建前调用）。
     *
     * 序号在同一规则组内取最小未占用值，名称形如「规则 1」。
     *
     * @param subscription 当前订阅正文，用于读取同组已有规则名称
     * @return 补好名称的草稿；已有名称时原样返回
     * @author Joker.X
     */
    private fun RuleDraft.withDefaultName(subscription: RawSubscription): RuleDraft {
        if (!name.isNullOrBlank()) return this
        val existing = RuleDraftMutations
            .groupDraft(subscription, navKey.scope, navKey.appId, navKey.groupKey)
            ?.rules
            ?.map { rule -> rule.name }
            .orEmpty()
        return copy(
            name = RuleDraftNaming.nextName(
                format = { index ->
                    AppDialogState.resolveString(RuleRes.string.rule_editor_default_rule_name, index)
                },
                existing = existing,
            ),
        )
    }

    /**
     * 冲刷未落盘的改动，页面离开时调用。
     *
     * @author Joker.X
     */
    fun flushPendingChanges() {
        autoSaver.flush()
    }

    /**
     * 更新草稿。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private fun updateDraft(transform: (RuleDraft) -> RuleDraft) {
        session.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = transform(draft))
        }
        // 字段改动即时落盘：文本按去抖合并，其它操作同样走这一条路径
        autoSaver.schedule()
    }

    /**
     * 构造默认坐标。
     *
     * @return 坐标草稿
     * @author Joker.X
     */
    private fun defaultPosition(): PositionDraft = PositionDraft(
        left = "width * ${com.joker.defthand.feature.rule.api.model.formatPercent(0.9f)}",
        top = "height * ${com.joker.defthand.feature.rule.api.model.formatPercent(0.1f)}",
    )

    companion object {
        /** 页面离开后保留状态的时间，避免旋转屏幕重新读取订阅正文。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** 试匹配结果里最多展示的节点行数。 */
        private const val MATCH_ROW_LIMIT = 60

        /** 试匹配结果里最多展示的命中片段数。 */
        private const val MATCH_FRAGMENT_LIMIT = 5

        /** 节点摘要里文本与描述的最大长度。 */
        private const val MATCH_TEXT_LIMIT = 24

        /** 类名缺失时的兜底名称。 */
        private const val MATCH_NODE_FALLBACK_NAME = "node"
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
        fun create(navKey: RuleRoutes.RuleEditorRule): RuleEditorRuleViewModel
    }
}

/**
 * 判断规则草稿是否包含用户填写的内容。
 *
 * 用于拦住「点进新建规则页什么都没写就退出」的情况：这类草稿落盘只会产生一条没有名称、
 * 没有选择器、动作还是默认值的空规则。
 *
 * @return 有任何用户填写内容时返回 true
 * @author Joker.X
 */
private fun RuleDraft.hasUserContent(): Boolean =
    !name.isNullOrBlank() ||
        matches.isNotEmpty() ||
        anyMatches.isNotEmpty() ||
        excludeMatches.isNotEmpty() ||
        excludeAllMatches.isNotEmpty() ||
        preKeys.isNotEmpty() ||
        position != null ||
        swipeArg != null ||
        !apps.isNullOrEmpty() ||
        !activityIds.isNullOrEmpty() ||
        !excludeActivityIds.isNullOrEmpty() ||
        versionCode != null ||
        versionName != null ||
        listOf(
            action,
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
        ).any { !it.isNullOrBlank() } ||
        listOf(fastQuery, matchRoot, matchAnyApp, matchSystemApp, matchLauncher).any { it != null }
