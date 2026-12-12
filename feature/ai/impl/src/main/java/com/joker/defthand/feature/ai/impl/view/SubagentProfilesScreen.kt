package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.impl.component.SubagentDeleteDialog
import com.joker.defthand.feature.ai.impl.component.SubagentProfileEditorDialog
import com.joker.defthand.feature.ai.impl.component.SubagentProfileRow
import com.joker.defthand.feature.ai.impl.model.SubagentProfileDraft
import com.joker.defthand.feature.ai.impl.model.SubagentProfileError
import com.joker.defthand.feature.ai.impl.model.SubagentProfilesNotice
import com.joker.defthand.feature.ai.impl.preview.SubagentProfilesPreviewData
import com.joker.defthand.feature.ai.impl.state.SubagentProfilesUiState
import com.joker.defthand.feature.ai.impl.viewmodel.SubagentProfilesViewModel
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup

/**
 * 子代理档案页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun SubagentProfilesRoute(
    viewModel: SubagentProfilesViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 档案列表，内置档案在前。
    val profiles by viewModel.profiles.collectAsState()
    // 编辑草稿，null 表示弹层关闭。
    val editor by viewModel.editor.collectAsState()
    // 表单校验错误。
    val editorError by viewModel.editorError.collectAsState()
    // 可选工具名。
    val availableTools by viewModel.availableTools.collectAsState()
    // 是否正在保存。
    val saving by viewModel.saving.collectAsState()
    // 待确认删除的档案。
    val pendingDelete by viewModel.pendingDelete.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()

    SubagentProfilesScreen(
        uiState = uiState,
        profiles = profiles,
        editor = editor,
        editorError = editorError,
        availableTools = availableTools,
        saving = saving,
        pendingDelete = pendingDelete,
        notice = notice,
        onRetry = viewModel::onRetry,
        onAddClick = viewModel::onAddClick,
        onProfileClick = viewModel::onProfileClick,
        onEditorDismiss = viewModel::onEditorDismiss,
        onEnabledChange = viewModel::onEnabledChange,
        onNameChange = viewModel::onNameChange,
        onSummaryChange = viewModel::onSummaryChange,
        onWhenToUseChange = viewModel::onWhenToUseChange,
        onRoleChange = viewModel::onRoleChange,
        onExplicitToolsChange = viewModel::onExplicitToolsChange,
        onDisabledToolsChange = viewModel::onDisabledToolsChange,
        onAllowWriteChange = viewModel::onAllowWriteChange,
        onSave = viewModel::onSave,
        onDeleteRequest = viewModel::onDeleteFromEditor,
        onDeleteCancel = viewModel::onDeleteCancel,
        onDeleteConfirm = viewModel::onDeleteConfirm,
        onNoticeConsumed = viewModel::onNoticeConsumed,
    )
}

/**
 * 子代理档案页骨架。
 *
 * 阶段分支只由 [uiState] 驱动；档案列表、编辑弹层、删除确认与操作提示都是独立业务状态。
 * 操作结果通过 Snackbar 提示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param profiles 档案列表
 * @param editor 编辑草稿
 * @param editorError 表单校验错误
 * @param availableTools 可选工具名
 * @param saving 是否正在保存
 * @param pendingDelete 待确认删除的档案
 * @param notice 操作提示
 * @param onRetry 读取失败后的重试回调
 * @param onAddClick 打开新增弹层回调
 * @param onProfileClick 打开档案弹层回调
 * @param onEditorDismiss 关闭弹层回调
 * @param onEnabledChange 启停回调
 * @param onNameChange 档案名输入回调
 * @param onSummaryChange 摘要输入回调
 * @param onWhenToUseChange 适用场景输入回调
 * @param onRoleChange 角色指令输入回调
 * @param onExplicitToolsChange 显式工具集输入回调
 * @param onDisabledToolsChange 禁用工具集输入回调
 * @param onAllowWriteChange 写入与命令权限回调
 * @param onSave 保存回调
 * @param onDeleteRequest 请求删除回调
 * @param onDeleteCancel 取消删除回调
 * @param onDeleteConfirm 确认删除回调
 * @param onNoticeConsumed 消费提示回调
 * @author Joker.X
 */
@Composable
internal fun SubagentProfilesScreen(
    uiState: SubagentProfilesUiState = SubagentProfilesUiState.Loading,
    profiles: List<SubagentProfile> = emptyList(),
    editor: SubagentProfileDraft? = null,
    editorError: SubagentProfileError? = null,
    availableTools: List<String> = emptyList(),
    saving: Boolean = false,
    pendingDelete: SubagentProfile? = null,
    notice: SubagentProfilesNotice? = null,
    onRetry: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onProfileClick: (SubagentProfile) -> Unit = {},
    onEditorDismiss: () -> Unit = {},
    onEnabledChange: (SubagentProfile, Boolean) -> Unit = { _, _ -> },
    onNameChange: (String) -> Unit = {},
    onSummaryChange: (String) -> Unit = {},
    onWhenToUseChange: (String) -> Unit = {},
    onRoleChange: (String) -> Unit = {},
    onExplicitToolsChange: (String) -> Unit = {},
    onDisabledToolsChange: (String) -> Unit = {},
    onAllowWriteChange: (Boolean) -> Unit = {},
    onSave: () -> Unit = {},
    onDeleteRequest: () -> Unit = {},
    onDeleteCancel: () -> Unit = {},
    onDeleteConfirm: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    // 提示文案在组合阶段解析，页面不持有资源 id。
    val noticeMessage = when (notice) {
        null -> null
        SubagentProfilesNotice.SAVED -> stringResource(AiImplRes.string.ai_subagent_notice_saved)
        SubagentProfilesNotice.DELETED -> stringResource(AiImplRes.string.ai_subagent_notice_deleted)
        SubagentProfilesNotice.SAVE_FAILED -> stringResource(AiImplRes.string.ai_subagent_notice_save_failed)
        SubagentProfilesNotice.DELETE_FAILED -> stringResource(AiImplRes.string.ai_subagent_notice_delete_failed)
        SubagentProfilesNotice.TOGGLE_FAILED -> stringResource(AiImplRes.string.ai_subagent_notice_toggle_failed)
    }
    LaunchedEffect(notice, noticeMessage) {
        if (notice != null && noticeMessage != null) {
            snackbarHostState.showSnackbar(noticeMessage)
            onNoticeConsumed()
        }
    }

    // 档案列表读取成功后新增入口才可用，读取失败或加载中保持禁用。
    val canAdd = uiState == SubagentProfilesUiState.Success
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_subagent_title),
        onBackClick = { navigateBack() },
        topBarActions = {
            AppIconButton(onClick = onAddClick, enabled = canAdd) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                    contentDescription = stringResource(AiImplRes.string.ai_subagent_add),
                    tint = if (canAdd) AppColors.onSurface else AppColors.disabledOnSurface,
                )
            }
        },
        contentShouldConsumePadding = true,
        snackbarHostState = snackbarHostState,
    ) { paddingValues ->
        when (uiState) {
            SubagentProfilesUiState.Loading -> PageLoading()
            SubagentProfilesUiState.Error -> EmptyError(onRetryClick = onRetry)
            SubagentProfilesUiState.Success -> SubagentProfilesContent(
                contentPadding = paddingValues,
                profiles = profiles,
                onAdd = onAddClick,
                onProfileClick = onProfileClick,
                onEnabledChange = onEnabledChange,
            )
        }
    }

    SubagentProfileEditorDialog(
        draft = editor,
        error = editorError,
        availableTools = availableTools,
        saving = saving,
        onDismiss = onEditorDismiss,
        onNameChange = onNameChange,
        onSummaryChange = onSummaryChange,
        onWhenToUseChange = onWhenToUseChange,
        onRoleChange = onRoleChange,
        onExplicitToolsChange = onExplicitToolsChange,
        onDisabledToolsChange = onDisabledToolsChange,
        onAllowWriteChange = onAllowWriteChange,
        onSave = onSave,
        onDelete = onDeleteRequest,
    )
    SubagentDeleteDialog(
        profile = pendingDelete,
        onConfirm = onDeleteConfirm,
        onDismiss = onDeleteCancel,
    )
}

/**
 * 子代理档案页内容。
 *
 * 内置档案与自定义档案分组展示，自定义为空时给出下一步说明；页脚固定说明子代理的能力边界，
 * 使用户在授权写入与命令能力前能看到运行规则。
 *
 * @param contentPadding 页面安全区边距
 * @param profiles 档案列表
 * @param onProfileClick 打开档案弹层回调
 * @param onEnabledChange 启停回调
 * @author Joker.X
 */
@Composable
private fun SubagentProfilesContent(
    contentPadding: PaddingValues,
    profiles: List<SubagentProfile>,
    onAdd: () -> Unit,
    onProfileClick: (SubagentProfile) -> Unit,
    onEnabledChange: (SubagentProfile, Boolean) -> Unit,
) {
    val builtinProfiles = profiles.filter { profile -> profile.builtin }
    val customProfiles = profiles.filterNot { profile -> profile.builtin }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "subagent-builtin-heading") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_subagent_section_builtin,
                topSpacing = 0.dp,
            )
        }
        item(key = "subagent-builtin-card") {
            AppCard {
                // 内置档案同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
                AppListGroup {
                    builtinProfiles.forEach { profile ->
                        item(key = profile.name) {
                            SubagentProfileRow(
                                profile = profile,
                                onEnabledChange = { enabled -> onEnabledChange(profile, enabled) },
                                onClick = { onProfileClick(profile) },
                            )
                        }
                    }
                }
            }
        }
        item(key = "subagent-custom-heading") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_subagent_section_custom,
                actionText = customProfiles.size.toString(),
            )
        }
        item(key = "subagent-custom-card") {
            AppCard {
                if (customProfiles.isEmpty()) {
                    EmptyData(
                        modifier = Modifier.height(EmptyCardHeight),
                        message = AiImplRes.string.ai_subagent_empty_title,
                        subtitle = AiImplRes.string.ai_subagent_empty_summary,
                        retryButtonText = AiImplRes.string.ai_subagent_add,
                        onRetryClick = onAdd,
                    )
                } else {
                    // 自定义档案同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
                    AppListGroup {
                        customProfiles.forEach { profile ->
                            item(key = profile.name) {
                                SubagentProfileRow(
                                    profile = profile,
                                    onEnabledChange = { enabled -> onEnabledChange(profile, enabled) },
                                    onClick = { onProfileClick(profile) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 子代理档案页浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun SubagentProfilesScreenPreview() {
    AppTheme {
        SubagentProfilesScreen(
            uiState = SubagentProfilesUiState.Success,
            profiles = SubagentProfilesPreviewData.profiles,
        )
    }
}

/**
 * 子代理档案页深色预览，同时展示没有自定义档案的空态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun SubagentProfilesScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        SubagentProfilesScreen(
            uiState = SubagentProfilesUiState.Success,
            profiles = SubagentProfilesPreviewData.profiles.filter { profile -> profile.builtin },
        )
    }
}
