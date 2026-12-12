package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiMemoryDeleteConfirmDialog
import com.joker.defthand.feature.ai.impl.component.AiMemoryDocumentCard
import com.joker.defthand.feature.ai.impl.component.AiMemorySaveBar
import com.joker.defthand.feature.ai.impl.component.AiMemoryScopeCard
import com.joker.defthand.feature.ai.impl.component.memoryGroupTitle
import com.joker.defthand.feature.ai.impl.contract.AiMemoryContract
import com.joker.defthand.feature.ai.impl.contract.AiMemoryContractAdapter
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewContract
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewData
import com.joker.defthand.feature.ai.impl.state.AiMemoryUiState
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import com.joker.defthand.feature.ai.impl.viewmodel.AiMemoryViewModel
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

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
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_memory_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        topBarActions = {
            AppIconButton(onClick = contract::onRequestClearAll, enabled = canClearAll) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(AiImplRes.string.ai_memory_clear_all),
                    tint = if (canClearAll) AppColors.onSurface else AppColors.disabledOnSurface,
                )
            }
        },
    ) { paddingValues ->
        when (uiState) {
            AiMemoryUiState.Loading -> PageLoading()

            AiMemoryUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_memory_load_failed,
                subtitle = null,
                retryButtonText = AiImplRes.string.ai_memory_retry,
                onRetryClick = contract::refresh,
            )

            AiMemoryUiState.Empty, AiMemoryUiState.Success -> AiMemoryContent(
                contract = contract,
                contentPadding = paddingValues,
                initialEditing = initialEditing,
            )
        }
    }

    // 删除确认：清空全部与删除单个作用域共用同一弹层形态。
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
        AppDialog(
            show = true,
            onDismissRequest = contract::onDismissNotice,
            title = stringResource(AiImplRes.string.ai_memory_title),
            summary = message,
            content = {
                DialogButtonBar(
                    negative = null,
                    positive = DialogButtonBarAction(
                        text = stringResource(AiImplRes.string.ai_memory_acknowledge),
                        recommended = true,
                        onClick = contract::onDismissNotice,
                    ),
                )
            },
        )
    }
}

/**
 * 记忆管理页内容。
 *
 * 先按作用域分组列出记忆条目，再展示当前选中条目的文档；文档区在预览与编辑两种视图间切换，
 * 存在未保存改动时展示保存栏。
 *
 * @param contract 页面契约
 * @param contentPadding 页面安全区边距
 * @param initialEditing 首次进入页面时的视图模式是否为编辑视图
 * @author Joker.X
 */
@Composable
private fun AiMemoryContent(
    contract: AiMemoryContract,
    contentPadding: PaddingValues,
    initialEditing: Boolean,
) {
    // 页面阶段：空内容阶段没有可管理的作用域条目。
    val uiState by contract.uiState.collectAsStateWithLifecycle()
    // 按作用域分组的记忆条目。
    val scopeEntries by contract.scopeEntries.collectAsStateWithLifecycle()
    // 当前选中的作用域条目。
    val selectedEntry by contract.selectedEntry.collectAsStateWithLifecycle()
    // 编辑草稿。
    val draft by contract.draft.collectAsStateWithLifecycle()
    // 草稿的 UTF-8 字节数。
    val draftByteSize by contract.draftByteSize.collectAsStateWithLifecycle()
    // 是否正在写入记忆。
    val isSaving by contract.isSaving.collectAsStateWithLifecycle()
    // 是否存在未保存改动。
    val hasUnsavedChanges by contract.hasUnsavedChanges.collectAsStateWithLifecycle()
    // 当前草稿是否允许保存。
    val canSave by contract.canSave.collectAsStateWithLifecycle()
    // 空内容阶段只展示全局文档。
    val entryRows = if (uiState == AiMemoryUiState.Empty) emptyList() else scopeEntries
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 首个分组标题紧贴页面顶部，后续分组使用 SectionHeading 默认区块间距。
        var firstGroup = true
        AiMemoryScopeKind.entries.forEach { kind ->
            val rows = entryRows.filter { entry -> entry.kind == kind }
            if (rows.isEmpty()) return@forEach
            item(key = "memory-heading-" + kind.name) {
                SectionHeading(
                    titleText = memoryGroupTitle(kind),
                    topSpacing = if (firstGroup) 0.dp else SpaceVerticalMedium,
                )
            }
            firstGroup = false
            item(key = "memory-card-" + kind.name) {
                // 同一作用域类型的条目属于一个列表分组：一张卡片承载全部行，行间分隔线由 COUI 分组绘制。
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        rows.forEach { entry ->
                            item(key = entry.storageKey) {
                                AiMemoryScopeCard(
                                    entry = entry,
                                    selected = entry.storageKey == selectedEntry.storageKey,
                                    onSelect = { contract.onSelectScope(entry.storageKey) },
                                    onDelete = { contract.onRequestDeleteScope(entry.storageKey) },
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "memory-document") {
            AiMemoryDocumentCard(
                entry = selectedEntry,
                draft = draft,
                draftByteSize = draftByteSize,
                maxByteSize = contract.maxByteSize,
                isSaving = isSaving,
                initialEditing = initialEditing,
                onDraftChange = contract::onDraftChange,
            )
        }
        if (hasUnsavedChanges || isSaving) {
            item(key = "memory-save-bar") {
                AiMemorySaveBar(
                    draftByteSize = draftByteSize,
                    maxByteSize = contract.maxByteSize,
                    isSaving = isSaving,
                    canSave = canSave,
                    onDiscard = contract::onDiscardDraft,
                    onSave = contract::onSave,
                )
            }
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
 * 记忆管理页浅色预览：编辑视图与保存栏。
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
 * 记忆管理页深色预览：编辑视图与保存栏。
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
