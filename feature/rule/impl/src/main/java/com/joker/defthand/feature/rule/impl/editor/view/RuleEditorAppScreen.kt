package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorGroupCard
import com.joker.defthand.feature.rule.impl.preview.RuleEditorAppPreviewStateProvider
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorAppViewModel
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.runtime.LaunchedEffect
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用编辑页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleEditorAppRoute(
    navKey: RuleRoutes.RuleEditorApp,
    viewModel: RuleEditorAppViewModel = hiltViewModel<
        RuleEditorAppViewModel,
        RuleEditorAppViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 页面状态：应用名称与该应用的规则组
    // 页面状态：当前应用规则组列表与校验结果
    val uiState by viewModel.uiState.collectAsState()

    // AI 写规则状态：右上角入口生成的选择器候选与提示
    val aiAuthoring by viewModel.aiAuthoring.collectAsState()

    RuleEditorAppScreen(
        uiState = uiState,
        aiAuthoring = aiAuthoring,
        onAskAiForRule = viewModel::onAskAiForRule,
        onApplyAiSelector = viewModel::onApplyAiSelector,
        onDismissAi = viewModel::onDismissAi,
        onOpenGroup = viewModel::onOpenGroup,
        onAddGroup = viewModel::onAddGroup,
        onDeleteGroup = viewModel::onDeleteGroup,
        onDuplicateGroup = viewModel::onDuplicateGroup,
    )
}

/**
 * 应用编辑页面
 *
 * 应用是规则组的上一层容器：页面标题是应用名称、副标题是包名，内容是该应用的规则组列表。
 * 应用的改名与删除在应用列表的卡片上完成；规则组的增删改在列表里直接完成，没有需要保存的表单字段。
 *
 * @param uiState 页面状态
 * @param onOpenGroup 进入规则组编辑回调
 * @param onAddGroup 新建规则组回调
 * @param onDeleteGroup 删除规则组回调
 * @param onDuplicateGroup 复制规则组回调
 * @author Joker.X
 */
@Composable
fun RuleEditorAppScreen(
    uiState: RuleEditorAppUiState = RuleEditorAppUiState(),
    onOpenGroup: (RuleEditorGroupRow) -> Unit = {},
    onAddGroup: () -> Unit = {},
    onDeleteGroup: (RuleEditorGroupRow) -> Unit = {},
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit = { _, _ -> },
    aiAuthoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
    onAskAiForRule: (String) -> Unit = {},
    onApplyAiSelector: (String) -> Unit = {},
    onDismissAi: () -> Unit = {},
) {
    // AI 候选与提示：与订阅页、规则组页共用同一套交互
    LaunchedEffect(aiAuthoring.suggestions, aiAuthoring.message) {
        val suggestion = aiAuthoring.suggestions.firstOrNull()
        when {
            suggestion != null -> AppDialogState.confirm(
                title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_suggestion_title),
                summary = AppDialogState.resolveString(
                    RuleRes.string.rule_editor_ai_suggestion_summary,
                    suggestion.selector,
                    suggestion.matchCount,
                ),
                confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_apply),
                cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                onConfirm = {
                    onApplyAiSelector(suggestion.selector)
                    onDismissAi()
                },
            )

            aiAuthoring.message != null -> AppDialogState.confirm(
                title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
                summary = aiAuthoring.message,
                confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_confirm),
                onConfirm = onDismissAi,
            )
        }
    }

    AppScaffold(
        titleText = uiState.title,
        // 右上角 AI 入口：为当前应用写一条规则（四个编辑页位置一致）
        topBarActions = {
// 暂时屏蔽 AI 写规则入口（生成链路待完善，定稿后取消注释即可恢复）
//             // AI 入口暂由开关隐藏：生成链路还在打磨，定稿后改 RuleEditorAiEntry.ENABLED 即可恢复
//             if (RuleEditorAiEntry.ENABLED) {
//                 IconButton(
//                     onClick = {
//                         AppDialogState.input(
//                             title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
//                             label = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_intent_hint),
//                             onConfirm = { keyword -> if (keyword.isNotBlank()) onAskAiForRule(keyword) },
//                         )
//                     },
//                 ) {
//                     CommonIcon(
//                         painter = painterResource(RuleRes.drawable.ic_apple_writing_tools),
//                         contentDescription = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
//                     )
//                 }
//             }  
        },
        subtitle = uiState.appId,
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleEditorAppContent(
            contentPadding = paddingValues,
            uiState = uiState,
            onOpenGroup = onOpenGroup,
            onAddGroup = onAddGroup,
            onDeleteGroup = onDeleteGroup,
            onDuplicateGroup = onDuplicateGroup,
        )
    }
}

/**
 * 应用编辑页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onOpenGroup 进入规则组编辑回调
 * @param onAddGroup 新建规则组回调
 * @param onDeleteGroup 删除规则组回调
 * @param onDuplicateGroup 复制规则组回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorAppContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorAppUiState,
    onOpenGroup: (RuleEditorGroupRow) -> Unit,
    onAddGroup: () -> Unit,
    onDeleteGroup: (RuleEditorGroupRow) -> Unit,
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit,
) {
    val sectionTitle = stringResource(RuleRes.string.rule_group_detail_title)
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (uiState.loaded && uiState.groups.isEmpty()) {
            animatedPageItem(key = "app-groups-empty") {
                AppColumn {
                    AppPreferenceCategory(title = sectionTitle)
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_editor_rules_empty),
                            titleColor = AppColors.onSurfaceContainerVariant,
                        )
                    }
                }
            }
        }
        uiState.groups.forEachIndexed { index, row ->
            val card: @Composable () -> Unit = {
                RuleEditorGroupCard(
                    row = row,
                    onDelete = {
                        AppDialogState.confirm(
                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete),
                            summary = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete_text),
                            confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                            cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                            onConfirm = { onDeleteGroup(row) },
                        )
                    },
                    onOpen = { onOpenGroup(row) },
                    onDuplicate = {
                        onDuplicateGroup(
                            row,
                            AppDialogState.resolveString(RuleRes.string.rule_editor_group_copy_name, row.name),
                        )
                    },
                )
            }
            animatedPageItem(key = "app-group-${row.groupKey}-$index") {
                if (index == 0) {
                    AppColumn {
                        AppPreferenceCategory(title = sectionTitle)
                        card()
                    }
                } else {
                    card()
                }
            }
        }
        // 新增规则组放在列表末尾，配主题色
        animatedPageItem(key = "app-group-add") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppArrowPreference(
                        title = stringResource(RuleRes.string.rule_editor_group_add_app),
                        onClick = onAddGroup,
                    )
                }
            }
        }
    }
}

/**
 * 应用编辑页面浅色预览
 *
 * @param uiState 预览状态
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleEditorAppPreview(
    @PreviewParameter(RuleEditorAppPreviewStateProvider::class) uiState: RuleEditorAppUiState,
) {
    AppTheme {
        RuleEditorAppScreen(uiState = uiState)
    }
}

/**
 * 应用编辑页面深色预览
 *
 * @param uiState 预览状态
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleEditorAppPreviewDark(
    @PreviewParameter(RuleEditorAppPreviewStateProvider::class) uiState: RuleEditorAppUiState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorAppScreen(uiState = uiState)
    }
}
