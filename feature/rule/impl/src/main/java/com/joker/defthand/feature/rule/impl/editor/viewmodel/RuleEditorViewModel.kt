package com.joker.defthand.feature.rule.impl.editor.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.navigation.preserveContainerSource
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftConverter
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorDraft
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorField
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorRows
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅编辑表单校验器。
 *
 * 按页面字段顺序输出字段级错误，并保持字段枚举与标签页展示顺序一致。
 *
 * @author Joker.X
 */
internal class RuleEditorFormState @Inject constructor() {

    /** 最近一次校验对应的订阅信息，订阅信息未变化时复用结果。 */
    private var cachedInfo: SubscriptionDraft? = null

    /** 最近一次订阅信息校验结果。 */
    private var cachedErrors: Map<SubscriptionEditorField, String> = emptyMap()

    /**
     * 校验订阅草稿并返回字段级错误信息。
     *
     * @param draft 订阅编辑草稿
     * @return 字段到错误信息的映射
     * @author Joker.X
     */
    fun validate(draft: SubscriptionEditorDraft): Map<SubscriptionEditorField, String> =
        draft.info.let { info ->
            if (info == cachedInfo) {
                cachedErrors
            } else {
                val result = RuleDraftValidator.validateSubscriptionFieldErrors(info)
                    .mapValues { (_, issue) -> issue.resolveMessage() }
                cachedInfo = info
                cachedErrors = result
                result
            }
        }
}

/**
 * 订阅编辑页加载阶段。
 *
 * @author Joker.X
 */
private enum class LoadStage {
    /** 正在加载订阅。 */
    Loading,

    /** 加载完成。 */
    Ready,

    /** 目标订阅不存在。 */
    NotFound,
}

/**
 * 订阅编辑页非草稿状态。
 *
 * @param subscriptionId 已落库的订阅 ID，为空表示新建订阅
 * @param remoteNoticeShown 是否已展示远程订阅提示
 * @author Joker.X
 */
private data class RuleEditorMeta(
    val subscriptionId: Long?,
    val remoteNoticeShown: Boolean,
)

/**
 * 订阅编辑页 ViewModel。
 *
 * 草稿、校验错误、保存锁与确认流程由 [BaseFormViewModel] 管理；页面只负责展示与触发操作。
 * 类别、规则组与应用的新增、删除、复制、改名均只修改草稿，显式保存时统一落库。
 * 进入下级编辑页前先保存当前草稿，保存失败停留本页并定位首个错误字段。
 *
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleEditorViewModel.Factory::class)
internal open class RuleEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleEditor,
    private val subscriptionRepository: SubscriptionRepository,
    private val formState: RuleEditorFormState,
) : BaseFormViewModel<SubscriptionEditorDraft, SubscriptionEditorField, String>(
    initial = SubscriptionEditorDraft(info = SubscriptionDraft(version = DEFAULT_VERSION)),
    validator = formState::validate,
) {

    /** 当前加载阶段。 */
    private val _stage = MutableStateFlow(LoadStage.Loading)

    /** 已落库订阅标识与远程提示状态。 */
    private val _meta = MutableStateFlow(RuleEditorMeta(subscriptionId = navKey.subscriptionId, remoteNoticeShown = false))

    /** 需要定位的首个错误字段。 */
    private val _focusField = MutableStateFlow<SubscriptionEditorField?>(null)

    /** 需要页面滚动定位的字段，消费后清空。 */
    val focusField: StateFlow<SubscriptionEditorField?> = _focusField.asStateFlow()

    /** 全局规则组列表，仅在全局规则组变化时重建。 */
    val globalGroups: StateFlow<List<RuleEditorGroupRow>> = draft
        .map { snapshot -> snapshot.globalGroups }
        .distinctUntilChanged()
        .map(SubscriptionEditorRows::globalGroups)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 应用列表，仅在应用列表或本机应用信息变化时重建。 */
    val apps: StateFlow<List<RuleEditorAppRow>> = combine(
        draft.map { snapshot -> snapshot.apps }.distinctUntilChanged(),
        AppInfoRepository.appInfoMapFlow,
    ) { appList, appInfoMap -> SubscriptionEditorRows.apps(appList, appInfoMap) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 类别列表，仅在类别或应用规则组变化时重建。 */
    val categories: StateFlow<List<RuleEditorCategoryRow>> = combine(
        draft.map { snapshot -> snapshot.info.categories }.distinctUntilChanged(),
        draft.map { snapshot -> snapshot.apps }.distinctUntilChanged(),
    ) { categoryList, appList -> SubscriptionEditorRows.categories(categoryList, appList) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 本机已安装应用列表，仅在本机应用信息变化时重建。 */
    val installedApps: StateFlow<List<InstalledAppRow>> = AppInfoRepository.appInfoMapFlow
        .map(SubscriptionEditorRows::installedApps)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 订阅是否为远程订阅源。 */
    private val isRemote: StateFlow<Boolean> = draft
        .map { snapshot ->
            !snapshot.info.updateUrl.isNullOrBlank() || !snapshot.info.checkUpdateUrl.isNullOrBlank()
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 规则组总数与规则总数，仅在规则组或应用变化时重算。 */
    private val groupAndRuleCount: StateFlow<Pair<Int, Int>> = combine(
        draft.map { snapshot -> snapshot.globalGroups }.distinctUntilChanged(),
        draft.map { snapshot -> snapshot.apps }.distinctUntilChanged(),
    ) { groups, appList ->
        SubscriptionEditorRows.groupCount(groups, appList) to SubscriptionEditorRows.ruleCount(groups, appList)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0 to 0)

    /** 页面阶段与只读派生数据。 */
    val uiState: StateFlow<RuleEditorUiState> = combine(
        _stage,
        _meta,
        isRemote,
        groupAndRuleCount,
    ) { stage, meta, remote, counts ->
        buildUiState(stage, meta, remote, counts.first, counts.second)
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        RuleEditorUiState.Loading,
    )

    /** 当前草稿的完整校验结果。 */
    val validation: StateFlow<RuleEditorValidation> = draft
        .map { snapshot -> snapshot.info }
        .distinctUntilChanged()
        .map { info -> RuleDraftValidator.validateSubscription(info) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RuleEditorValidation())

    /** 字段级警告信息。 */
    val fieldWarnings: StateFlow<Map<SubscriptionEditorField, String>> = validation
        .map { result ->
            RuleDraftValidator.subscriptionFieldIssues(result, RuleEditorIssueLevel.Warning)
                .mapValues { (_, issue) -> issue.resolveMessage() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    /** 保存成功后需要执行的跳转。 */
    private var pendingNavigation: ((Long) -> Unit)? = null

    /** 是否已进入下级编辑页，用于返回后重新加载草稿。 */
    private var awaitingChildReturn = false

    init {
        loadDraft()
    }

    /** 加载订阅草稿。 */
    private fun loadDraft() {
        val id = navKey.subscriptionId
        if (id == null) {
            _stage.value = LoadStage.Ready
            return
        }
        viewModelScope.launch {
            val subscription = subscriptionRepository.getSubscription(id)
            if (subscription == null) {
                _stage.value = LoadStage.NotFound
                AppSnackbar.show(RuleRes.string.rule_editor_load_failed)
                return@launch
            }
            _meta.update { it.copy(remoteNoticeShown = false) }
            form.load(SubscriptionEditorDraft.from(subscription))
            _stage.value = LoadStage.Ready
        }
    }

    /**
     * 从下级编辑页返回时重新加载仓库中的订阅正文。
     *
     * 存在本地未保存改动、正在保存或等待确认时不覆盖草稿，由确认流程决定后续操作。
     *
     * @author Joker.X
     */
    fun onPageResume() {
        if (!awaitingChildReturn) return
        if (_stage.value != LoadStage.Ready) return
        awaitingChildReturn = false
        if (isDirty.value || saving.value || actionRunning.value) return
        val id = _meta.value.subscriptionId ?: return
        viewModelScope.launch {
            val subscription = subscriptionRepository.getSubscription(id) ?: return@launch
            if (isDirty.value || saving.value) return@launch
            form.load(SubscriptionEditorDraft.from(subscription))
        }
    }

    /** 修改订阅基础信息字段。 */
    fun onFieldChange(field: SubscriptionInfoField, value: String) {
        updateDraft { snapshot -> snapshot.copy(info = field.applyTo(snapshot.info, value)) }
    }

    /** 修改订阅名称。 */
    fun onNameChange(value: String) = onFieldChange(SubscriptionInfoField.NAME, value)

    /** 修改订阅版本号。 */
    fun onVersionChange(value: String) = onFieldChange(SubscriptionInfoField.VERSION, value)

    /** 新增类别草稿。 */
    fun onAddCategory(name: String, keyText: String) {
        updateDraft { snapshot ->
            val categories = snapshot.info.categories
            val key = keyText.trim().toIntOrNull() ?: nextCategoryKey(categories)
            val resolvedName = name.trim().ifEmpty {
                RuleDraftNaming.nextName(
                    format = { index ->
                        AppDialogState.resolveString(RuleRes.string.rule_editor_default_category_name, index)
                    },
                    existing = categories.map { it.name },
                )
            }
            snapshot.copy(
                info = snapshot.info.copy(
                    categories = categories + CategoryDraft(key = key.toString(), name = resolvedName),
                ),
            )
        }
    }

    /** 修改类别草稿。 */
    fun onUpdateCategory(originalKey: Int, name: String, keyText: String) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        updateDraft { snapshot ->
            snapshot.copy(
                info = snapshot.info.copy(
                    categories = snapshot.info.categories.map { category ->
                        if (category.key?.trim()?.toIntOrNull() != originalKey) {
                            category
                        } else {
                            category.copy(
                                key = keyText.trim().ifEmpty { originalKey.toString() },
                                name = trimmedName,
                            )
                        }
                    },
                ),
            )
        }
    }

    /** 删除类别草稿。 */
    fun onDeleteCategory(key: Int) {
        updateDraft { snapshot ->
            snapshot.copy(
                info = snapshot.info.copy(
                    categories = snapshot.info.categories.filterNot { it.key?.trim()?.toIntOrNull() == key },
                ),
            )
        }
    }

    /** 切换类别启用状态草稿。 */
    fun onToggleCategory(key: Int, enable: Boolean) {
        updateDraft { snapshot ->
            snapshot.copy(
                info = snapshot.info.copy(
                    categories = snapshot.info.categories.map { category ->
                        if (category.key?.trim()?.toIntOrNull() == key) category.copy(enable = enable) else category
                    },
                ),
            )
        }
    }

    /** 删除规则组草稿。 */
    fun onDeleteGroup(row: RuleEditorGroupRow) {
        updateDraft { snapshot ->
            snapshot.mutateGroupsAndApps { raw ->
                RuleDraftMutations.removeGroup(raw, row.scope, row.appId, row.groupKey)
            }
        }
    }

    /** 复制规则组草稿。 */
    fun onDuplicateGroup(row: RuleEditorGroupRow, copiedName: String?) {
        updateDraft { snapshot ->
            snapshot.mutateGroupsAndApps { raw ->
                RuleDraftMutations.duplicateGroup(raw, row.scope, row.appId, row.groupKey, copiedName)
            }
        }
    }

    /** 新增或修改应用草稿。 */
    fun onUpsertApp(originalAppId: String?, appId: String, name: String?) {
        updateDraft { snapshot ->
            snapshot.mutateGroupsAndApps { raw ->
                RuleDraftMutations.upsertApp(raw, originalAppId, appId, name)
            }
        }
    }

    /** 重命名应用草稿。 */
    fun onRenameApp(app: RuleEditorAppRow, name: String) {
        onUpsertApp(app.appId, app.appId, name)
    }

    /** 删除应用草稿。 */
    fun onDeleteApp(appId: String) {
        updateDraft { snapshot ->
            snapshot.mutateGroupsAndApps { raw -> RuleDraftMutations.removeApp(raw, appId) }
        }
    }

    /** 标记远程订阅提示已展示。 */
    fun onRemoteNoticeShown() {
        _meta.update { it.copy(remoteNoticeShown = true) }
    }

    /** 消费字段定位请求。 */
    fun consumeFocusField() {
        _focusField.value = null
    }

    /** 进入规则组编辑页，进入前保存草稿。 */
    fun onOpenGroup(row: RuleEditorGroupRow) = saveAndNavigate { id ->
        RuleNavigator.toRuleEditorGroup(id, row.scope, row.appId, row.groupKey)
    }

    /** 新增全局规则组，进入编辑页前保存草稿。 */
    fun onAddGlobalGroup() = saveAndNavigate { id ->
        RuleNavigator.toRuleEditorGroup(id, RuleGroupScope.Global)
    }

    /** 在指定应用下新增规则组，进入编辑页前保存草稿。 */
    fun onAddAppGroup(appId: String) = saveAndNavigate { id ->
        RuleNavigator.toRuleEditorGroup(id, RuleGroupScope.App, appId = appId)
    }

    /** 进入应用编辑页，进入前保存草稿。 */
    fun onOpenApp(appId: String) = saveAndNavigate { id ->
        RuleNavigator.toRuleEditorApp(id, appId)
    }

    /** 草稿变更入口，保存或辅助任务期间拒绝修改。 */
    private fun updateDraft(transform: (SubscriptionEditorDraft) -> SubscriptionEditorDraft) {
        if (saving.value || actionRunning.value) return
        form.update(transform(draft.value))
    }

    /** 保存草稿后跳转，校验失败时停留本页并定位首个错误字段。 */
    private fun saveAndNavigate(destination: (Long) -> Unit) {
        if (saving.value || actionRunning.value) return
        val id = _meta.value.subscriptionId
        if (!isDirty.value && id != null && _stage.value == LoadStage.Ready) {
            awaitingChildReturn = true
            destination(id)
            return
        }
        pendingNavigation = preserveContainerSource(destination)
        val error = save()
        if (error != null) {
            pendingNavigation = null
            _focusField.value = error
        }
    }

    override suspend fun persist(snapshot: SubscriptionEditorDraft): SubscriptionEditorDraft {
        val currentId = snapshot.info.id ?: _meta.value.subscriptionId
        val resolvedInfo = if (snapshot.info.name.isBlank()) {
            snapshot.info.copy(name = resolveDefaultSubscriptionName())
        } else {
            snapshot.info
        }
        val saved = if (currentId == null) {
            val targetId = subscriptionRepository.nextLocalSubscriptionId()
            val raw = RuleDraftConverter.newSubscriptionFrom(resolvedInfo, targetId).copy(
                globalGroups = snapshot.globalGroups,
                apps = snapshot.apps,
            )
            writeSubscription(raw)
        } else {
            val result = subscriptionRepository.mutateSubscription(currentId) { existing ->
                RuleDraftConverter.applySubscriptionDraft(existing, resolvedInfo).copy(
                    globalGroups = snapshot.globalGroups,
                    apps = snapshot.apps,
                )
            }
            if (result !is SubscriptionImportResult.Success) {
                throw IllegalStateException(
                    "Failed to save subscription: " + (result as? SubscriptionImportResult.Failure)?.detail,
                )
            }
            result.subscription
        }
        return SubscriptionEditorDraft.from(saved)
    }

    /** 写入订阅正文并返回落库结果。 */
    private suspend fun writeSubscription(subscription: RawSubscription): RawSubscription {
        val result = subscriptionRepository.updateSubscription(subscription)
        if (result !is SubscriptionImportResult.Success) {
            throw IllegalStateException(
                "Failed to save subscription: " + (result as? SubscriptionImportResult.Failure)?.detail,
            )
        }
        return result.subscription
    }

    /** 解析新订阅的默认名称。 */
    private suspend fun resolveDefaultSubscriptionName(): String {
        val existing = subscriptionRepository.observeSubsEntries().first().mapNotNull { it.subscription?.name }
        return RuleDraftNaming.nextName(
            format = { index -> AppDialogState.resolveString(RuleRes.string.rule_editor_default_subscription_name, index) },
            existing = existing,
        )
    }

    override fun onResult(result: Result<SubscriptionEditorDraft>) {
        showFormFeedback(
            result = result,
            success = RuleRes.string.rule_editor_saved,
            failure = RuleRes.string.rule_editor_save_failed,
        )
        val savedId = result.getOrNull()?.info?.id
        if (result.isSuccess && savedId != null) {
            _meta.update { it.copy(subscriptionId = savedId) }
        }
        val destination = pendingNavigation
        pendingNavigation = null
        if (result.isSuccess && destination != null && savedId != null) {
            awaitingChildReturn = true
            destination(savedId)
        }
    }

    override fun onExit() {
        navigateBack()
    }

    /** 按当前草稿构建页面状态。 */
    private fun buildUiState(
        stage: LoadStage,
        meta: RuleEditorMeta,
        remote: Boolean,
        groupCount: Int,
        ruleCount: Int,
    ): RuleEditorUiState = when (stage) {
        LoadStage.Loading -> RuleEditorUiState.Loading
        LoadStage.NotFound -> RuleEditorUiState.NotFound
        LoadStage.Ready -> RuleEditorUiState.Ready(
            isNew = meta.subscriptionId == null,
            isRemote = remote,
            remoteNoticeShown = meta.remoteNoticeShown,
            groupCount = groupCount,
            ruleCount = ruleCount,
        )
    }

    /**
     * 创建 ViewModel 实例的辅助工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel 实例。
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: RuleRoutes.RuleEditor): RuleEditorViewModel
    }

    companion object {
        /** 无订阅者时保留状态流的超时时间。 */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** 新建订阅的默认版本号。 */
        private const val DEFAULT_VERSION = "1"

        /** 计算下一个类别键。 */
        private fun nextCategoryKey(categories: List<CategoryDraft>): Int =
            (categories.mapNotNull { it.key?.trim()?.toIntOrNull() }.maxOrNull() ?: -1) + 1
    }
}

/** 将字段问题解析为用户可读文案。 */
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
