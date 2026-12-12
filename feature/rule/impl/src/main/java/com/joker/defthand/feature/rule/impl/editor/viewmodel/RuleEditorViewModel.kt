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
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftConverter
import com.joker.defthand.feature.rule.impl.editor.domain.RuleAiAuthoringSession
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorAutoSaver
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑模式主页 ViewModel
 *
 * 承担订阅元信息与规则类别的编辑，以及全局与应用规则组的浏览入口。
 *
 * 草稿与规则组列表刻意来自不同数据源：
 * 草稿只在进入页面时通过 [SubscriptionRepository.getSubscription] 读取一次，
 * 避免用户在输入名称时被订阅索引变化触发的重新读取覆盖；规则组列表订阅订阅索引，
 * 从规则组编辑页保存返回后会自动刷新。
 *
 * @param navKey 导航参数
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorViewModel.Factory::class)
class RuleEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditor,
    private val subscriptionRepository: SubscriptionRepository,
    private val ruleSnapshotRepository: RuleSnapshotRepository,
    private val aiEngineProvider: AiEngineProvider,
    @ApplicationScope applicationScope: CoroutineScope,
) : BaseViewModel() {

    /**
     * 自动保存调度器。
     *
     * 编辑模式不提供保存按钮，订阅信息与类别的改动都直接落盘；输入按去抖窗口合并。
     */
    private val autoSaver = RuleEditorAutoSaver(
        scope = applicationScope,
        commit = ::commitDraft,
    )

    /**
     * 编辑会话状态。
     *
     * @param subscriptionId 目标订阅 ID，新建订阅在首次保存后才有值
     * @param draft 订阅草稿，为空表示尚未加载
     * @param remoteNoticeShown 远程订阅提示是否已展示
     * @author Joker.X
     */
    private data class EditorSession(
        val subscriptionId: Long?,
        val draft: SubscriptionDraft? = null,
        /** 进入页面时的初始草稿：用于判断"新建订阅到底有没有被改过"，避免把默认值当成用户输入 */
        val initialDraft: SubscriptionDraft? = null,
        val remoteNoticeShown: Boolean = false,
    )

    /** 编辑会话可变状态源。 */
    private val session = MutableStateFlow(EditorSession(subscriptionId = navKey.subscriptionId))

    /** 订阅编辑页的 AI 写规则会话：三个编辑页共用同一套"取快照→找目标→生成→验证"逻辑 */
    private val aiSession = RuleAiAuthoringSession(aiEngineProvider, ruleSnapshotRepository)

    /** 对外暴露的 AI 写规则状态 */
    val aiAuthoring: StateFlow<RuleEditorAuthoringUiState> = aiSession.state


    /** 订阅索引与正文，仅用于规则组列表与远程订阅判定。 */
    private val subsEntries = subscriptionRepository.observeSubsEntries()

    /** 页面状态：编辑会话 + 订阅索引 + 应用名称。 */
    val uiState: StateFlow<RuleEditorUiState> = combine(
        session,
        subsEntries,
        AppInfoRepository.appInfoMapFlow,
    ) { current, entries, appInfoMap ->
        buildState(current, entries, appInfoMap)
    }
        // 组合过程包含选择器解析、同作用域兄弟键遍历与已安装应用映射，放到默认调度器执行，避免卡住主线程
        .flowOn(Dispatchers.Default)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = RuleEditorUiState(),
    )

    init {
        loadDraft()
    }

    /**
     * 读取一次订阅正文并转为草稿。
     *
     * @author Joker.X
     */
    private fun loadDraft() {
        viewModelScope.launch {
            val id = navKey.subscriptionId
            val subscription = id?.let { subscriptionRepository.getSubscription(it) }
            if (id != null && subscription == null) {
                AppSnackbar.show(RuleRes.string.rule_editor_load_failed)
            }
            session.update { current ->
                val loaded = subscription?.let { RuleDraftConverter.toSubscriptionDraft(it) }
                    ?: SubscriptionDraft(version = DEFAULT_VERSION)
                current.copy(draft = loaded, initialDraft = loaded)
            }
        }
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
        current: EditorSession,
        entries: List<RuleSubsViewEntry>,
        appInfoMap: Map<String, AppInfo>,
    ): RuleEditorUiState {
        val draft = current.draft ?: return RuleEditorUiState()
        val subscription = entries.firstOrNull { it.subsItem.id == current.subscriptionId }?.subscription
        val applied = subscription?.let { RuleDraftConverter.applySubscriptionDraft(it, draft) }
        return RuleEditorUiState(
            loaded = true,
            isNew = current.subscriptionId == null,
            isRemote = subscription.isRemote(),
            draft = draft,
            validation = RuleDraftValidator.validateSubscription(draft),
            remoteNoticeShown = current.remoteNoticeShown,
            globalGroups = subscription?.globalGroups.orEmpty().map { group ->
                RuleEditorGroupRow(
                    scope = RuleGroupScope.Global,
                    appId = null,
                    groupKey = group.key,
                    name = group.name,
                    desc = group.desc,
                    ruleCount = group.rules.size,
                    valid = group.valid,
                )
            },
            apps = subscription?.apps.orEmpty().map { app ->
                RuleEditorAppRow(
                    appId = app.id,
                    appName = appInfoMap[app.id]?.name,
                    groups = app.groups.map { group ->
                        RuleEditorGroupRow(
                            scope = RuleGroupScope.App,
                            appId = app.id,
                            groupKey = group.key,
                            name = group.name,
                            desc = group.desc,
                            ruleCount = group.rules.size,
                                    valid = group.valid,
                        )
                    },
                )
            },
            groupCount = subscription?.groupsSize ?: 0,
            ruleCount = subscription?.rulesSize ?: 0,
            installedApps = appInfoMap.values
                .sortedBy { info -> info.name }
                .map { info -> InstalledAppRow(appId = info.id, name = info.name) },
            categories = draft.categories.map { category ->
                val counts = countByPrefix(subscription, category.name)
                RuleEditorCategoryRow(
                    key = category.key?.trim()?.toIntOrNull() ?: -1,
                    name = category.name,
                    desc = category.desc,
                    groupCount = counts.first,
                    appCount = counts.second,
                )
            },
        )
    }

    /**
     * 按名称前缀统计规则组与应用数量。
     *
     * 类别只归类应用规则组，全局规则组不参与归类，与 gkd 的归类实现保持一致。
     *
     * @param subscription 订阅正文，为空时返回零
     * @param prefix 类别名称
     * @return 规则组数量与应用数量
     * @author Joker.X
     */
    private fun countByPrefix(subscription: RawSubscription?, prefix: String): Pair<Int, Int> {
        if (subscription == null || prefix.isBlank()) return 0 to 0
        val matched = subscription.apps.mapNotNull { app ->
            app.groups.filter { it.name.startsWith(prefix) }.takeIf { it.isNotEmpty() }
        }
        return matched.sumOf { it.size } to matched.size
    }

    /**
     * 修改订阅信息字段。
     *
     * @param field 目标字段
     * @param value 输入内容
     * @author Joker.X
     */
    fun onFieldChange(field: SubscriptionInfoField, value: String) {
        updateDraft { draft -> field.applyTo(draft, value) }
    }

    /**
     * 新增规则类别。
     *
     * @param name 类别名称
     * @param keyText 类别键文本，为空时自动分配
     * @author Joker.X
     */
    fun onAddCategory(name: String, keyText: String) {
        updateDraft { draft ->
            val key = keyText.trim().toIntOrNull() ?: nextCategoryKey(draft.categories)
            // 名称留空时补默认名：用户可能只填了编号，之前这里直接忽略，表现为"点了确定没反应"
            val resolvedName = name.trim().ifEmpty {
                RuleDraftNaming.nextName(
                    format = { index ->
                        AppDialogState.resolveString(RuleRes.string.rule_editor_default_category_name, index)
                    },
                    existing = draft.categories.map { category -> category.name },
                )
            }
            draft.copy(categories = draft.categories + CategoryDraft(key = key.toString(), name = resolvedName))
        }
    }

    /**
     * 更新规则类别。
     *
     * @param originalKey 编辑前的类别键，用于定位
     * @param name 类别名称
     * @param keyText 类别键文本
     * @param enable 类别启用状态
     * @author Joker.X
     */
    fun onUpdateCategory(originalKey: Int, name: String, keyText: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updateDraft { draft ->
            draft.copy(
                categories = draft.categories.map { category ->
                    if (category.key?.trim()?.toIntOrNull() != originalKey) {
                        category
                    } else {
                        category.copy(key = keyText.trim().ifEmpty { originalKey.toString() }, name = trimmed)
                    }
                },
            )
        }
    }

    /**
     * 删除规则类别。
     *
     * @param key 类别键
     * @author Joker.X
     */
    fun onDeleteCategory(key: Int) {
        updateDraft { draft ->
            draft.copy(categories = draft.categories.filterNot { it.key?.trim()?.toIntOrNull() == key })
        }
    }

    /**
     * 切换规则类别的内置启用标记。
     *
     * @param key 类别键
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleCategory(key: Int, enable: Boolean) {
        updateDraft { draft ->
            draft.copy(
                categories = draft.categories.map { category ->
                    if (category.key?.trim()?.toIntOrNull() == key) {
                        category.copy(enable = enable)
                    } else {
                        category
                    }
                },
            )
        }
    }

    /**
     * 保存订阅信息与规则类别。
     *
     * 新建订阅在首次保存时分配负数 ID 并立即落盘，之后沿用同一个 ID。
     *
     * @author Joker.X
     */
    private suspend fun commitDraft() {
        val draft = session.value.draft ?: return
        // 新建订阅没被改动过就不落盘：否则点进新建页再退出会留下一条空订阅。
        // 这里与「初始草稿」比较而不是判断"字段是否非空"——新草稿自带 version 默认值，
        // 用字段非空判断会把默认值当成用户输入，导致依然落盘（实测踩到）。
        // 已有订阅不受此守卫影响，允许把字段清空后保存。
        if (session.value.subscriptionId == null && draft == session.value.initialDraft) {
            return
        }
        if (RuleDraftValidator.validateSubscription(draft).hasBlockingIssue) {
            return
        }
        val id = session.value.subscriptionId
        if (id == null) {
            // 新建订阅：首次保存分配本地 ID 并立即落盘，之后沿用同一个 ID
            ensureSubscriptionId()
            return
        }
        val existing = subscriptionRepository.getSubscription(id) ?: return
        val result = subscriptionRepository.updateSubscription(
            RuleDraftConverter.applySubscriptionDraft(existing, draft),
        )
        if (result is SubscriptionImportResult.Failure) {
            AppSnackbar.show(RuleRes.string.rule_editor_save_failed)
        }
    }

    /**
     * 确保订阅已落库并返回可写入的订阅标识。
     *
     * 新建订阅在第一次写入前并不存在：任何写入（添加应用、新建规则组、进入应用页）都必须先按当前草稿
     * 把它落盘并拿到标识，否则这些操作会在没有目标时静默失效。
     *
     * @return 订阅标识，落盘失败时返回空
     * @author Joker.X
     */
    private suspend fun ensureSubscriptionId(): Long? {
        session.value.subscriptionId?.let { return it }
        val draft = session.value.draft ?: return null
        // 首次创建时补一个默认名称：用户可能只填了版本号、作者或类别就来保存，
        // 留空的话列表里只能看到一条没有名字的订阅。
        // 补默认名只作用于"写进文件"：不回写会话草稿，否则输入框会在用户打字期间被塞进默认值，
        // 接着输入就会得到「全MAESTRO-xx局规则组 1」这种混串（实测踩到）。重新进入页面时字段会从文件读到该名称。
        val named = draft.withDefaultName()
        val targetId = subscriptionRepository.nextLocalSubscriptionId()
        val result = subscriptionRepository.updateSubscription(
            RuleDraftConverter.newSubscriptionFrom(named, targetId),
        )
        if (result !is SubscriptionImportResult.Success) {
            AppSnackbar.show(RuleRes.string.rule_editor_save_failed)
            return null
        }
        // 只回填订阅标识：草稿是用户正在编辑的内容，写盘期间的回写会把刚输入的字符回滚
        session.update { it.copy(subscriptionId = targetId) }
        return targetId
    }

    /**
     * 给尚未命名的订阅草稿补一个默认名称。
     *
     * 只在**首次创建**前调用：已经创建过的订阅即使名称被用户清空也不再自动补，避免"清不掉"。
     *
     * @return 补好名称的草稿；已有名称时原样返回
     * @author Joker.X
     */
    private suspend fun SubscriptionDraft.withDefaultName(): SubscriptionDraft {
        if (name.isNotBlank()) return this
        val existing = subscriptionRepository.observeSubsEntries()
            .first()
            .mapNotNull { entry -> entry.subscription?.name }
        return copy(
            name = RuleDraftNaming.nextName(
                format = { index ->
                    AppDialogState.resolveString(RuleRes.string.rule_editor_default_subscription_name, index)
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
     * 删除规则组。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onDeleteGroup(row: RuleEditorGroupRow) {
        mutateSubscription { subscription ->
            RuleDraftMutations.removeGroup(
                subscription = subscription,
                scope = row.scope,
                appId = row.appId,
                groupKey = row.groupKey,
            )
        }
    }

    /**
     * 打开规则组编辑页。
     *
     * @param row 目标规则组
     * @author Joker.X
     */
    fun onOpenGroup(row: RuleEditorGroupRow) {
        viewModelScope.launch {
            val subscriptionId = ensureSubscriptionId() ?: return@launch
            RuleNavigator.toRuleEditorGroup(
                subscriptionId = subscriptionId,
                scope = row.scope,
                appId = row.appId,
                groupKey = row.groupKey,
            )
        }
    }

    /**
     * 新建全局规则组。
     *
     * @author Joker.X
     */
    /**
     * 让 AI 按关键词写一条规则。
     *
     * 订阅编辑页没有"当前规则组"上下文，因此这里只负责生成与验证；确认后由 [onApplyAiSelector]
     * 新建一个「AI 规则组」承载，既自包含又便于用户整组撤销。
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
     * 更新 AI 对话输入框内容。
     *
     * @param text 输入内容
     * @author Joker.X
     */
    fun onAiInputChange(text: String) {
        aiSession.onInputChange(text)
    }

    /**
     * 发送一句需求（留空表示让 AI 自己挑目标）。
     *
     * @param text 用户输入
     * @author Joker.X
     */
    fun onAiSend(text: String) {
        viewModelScope.launch {
            aiSession.send(text = text)
        }
    }

    /**
     * 采集当前页面快照，供选择器验证使用。
     *
     * @author Joker.X
     */
    fun onCaptureAiSnapshot() {
        viewModelScope.launch {
            aiSession.capture()
        }
    }

    /**
     * 应用 AI 给出的选择器：新建「AI 规则组 N」并把规则放进去。
     *
     * @param selector 已验证的选择器
     * @author Joker.X
     */
    fun onApplyAiSelector(selector: String) {
        viewModelScope.launch {
            val existingNames = subscriptionRepository.getSubscription(navKey.subscriptionId ?: -1L)
                ?.globalGroups
                ?.mapNotNull { group -> group.name }
                .orEmpty()
            val groupName = RuleDraftNaming.nextName(
                format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_ai_group_name, index) },
                existing = existingNames,
            )
            val ruleName = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_rule_name, 1)
            mutateSubscription { subscription ->
                val group = GroupDraft(
                    scope = RuleGroupScope.Global,
                    name = groupName,
                    rules = listOf(
                        RuleDraft(
                            scope = RuleGroupScope.Global,
                            key = "0",
                            name = ruleName,
                            matches = listOf(selector),
                        ),
                    ),
                )
                RuleDraftMutations.upsertGroup(subscription, group, originalKey = null, includeRules = true)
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

    fun onAddGlobalGroup() {
        viewModelScope.launch {
            // 新建订阅时先落库，否则跳转会因为没有订阅标识而直接返回
            val subscriptionId = ensureSubscriptionId() ?: return@launch
            RuleNavigator.toRuleEditorGroup(
                subscriptionId = subscriptionId,
                scope = RuleGroupScope.Global,
            )
        }
    }

    /**
     * 为指定应用新建规则组。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onAddAppGroup(appId: String) {
        viewModelScope.launch {
            val subscriptionId = ensureSubscriptionId() ?: return@launch
            RuleNavigator.toRuleEditorGroup(
                subscriptionId = subscriptionId,
                scope = RuleGroupScope.App,
                appId = appId,
            )
        }
    }

    /**
     * 新增或修改应用。
     *
     * @param originalAppId 编辑前的应用包名，新增时为 null
     * @param appId 新的应用包名
     * @param name 应用名称，为空表示未填写
     * @author Joker.X
     */
    fun onUpsertApp(originalAppId: String?, appId: String, name: String?) {
        mutateSubscription { subscription ->
            RuleDraftMutations.upsertApp(
                subscription = subscription,
                originalAppId = originalAppId,
                appId = appId,
                name = name,
            )
        }
    }

    /**
     * 删除应用及其全部规则组。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onDeleteApp(appId: String) {
        mutateSubscription { subscription -> RuleDraftMutations.removeApp(subscription, appId) }
    }

    /**
     * 进入应用编辑页。
     *
     * 应用是规则组的上一层容器，进入应用页后再管理它的规则组。
     *
     * @param appId 应用包名
     * @author Joker.X
     */
    fun onOpenApp(appId: String) {
        viewModelScope.launch {
            val subscriptionId = ensureSubscriptionId() ?: return@launch
            RuleNavigator.toRuleEditorApp(
                subscriptionId = subscriptionId,
                appId = appId,
            )
        }
    }

    /**
     * 复制规则组。
     *
     * @param row 目标规则组
     * @param copiedName 复制体的规则组名，由页面按当前语言生成
     * @author Joker.X
     */
    fun onDuplicateGroup(row: RuleEditorGroupRow, copiedName: String?) {
        mutateSubscription { subscription ->
            RuleDraftMutations.duplicateGroup(
                subscription = subscription,
                scope = row.scope,
                appId = row.appId,
                groupKey = row.groupKey,
                copiedName = copiedName,
            )
        }
    }

    /**
     * 关闭远程订阅提示。
     *
     * @author Joker.X
     */
    fun onRemoteNoticeShown() {
        session.update { it.copy(remoteNoticeShown = true) }
    }

    /**
     * 更新草稿。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private fun updateDraft(transform: (SubscriptionDraft) -> SubscriptionDraft) {
        session.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = transform(draft))
        }
        // 字段改动即时落盘：文本按去抖合并，类别增删同样走这一条路径
        autoSaver.schedule()
    }

    /**
     * 以「读取最新正文 → 变换 → 写回」方式修改订阅正文。
     *
     * @param transform 正文变换
     * @author Joker.X
     */
    private fun mutateSubscription(transform: (RawSubscription) -> RawSubscription) {
        viewModelScope.launch {
            // 新建订阅时先落库拿到标识，否则「添加应用」这类操作会没有目标而静默失效
            val id = ensureSubscriptionId() ?: return@launch
            val result = subscriptionRepository.mutateSubscription(id, transform)
            if (result is SubscriptionImportResult.Failure) {
                AppSnackbar.show(RuleRes.string.rule_editor_save_failed)
            }
        }
    }

    companion object {
        /** 页面离开后保留状态的时间，避免旋转屏幕重新读取订阅正文。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** 新建订阅的缺省版本号。 */
        private const val DEFAULT_VERSION = "1"

        /**
         * 分配下一个类别键。
         *
         * @param categories 现有类别
         * @return 未被占用的类别键
         * @author Joker.X
         */
        private fun nextCategoryKey(categories: List<CategoryDraft>): Int =
            (categories.mapNotNull { it.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
    }

    /**
     * 判断订阅是否来自远程。
     *
     * 带来源地址或版本检查地址的订阅会被订阅更新流程覆盖，编辑前需要提示用户。
     *
     * @return 远程订阅返回 true
     * @author Joker.X
     */
    private fun RawSubscription?.isRemote(): Boolean {
        val subscription = this ?: return false
        return !subscription.updateUrl.isNullOrBlank() || !subscription.checkUpdateUrl.isNullOrBlank()
    }

    /**
     * 把读取失败原因映射为用户可读文案。
     *
     * @return 文案资源 ID
     * @author Joker.X
     */
    private fun SubscriptionImportResult.FailureReason.messageResId(): Int = when (this) {
        SubscriptionImportResult.FailureReason.ReadFile -> RuleRes.string.rule_subs_import_fail_read
        SubscriptionImportResult.FailureReason.EmptyFile -> RuleRes.string.rule_subs_import_fail_empty
        SubscriptionImportResult.FailureReason.Parse -> RuleRes.string.rule_subs_import_fail_parse
        SubscriptionImportResult.FailureReason.Save -> RuleRes.string.rule_subs_import_fail_save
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
        fun create(navKey: RuleRoutes.RuleEditor): RuleEditorViewModel
    }
}

