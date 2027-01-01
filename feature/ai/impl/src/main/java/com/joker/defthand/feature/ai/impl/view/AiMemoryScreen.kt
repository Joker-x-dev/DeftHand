package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.feature.ai.impl.contract.AiMemoryActions
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiMemoryDeleteConfirmDialog
import com.joker.defthand.feature.ai.impl.component.AiMemoryDocumentCard
import com.joker.defthand.feature.ai.impl.component.AiMemoryScopeCard
import com.joker.defthand.feature.ai.impl.component.memoryGroupTitle
import com.joker.defthand.feature.ai.impl.contract.AiMemoryContract
import com.joker.defthand.feature.ai.impl.contract.AiMemoryContractAdapter
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewContract
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewData
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiMemoryViewModel

/**
 * 记忆管理页路由入口。
 *
 * 只构造页面契约并交给页面层，状态收集与弹层由页面负责。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiMemoryRoute(
    viewModel: AiMemoryViewModel = hiltViewModel(),
) {
    // 页面契约：把 ViewModel 收窄为页面实际读取的状态与动作。
    val contract = remember(viewModel) { AiMemoryContractAdapter(viewModel) }
    // 手动整理状态与页面读取阶段分离，保留当前分页与滚动位置。
    val pulse by viewModel.pulse.collectAsStateWithLifecycle()
    AiMemoryRoute(
        contract = contract,
        pulse = pulse,
        onPulse = viewModel::organize,
        onSettings = { viewModel.openSettings(::showMindSettingsSheet) },
    )
}

/**
 * 订阅页面状态并绑定编辑操作。
 * @param pulse 整理任务进度与提示
 * @param onPulse 发起整理
 *
 * 分页和原文模式共用删除确认、版本校验与表单退出保护。
 * @param onSettings 打开感知与通知表单
 *
 * @param contract 页面契约
 * @param initialEditing 首次进入页面时的视图模式是否为编辑视图，正常进入由内容是否为空决定
 * @author Joker.X
 */
@Composable
private fun AiMemoryRoute(
    contract: AiMemoryContract,
    initialEditing: Boolean = false,
    pulse: Pair<Boolean, String?> = false to null,
    onPulse: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    // 页面阶段：加载中、有内容、空内容或读取失败。
    val uiState by contract.uiState.collectAsStateWithLifecycle()
    // 按作用域分组的记忆条目。
    val scopeEntries by contract.scopeEntries.collectAsStateWithLifecycle()
    // 是否正在写入记忆。
    val isSaving by contract.isSaving.collectAsStateWithLifecycle()
    // 待确认的删除操作。
    val confirmation by contract.confirmation.collectAsStateWithLifecycle()
    // 写入结果提示。
    val notice by contract.notice.collectAsStateWithLifecycle()
    // 表单返回与恢复确认独立于作用域删除。
    val formConfirmation by contract.formConfirmation.collectAsStateWithLifecycle()
    // 当前文档与保存基准的差异。
    val dirty by contract.hasUnsavedChanges.collectAsStateWithLifecycle()
    // 容量与提交状态共同控制保存按钮。
    val canSave by contract.canSave.collectAsStateWithLifecycle()
    // 编辑区展示的文档和字段错误。
    val selectedEntry by contract.selectedEntry.collectAsStateWithLifecycle()
    // 当前作用域的编辑副本。
    val draft by contract.draft.collectAsStateWithLifecycle()
    // 草稿的 UTF-8 字节数。
    val draftByteSize by contract.draftByteSize.collectAsStateWithLifecycle()
    // 文档校验结果。
    val errors by contract.formErrors.collectAsStateWithLifecycle()
    AiMemoryScreen(
        uiState = uiState,
        scopeEntries = scopeEntries,
        isSaving = isSaving,
        confirmation = confirmation,
        notice = notice,
        formConfirmation = formConfirmation,
        dirty = dirty,
        canSave = canSave,
        selectedEntry = selectedEntry,
        draft = draft,
        draftByteSize = draftByteSize,
        errors = errors,
        maxByteSize = contract.maxByteSize,
        initialEditing = initialEditing,
        pulse = pulse,
        onPulse = onPulse,
        onSettings = onSettings,
        actions = contract,
        onSaveEntry = { entry, content ->
            contract.onSelectScope(entry.storageKey)
            // 切换期间文档版本发生变化时禁止写回旧内容。
            if (contract.selectedEntry.value == entry) {
                contract.onDraftChange(content)
                contract.onSave()
            }
        },
        onSubmit = {
            contract.onSave()
            contract.formErrors.value.keys.firstOrNull()
        },
    )
}

/**
 * 记忆页面骨架与编辑模式切换。
 * @param uiState 页面阶段
 * @param scopeEntries 文档列表
 * @param isSaving 提交锁
 * @param confirmation 删除确认
 * @param notice 操作提示
 * @param formConfirmation 表单确认
 * @param dirty 草稿是否修改
 * @param canSave 允许保存
 * @param selectedEntry 当前文档
 * @param draft 编辑副本
 * @param draftByteSize 草稿大小
 * @param errors 校验结果
 * @param maxByteSize 容量上限
 * @param initialEditing 初始编辑状态
 * @param pulse 整理进度和结果
 * @param onPulse 发起整理
 * @param onSettings 打开感知设置
 * @param actions 页面操作
 * @param onSaveEntry 保存对应版本的文档
 * @param onSubmit 提交并返回首错字段
 */
@Composable
private fun AiMemoryScreen(
    uiState: AiMemoryUiState,
    scopeEntries: List<AiMemoryScopeEntry>,
    isSaving: Boolean,
    confirmation: AiMemoryConfirmation?,
    notice: String?,
    formConfirmation: FormConfirmation,
    dirty: Boolean,
    canSave: Boolean,
    selectedEntry: AiMemoryScopeEntry,
    draft: String,
    draftByteSize: Int,
    errors: Map<Unit, String>,
    maxByteSize: Int,
    initialEditing: Boolean,
    pulse: Pair<Boolean, String?>,
    onPulse: () -> Unit,
    onSettings: () -> Unit,
    actions: AiMemoryActions,
    onSaveEntry: (AiMemoryScopeEntry, String) -> Unit,
    onSubmit: () -> Unit?,
) {
    val title = stringResource(AiImplRes.string.ai_memory_title)
    var raw by rememberSaveable { mutableStateOf(initialEditing) }
    var page by rememberSaveable { mutableStateOf(0) }
    BackHandler(enabled = raw && !dirty && !isSaving) { raw = false }
    when (uiState) {
        AiMemoryUiState.Loading, AiMemoryUiState.Error -> AppScaffold(
            titleText = title,
            onBackClick = { navigateBack() },
            contentShouldConsumePadding = true,
        ) {
            if (uiState == AiMemoryUiState.Loading) PageLoading() else EmptyError(
                message = AiImplRes.string.ai_memory_load_failed,
                subtitle = null,
                retryButtonText = AiImplRes.string.ai_memory_retry,
                onRetryClick = actions::refresh,
            )
        }
        AiMemoryUiState.Empty, AiMemoryUiState.Success -> {
            if (!raw && (!dirty || isSaving)) {
                MindStudio(
                    entries = scopeEntries,
                    page = page,
                    saving = isSaving,
                    onPage = { page = it },
                    onRefresh = onPulse,
                    pulse = pulse.second,
                    running = pulse.first,
                    onClear = actions::onRequestDeleteScope,
                    onSettings = onSettings,
                    onRaw = { entry ->
                        if (entry != null) actions.onSelectScope(entry.storageKey)
                        raw = true
                    },
                    onSave = onSaveEntry,
                )
            } else {
                val rows = AppFormItems<Unit>().apply {
                    memoryContent(
                        entryRows = scopeEntries.filter {
                            it.kind == AiMemoryScopeKind.SESSION || it.kind == AiMemoryScopeKind.NAMESPACE
                        },
                        selectedEntry = selectedEntry,
                        draft = draft,
                        draftByteSize = draftByteSize,
                        maxByteSize = maxByteSize,
                        initialEditing = true,
                        isSaving = isSaving,
                        dirty = dirty,
                        error = errors[Unit],
                        onSelect = actions::onSelectScope,
                        onDelete = actions::onRequestDeleteScope,
                        onDraftChange = actions::onDraftChange,
                    )
                }
                AppFormScaffold(
                    title = title,
                    saving = isSaving,
                    dirty = dirty,
                    saveEnabled = canSave,
                    confirmation = formConfirmation,
                    onBackRequest = { if (actions.requestExit()) raw = false },
                    onSave = {
                        onSubmit()?.let(rows::indexOf)
                    },
                    onResetRequest = actions::requestReset,
                    onConfirmReset = actions::onDiscardDraft,
                    onConfirmDiscard = { if (actions.confirmExit()) raw = false },
                    onDismissConfirmation = actions::dismissFormConfirmation,
                ) { rows.render(this) }
            }
        }
    }
    confirmation?.let { pending ->
        AiMemoryDeleteConfirmDialog(
            confirmation = pending,
            isSaving = isSaving,
            onConfirm = actions::onConfirmDeletion,
            onDismiss = actions::onDismissConfirmation,
        )
    }

    // 写入结果提示。
    notice?.let { message ->
        AppConfirmDialog(
            show = true,
            onDismissRequest = actions::onDismissNotice,
            title = title,
            summary = message,
            confirmText = stringResource(AiImplRes.string.ai_memory_acknowledge),
            onConfirm = actions::onDismissNotice,
            onCancel = null,
        )
    }
}

/**
 * 作用域分组与文档编辑表单。
 * @param entryRows 已保存的作用域
 * @param selectedEntry 当前作用域
 * @param draft 编辑内容
 * @param draftByteSize 当前字节数
 * @param maxByteSize 容量上限
 * @param initialEditing 初始编辑模式
 * @param isSaving 操作锁
 * @param dirty 是否存在未提交修改
 * @param error 文档错误
 * @param onSelect 切换作用域
 * @param onDelete 删除作用域
 * @param onDraftChange 编辑文档
 */
private fun AppFormItems<Unit>.memoryContent(
    entryRows: List<AiMemoryScopeEntry>,
    selectedEntry: AiMemoryScopeEntry,
    draft: String,
    draftByteSize: Int,
    maxByteSize: Int,
    initialEditing: Boolean,
    isSaving: Boolean,
    dirty: Boolean,
    error: String?,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDraftChange: (String) -> Unit,
) {
    val groups = entryRows.groupBy { it.kind }
    AiMemoryScopeKind.entries.filter { it in groups }.forEach { kind ->
        val entries = groups.getValue(kind)
        row("memory-card-" + kind.name) {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = memoryGroupTitle(kind))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AnimatedContent(
                        targetState = entries,
                        contentKey = { items -> items.map { it.storageKey } },
                        label = "memory-scopes",
                    ) { visible ->
                        // 列表退场期间禁止对旧作用域执行切换或删除。
                        val active = !isSaving && visible == entries
                        AppListGroup {
                            visible.forEach { entry ->
                                item(key = entry.storageKey) {
                                    AiMemoryScopeCard(
                                        entry = entry,
                                        enabled = active,
                                        selected = entry.storageKey == selectedEntry.storageKey,
                                        onSelect = { onSelect(entry.storageKey) },
                                        onDelete = { onDelete(entry.storageKey) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    row("memory-document", Unit) {
        AiMemoryDocumentCard(
            entry = selectedEntry,
            draft = draft,
            draftByteSize = draftByteSize,
            maxByteSize = maxByteSize,
            isSaving = isSaving,
            initialEditing = initialEditing,
            onDraftChange = onDraftChange,
        )
        AppFormFieldError(error)
        AppExpandableGroupContent(expanded = dirty || isSaving) {
            val overLimit = draftByteSize > maxByteSize
            AppText(
                text = stringResource(
                    when {
                        isSaving -> AiImplRes.string.ai_memory_saving
                        overLimit -> AiImplRes.string.ai_memory_over_limit
                        else -> AiImplRes.string.ai_memory_dirty
                    },
                ),
                level = AppTextLevel.CAPTION,
                color = if (overLimit) AppColors.error else AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 记忆管理页浅色预览：多个作用域条目与只读文档。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiMemoryScreenPreview() {
    AppTheme {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Success,
                scopeEntries = AiMemoryPreviewData.entries,
                selectedEntry = AiMemoryPreviewData.globalEntry,
                draft = AiMemoryPreviewData.GLOBAL_CONTENT,
                draftByteSize = AiMemoryPreviewData.globalEntry.byteSize,
            ),
        )
    }
}

/**
 * 记忆管理页浅色预览：全屏空态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiMemoryScreenEmptyPreview() {
    AppTheme {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Empty,
                scopeEntries = emptyList(),
                selectedEntry = AiMemoryPreviewData.emptyEntry,
                draft = "",
            ),
        )
    }
}

/**
 * 记忆管理页浅色预览：编辑视图与草稿状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiMemoryScreenEditingPreview() {
    AppTheme {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Success,
                scopeEntries = AiMemoryPreviewData.entries,
                selectedEntry = AiMemoryPreviewData.globalEntry,
                draft = AiMemoryPreviewData.editingDraft,
                draftByteSize = AiMemoryPreviewData.editingDraft.toByteArray(Charsets.UTF_8).size,
                hasUnsavedChanges = true,
                canSave = true,
            ),
            initialEditing = true,
        )
    }
}

/**
 * 记忆管理页深色预览：多个作用域条目与只读文档。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiMemoryScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Success,
                scopeEntries = AiMemoryPreviewData.entries,
                selectedEntry = AiMemoryPreviewData.globalEntry,
                draft = AiMemoryPreviewData.GLOBAL_CONTENT,
                draftByteSize = AiMemoryPreviewData.globalEntry.byteSize,
            ),
        )
    }
}

/**
 * 记忆管理页深色预览：全屏空态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiMemoryScreenEmptyPreviewDark() {
    AppTheme(darkTheme = true) {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Empty,
                scopeEntries = emptyList(),
                selectedEntry = AiMemoryPreviewData.emptyEntry,
                draft = "",
            ),
        )
    }
}

/**
 * 记忆管理页深色预览：编辑视图与草稿状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiMemoryScreenEditingPreviewDark() {
    AppTheme(darkTheme = true) {
        AiMemoryRoute(
            contract = AiMemoryPreviewContract(
                uiState = AiMemoryUiState.Success,
                scopeEntries = AiMemoryPreviewData.entries,
                selectedEntry = AiMemoryPreviewData.globalEntry,
                draft = AiMemoryPreviewData.editingDraft,
                draftByteSize = AiMemoryPreviewData.editingDraft.toByteArray(Charsets.UTF_8).size,
                hasUnsavedChanges = true,
                canSave = true,
            ),
            initialEditing = true,
        )
    }
}
