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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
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
    AiMemoryScreen(contract = contract)
}

/**
 * 记忆管理页骨架。
 *
 * 顶部栏承载清空全部记忆的动作，页面按阶段展示加载、失败提示或记忆内容；删除确认与结果提示属于
 * 页面级弹层，由本层统一承载。
 *
 * @param contract 页面契约
 * @param initialEditing 首次进入页面时的视图模式是否为编辑视图，正常进入由内容是否为空决定
 * @author Joker.X
 */
@Composable
internal fun AiMemoryScreen(
    contract: AiMemoryContract,
    initialEditing: Boolean = false,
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
    // 仅在成功读取出条目且没有写入进行时允许清空。
    val canClearAll = uiState == AiMemoryUiState.Success && scopeEntries.isNotEmpty() && !isSaving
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
    val title = stringResource(AiImplRes.string.ai_memory_title)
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
                onRetryClick = contract::refresh,
            )
        }
        AiMemoryUiState.Empty, AiMemoryUiState.Success -> {
            val rows = AppFormItems<Unit>().apply {
                memoryContent(
                    entryRows = if (uiState == AiMemoryUiState.Empty) emptyList() else scopeEntries,
                    selectedEntry = selectedEntry,
                    draft = draft,
                    draftByteSize = draftByteSize,
                    maxByteSize = contract.maxByteSize,
                    initialEditing = initialEditing,
                    isSaving = isSaving,
                    dirty = dirty,
                    error = errors[Unit],
                    onSelect = contract::onSelectScope,
                    onDelete = contract::onRequestDeleteScope,
                    onDraftChange = contract::onDraftChange,
                )
            }
            AppFormScaffold(
                title = title,
                saving = isSaving,
                dirty = dirty,
                saveEnabled = canSave,
                confirmation = formConfirmation,
                onBackRequest = { if (contract.requestExit()) navigateBack() },
                onSave = {
                    contract.onSave()
                    contract.formErrors.value.keys.firstOrNull()?.let(rows::indexOf)
                },
                onResetRequest = contract::requestReset,
                onConfirmReset = contract::onDiscardDraft,
                onConfirmDiscard = { if (contract.confirmExit()) navigateBack() },
                onDismissConfirmation = contract::dismissFormConfirmation,
                actions = {
                    AppIconButton(onClick = contract::onRequestClearAll, enabled = canClearAll) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                            contentDescription = stringResource(AiImplRes.string.ai_memory_clear_all),
                            tint = if (canClearAll) AppColors.onSurface else AppColors.disabledOnSurface,
                        )
                    }
                },
            ) { rows.render(this) }
        }
    }
    confirmation?.let { pending ->
        AiMemoryDeleteConfirmDialog(
            confirmation = pending,
            isSaving = isSaving,
            onConfirm = contract::onConfirmDeletion,
            onDismiss = contract::onDismissConfirmation,
        )
    }

    // 写入结果提示。
    notice?.let { message ->
        AppConfirmDialog(
            show = true,
            onDismissRequest = contract::onDismissNotice,
            title = title,
            summary = message,
            confirmText = stringResource(AiImplRes.string.ai_memory_acknowledge),
            onConfirm = contract::onDismissNotice,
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
        AiMemoryScreen(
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
        AiMemoryScreen(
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
        AiMemoryScreen(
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
        AiMemoryScreen(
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
        AiMemoryScreen(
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
        AiMemoryScreen(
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
