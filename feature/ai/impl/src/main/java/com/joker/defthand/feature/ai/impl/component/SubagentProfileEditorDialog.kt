package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.model.SubagentProfileDraft
import com.joker.defthand.feature.ai.impl.model.SubagentProfileError
import com.joker.defthand.feature.ai.impl.model.SubagentProfileErrorCode
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 子代理档案编辑弹层的表单快照。
 *
 * 弹层内容由全局宿主在 Scaffold 域渲染，与发起编辑的页面组合树分离；快照保存最近一次组合传入的
 * 草稿、校验状态与回调，弹层内容每次组合读取快照，因此始终展示最新草稿。
 *
 * @author Joker.X
 */
private class SubagentSheetState {
    /** 编辑草稿，null 表示弹层内容不再展示。 */
    var draft: SubagentProfileDraft? by mutableStateOf(null)

    /** 表单校验错误。 */
    var error: SubagentProfileError? by mutableStateOf(null)

    /** 当前可选工具名。 */
    var availableTools: List<String> by mutableStateOf(emptyList())

    /** 是否正在保存。 */
    var saving: Boolean by mutableStateOf(false)

    /** 关闭回调。 */
    var onDismiss: () -> Unit = {}

    /** 档案名变化回调。 */
    var onNameChange: (String) -> Unit = {}

    /** 摘要变化回调。 */
    var onSummaryChange: (String) -> Unit = {}

    /** 适用场景变化回调。 */
    var onWhenToUseChange: (String) -> Unit = {}

    /** 角色指令变化回调。 */
    var onRoleChange: (String) -> Unit = {}

    /** 显式工具集变化回调。 */
    var onExplicitToolsChange: (String) -> Unit = {}

    /** 禁用工具集变化回调。 */
    var onDisabledToolsChange: (String) -> Unit = {}

    /** 写入与命令权限变化回调。 */
    var onAllowWriteChange: (Boolean) -> Unit = {}

    /** 保存回调。 */
    var onSave: () -> Unit = {}

    /** 删除回调。 */
    var onDelete: () -> Unit = {}
}

/**
 * 子代理档案编辑弹层。
 *
 * 新增、编辑与只读查看共用一个弹层：内置档案只展示字段与启停，已有自定义档案的档案名不可修改。
 * 多字段表单由全局底部弹层承载，标题栏左侧关闭、右侧保存；工具集以逗号分隔文本编辑，
 * 弹层底部列出当前可选工具，避免用户凭记忆拼写工具名。
 *
 * @param draft 编辑草稿，null 表示弹层关闭
 * @param error 表单校验错误
 * @param availableTools 当前可选工具名
 * @param saving 是否正在保存
 * @param onDismiss 关闭回调
 * @param onNameChange 档案名变化回调
 * @param onSummaryChange 摘要变化回调
 * @param onWhenToUseChange 适用场景变化回调
 * @param onRoleChange 角色指令变化回调
 * @param onExplicitToolsChange 显式工具集变化回调
 * @param onDisabledToolsChange 禁用工具集变化回调
 * @param onAllowWriteChange 写入与命令权限变化回调
 * @param onSave 保存回调
 * @param onDelete 删除回调，仅已有自定义档案展示删除入口
 * @author Joker.X
 */
@Composable
internal fun SubagentProfileEditorDialog(
    draft: SubagentProfileDraft?,
    error: SubagentProfileError?,
    availableTools: List<String>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onNameChange: (String) -> Unit,
    onSummaryChange: (String) -> Unit,
    onWhenToUseChange: (String) -> Unit,
    onRoleChange: (String) -> Unit,
    onExplicitToolsChange: (String) -> Unit,
    onDisabledToolsChange: (String) -> Unit,
    onAllowWriteChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    // 表单快照写入当前组合的草稿与回调，供全局弹层内容读取。
    val state = remember { SubagentSheetState() }
    state.draft = draft
    state.error = error
    state.availableTools = availableTools
    state.saving = saving
    state.onDismiss = onDismiss
    state.onNameChange = onNameChange
    state.onSummaryChange = onSummaryChange
    state.onWhenToUseChange = onWhenToUseChange
    state.onRoleChange = onRoleChange
    state.onExplicitToolsChange = onExplicitToolsChange
    state.onDisabledToolsChange = onDisabledToolsChange
    state.onAllowWriteChange = onAllowWriteChange
    state.onSave = onSave
    state.onDelete = onDelete

    val open = draft != null
    LaunchedEffect(open) {
        if (open) {
            AppBottomSheetState.showContent(
                title = AppBottomSheetState.resolveString(subagentEditorTitle(state.draft)),
                options = AppSheetOptions(
                    // 标题栏左右与其它表单弹层一致：左侧关闭、右侧保存，均带页面同等边距。
                    startAction = {
                        AppIconButton(
                            onClick = state.onDismiss,
                            modifier = Modifier.padding(start = SpaceHorizontalMedium),
                            enabled = !state.saving,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_x),
                                contentDescription = stringResource(AiImplRes.string.ai_subagent_close),
                            )
                        }
                    },
                    endAction = {
                        AppIconButton(
                            onClick = { if (!state.saving) state.onSave() },
                            modifier = Modifier.padding(end = SpaceHorizontalMedium),
                            enabled = !state.saving && state.draft?.readOnly != true,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_check),
                                contentDescription = stringResource(AiImplRes.string.ai_subagent_save),
                            )
                        }
                    },
                    // 内容自带左右边距，弹层不再叠加外框留白。
                    outsideMargin = DpSize.Zero,
                    insideMargin = DpSize.Zero,
                ),
                onDismissRequest = { state.onDismiss() },
                content = { SubagentEditorSheetContent(state = state) },
            )
        } else {
            AppBottomSheetState.hide()
        }
    }
    // 页面离开组合时收起弹层，避免残留内容覆盖其它页面。
    DisposableEffect(Unit) {
        onDispose {
            if (state.draft != null) {
                AppBottomSheetState.hide()
            }
        }
    }
}

/**
 * 子代理档案编辑弹层内容。
 *
 * 基础输入在前，写入与命令权限作为唯一的设置行分组，其后是校验提示、内置说明与删除入口。
 *
 * @param state 表单快照
 * @author Joker.X
 */
@Composable
private fun SubagentEditorSheetContent(state: SubagentSheetState) {
    val settings = LocalAppSettings.current
    // 关闭动画期间草稿可能已置空，内容不再展示。
    val draft = state.draft ?: return
    val editable = !draft.readOnly && !state.saving
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            AppInputView(
                value = draft.name,
                onValueChange = state.onNameChange,
                title = stringResource(AiImplRes.string.ai_subagent_name),
                enabled = editable && draft.nameEditable,
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = draft.summary,
                onValueChange = state.onSummaryChange,
                title = stringResource(AiImplRes.string.ai_subagent_summary),
                enabled = editable,
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = draft.whenToUse,
                onValueChange = state.onWhenToUseChange,
                title = stringResource(AiImplRes.string.ai_subagent_when_to_use),
                enabled = editable,
                singleLine = false,
            )
        }
        item {
            AppInputView(
                value = draft.roleInstruction,
                onValueChange = state.onRoleChange,
                title = stringResource(AiImplRes.string.ai_subagent_role),
                enabled = editable,
                singleLine = false,
            )
        }
        item {
            AppInputView(
                value = draft.explicitTools,
                onValueChange = state.onExplicitToolsChange,
                title = stringResource(AiImplRes.string.ai_subagent_tools),
                enabled = editable,
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = draft.disabledTools,
                onValueChange = state.onDisabledToolsChange,
                title = stringResource(AiImplRes.string.ai_subagent_disabled_tools),
                enabled = editable,
                showClearButton = true,
            )
        }
        item {
            // 写入与命令权限是唯一能放开文件与终端能力的开关，单独成组。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_subagent_allow_write),
                    summary = stringResource(AiImplRes.string.ai_subagent_allow_write_summary),
                    checked = draft.allowFileWriteAndTerminal,
                    onCheckedChange = state.onAllowWriteChange,
                    enabled = editable,
                )
            }
        }
        state.error?.let { failure ->
            item {
                AppText(
                    text = stringResource(subagentErrorText(failure.code)),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                )
            }
        }
        if (state.availableTools.isNotEmpty()) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_subagent_available_tools) + "：" +
                        state.availableTools.joinToString(separator = ", "),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        if (draft.builtin) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_subagent_builtin_readonly),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        if (draft.existing && !draft.builtin) {
            item {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_subagent_delete),
                    onClick = state.onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.saving,
                    tone = AppTextButtonTone.FILLED,
                    containerColor = AppColors.error,
                )
            }
        }
    }
}

/**
 * 弹层标题资源。
 *
 * @param draft 编辑草稿，null 时按新建处理
 * @return 标题资源 id
 * @author Joker.X
 */
private fun subagentEditorTitle(draft: SubagentProfileDraft?): Int = when {
    draft == null -> AiImplRes.string.ai_subagent_new_title
    draft.builtin -> AiImplRes.string.ai_subagent_view_title
    draft.existing -> AiImplRes.string.ai_subagent_edit_title
    else -> AiImplRes.string.ai_subagent_new_title
}

/**
 * 表单校验错误文案资源。
 *
 * @param code 校验失败原因
 * @return 字符串资源 id
 * @author Joker.X
 */
private fun subagentErrorText(code: SubagentProfileErrorCode): Int = when (code) {
    SubagentProfileErrorCode.NAME_INVALID -> AiImplRes.string.ai_subagent_error_name
    SubagentProfileErrorCode.SUMMARY_REQUIRED -> AiImplRes.string.ai_subagent_error_summary
    SubagentProfileErrorCode.ROLE_REQUIRED -> AiImplRes.string.ai_subagent_error_role
}

/**
 * 编辑弹层浅色与深色预览。
 *
 * 展示已填写摘要、适用场景、角色指令与工具集的编辑形态，用于检查输入卡片、权限分组、工具清单与删除入口。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentProfileEditorDialogPreview() {
    AppTheme {
        SubagentEditorSheetContent(
            state = SubagentSheetState().apply {
                draft = SubagentProfileDraft(
                    name = "log-auditor",
                    summary = "日志审计与异常定位",
                    whenToUse = "需要从大量日志中定位崩溃原因时使用",
                    roleInstruction = "你是日志审计子代理。定位异常堆栈、给出时间线与根因判断。",
                    explicitTools = "get_logcat, grep_files",
                    disabledTools = "",
                    allowFileWriteAndTerminal = false,
                    existing = true,
                )
                availableTools = listOf("get_logcat", "grep_files", "read_file")
            },
        )
    }
}
