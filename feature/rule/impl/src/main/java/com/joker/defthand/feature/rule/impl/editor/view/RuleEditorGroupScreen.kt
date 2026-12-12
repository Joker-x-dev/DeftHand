package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCollapsibleCard
import com.joker.defthand.feature.rule.impl.editor.component.resetMatchIconRes
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorTextFieldGroup
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSwitchGroup
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorBlockingBar
import com.joker.defthand.feature.rule.impl.editor.component.actionLabelRes
import com.joker.defthand.feature.rule.impl.editor.component.resetMatchLabelRes
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldListCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAddButton
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.resolveText
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherTarget
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSwitchCard
import com.joker.defthand.feature.rule.impl.preview.RuleEditorGroupPreviewStateProvider
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupSwitchField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorGroupViewModel
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组编辑页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleEditorGroupRoute(
    navKey: RuleRoutes.RuleEditorGroup,
    viewModel: RuleEditorGroupViewModel = hiltViewModel<
        RuleEditorGroupViewModel,
        RuleEditorGroupViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 规则组草稿、校验结果与组内规则条目。
    // 页面状态：规则组草稿、校验结果与规则列表
    val uiState by viewModel.uiState.collectAsState()

    // AI 写规则状态：右上角入口生成的选择器候选与提示
    val aiAuthoring by viewModel.aiAuthoring.collectAsState()

    RuleEditorGroupScreen(
        uiState = uiState,
        // AI 写规则：生成结果作为本组的新规则
        aiAuthoring = aiAuthoring,
        onAskAiForRule = viewModel::onAskAiForRule,
        onApplyAiSelector = viewModel::onApplyAiSelector,
        onDismissAi = viewModel::onDismissAi,
        onTextChange = viewModel::onTextChange,
        onSwitchChange = viewModel::onSwitchChange,
        onListChange = viewModel::onListChange,
        onResetMatchChange = viewModel::onResetMatchChange,
        onVersionCodeChange = viewModel::onVersionCodeChange,
        onVersionNameChange = viewModel::onVersionNameChange,
        onAppExceptionAdd = viewModel::onAppExceptionAdd,
        onAppExceptionRemove = viewModel::onAppExceptionRemove,
        onAddRule = viewModel::onAddRule,
        onOpenRule = viewModel::onOpenRule,
        onDeleteRule = viewModel::onDeleteRule,
        onDuplicateRule = viewModel::onDuplicateRule,
    )

    // 离开页面时冲刷尚未落盘的改动：编辑模式所有改动都是实时的，返回不应丢内容
    DisposableEffect(Unit) {
        onDispose { viewModel.flushPendingChanges() }
    }
}

/**
 * 规则组编辑页面骨架
 *
 * @param uiState 页面状态
 * @param onTextChange 文本与数值字段变更回调
 * @param onSwitchChange 开关字段变更回调
 * @param onListChange 字符串列表字段变更回调
 * @param onResetMatchChange 匹配状态重置时机变更回调
 * @param onVersionCodeChange 版本号匹配器变更回调
 * @param onVersionNameChange 版本名匹配器变更回调
 * @param onAppExceptionAdd 新增应用例外回调
 * @param onAppExceptionRemove 删除应用例外回调
 * @param onAddRule 新建规则回调
 * @param onOpenRule 进入规则编辑回调
 * @param onDeleteRule 删除规则回调
 * @param onDuplicateRule 复制规则回调，复制体名称由页面按当前语言生成
 * @author Joker.X
 */
@Composable
fun RuleEditorGroupScreen(
    uiState: RuleEditorGroupUiState = RuleEditorGroupUiState(),
    aiAuthoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
    onAskAiForRule: (String) -> Unit = {},
    onApplyAiSelector: (String) -> Unit = {},
    onDismissAi: () -> Unit = {},
    onTextChange: (GroupTextField, String) -> Unit = { _, _ -> },
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit = { _, _ -> },
    onListChange: (GroupListField, List<String>) -> Unit = { _, _ -> },
    onResetMatchChange: (String?) -> Unit = {},
    onVersionCodeChange: (IntMatcherDraft?) -> Unit = {},
    onVersionNameChange: (StringMatcherDraft?) -> Unit = {},
    onAppExceptionAdd: (String) -> Unit = {},
    onAppExceptionRemove: (String) -> Unit = {},
    onAddRule: () -> Unit = {},
    onOpenRule: (RuleEditorRuleRow) -> Unit = {},
    onDeleteRule: (RuleEditorRuleRow) -> Unit = {},
    onDuplicateRule: (RuleEditorRuleRow, String?) -> Unit = { _, _ -> },
) {
    val title = when {
        uiState.isNew && uiState.isGlobal -> stringResource(RuleRes.string.rule_editor_group_add_global)
        uiState.isNew -> stringResource(RuleRes.string.rule_editor_group_add_app)
        else -> uiState.draft.name.ifBlank { stringResource(RuleRes.string.rule_group_detail_title) }
    }
    val subtitle = if (uiState.isGlobal) {
        stringResource(RuleRes.string.rule_editor_tab_global)
    } else {
        uiState.appName ?: uiState.appId.orEmpty()
    }

    // AI 候选与提示：三个编辑页共用同一套弹窗交互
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
        titleText = title,
        // 右上角 AI 入口：为本规则组写一条规则（与订阅页、规则页位置一致）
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
        subtitle = subtitle,
        onBackClick = { navigateBack() },
        // 编辑模式实时落盘，不需要保存按钮：底部只放阻断提示与「添加规则」主操作。
        // 「添加规则」原先排在规则列表末尾，实测会被系统导航栏压住、几乎点不到，这里改为吸底。
        bottomBar = {
            if (!uiState.missing) {
                AppColumn(modifier = Modifier.padding(bottom = bottomSafeArea())) {
                    RuleEditorBlockingBar(
                        blockingMessages = uiState.validation.issues
                            .filter { it.isBlocking }
                            .take(MAX_BLOCKING_MESSAGES)
                            .map { it.resolveText() },
                    )
                    AppColumn(
                        modifier = Modifier.padding(
                            horizontal = SpaceHorizontalMedium,
                            vertical = SpaceVerticalSmall,
                        ),
                    ) {
                        RuleEditorAddButton(
                            textResId = RuleRes.string.rule_editor_rule_add,
                            onClick = onAddRule,
                        )
                    }
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        if (uiState.missing) {
            EmptyData(
                message = RuleRes.string.rule_editor_group_missing,
                subtitle = null,
            )
        } else {
            RuleEditorGroupContent(
                contentPadding = paddingValues,
                uiState = uiState,
                onTextChange = onTextChange,
                onSwitchChange = onSwitchChange,
                onListChange = onListChange,
                onResetMatchChange = onResetMatchChange,
                onVersionCodeChange = onVersionCodeChange,
                onVersionNameChange = onVersionNameChange,
                onAddRule = onAddRule,
                onOpenRule = onOpenRule,
                onDeleteRule = onDeleteRule,
                onDuplicateRule = onDuplicateRule,
                onAppExceptionAdd = onAppExceptionAdd,
                onAppExceptionRemove = onAppExceptionRemove,
            )
        }
    }
}

/**
 * 规则组编辑页面内容
 *
 * 区块按「基础信息 → 重置匹配 → 作用范围 → 全局选项 → 高级参数 → 快照与示例 → 组内规则」组织，
 * 高级参数默认折叠，避免常用字段被时限与次数参数挤到屏幕外。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onTextChange 文本与数值字段变更回调
 * @param onSwitchChange 开关字段变更回调
 * @param onListChange 字符串列表字段变更回调
 * @param onResetMatchChange 匹配状态重置时机变更回调
 * @param onVersionCodeChange 版本号匹配器变更回调
 * @param onVersionNameChange 版本名匹配器变更回调
 * @param onAddRule 新建规则回调
 * @param onOpenRule 进入规则编辑回调
 * @param onDeleteRule 删除规则回调
 * @param onDuplicateRule 复制规则回调
 * @param onAppExceptionAdd 新增应用例外回调
 * @param onAppExceptionRemove 删除应用例外回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorGroupContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorGroupUiState,
    onTextChange: (GroupTextField, String) -> Unit,
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit,
    onListChange: (GroupListField, List<String>) -> Unit,
    onResetMatchChange: (String?) -> Unit,
    onVersionCodeChange: (IntMatcherDraft?) -> Unit,
    onVersionNameChange: (StringMatcherDraft?) -> Unit,
    onAddRule: () -> Unit,
    onOpenRule: (RuleEditorRuleRow) -> Unit,
    onDeleteRule: (RuleEditorRuleRow) -> Unit,
    onDuplicateRule: (RuleEditorRuleRow, String?) -> Unit,
    onAppExceptionAdd: (String) -> Unit,
    onAppExceptionRemove: (String) -> Unit,
) {
    // 高级参数默认折叠，展开状态在页面内保持。
    var advancedExpanded by remember { mutableStateOf(false) }
    // 匹配器编辑对象，为空表示弹层关闭。
    val scope = uiState.scope
    val draft = uiState.draft
    // 已加入应用例外的包名，用于在选择器中标记「已在订阅中」。
    val usedAppIds = remember(draft.apps) { draft.apps.orEmpty().map { it.id }.toSet() }
    // 包名到应用名的映射在组合里构建成本高，按已安装应用列表缓存
    val appNames = remember(uiState.installedApps) {
        uiState.installedApps.associate { it.appId to it.name }
    }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "group-basic-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_group_section_basic, topSpacing = 0.dp)
        }
        item(key = "group-basic-fields") {
            RuleEditorTextFieldGroup(
                fields = GroupTextField.basicOf(scope),
                valueOf = { field -> (field as GroupTextField).valueOf(draft) },
                onValueChange = { field, value -> onTextChange(field as GroupTextField, value) },
            )
        }
        item(key = "group-basic-switches") {
            RuleEditorSwitchCard(
                fields = GroupSwitchField.basicOf(scope),
                draft = draft,
                onSwitchChange = onSwitchChange,
            )
        }
        item(key = "group-reset-match") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppDropdownPreference(
                    // 选项只放中文说法；未设置与「每次打开新页面」等价，不再单列一项「默认」
                    items = RuleEditorOptions.RESET_MATCHES.map { value ->
                        resetMatchLabelRes(value)?.let { resId -> stringResource(resId) } ?: value
                    },
                    selectedIndex = RuleEditorOptions.RESET_MATCHES
                        .indexOf(draft.resetMatch)
                        .let { if (it < 0) DEFAULT_RESET_MATCH_INDEX else it },
                    title = stringResource(RuleRes.string.rule_editor_group_reset_match),
                    // 菜单项按重置范围给出页面、重置与应用图标。
                    itemIcons = RuleEditorOptions.RESET_MATCHES.map { value -> resetMatchIconRes(value) },
                    onSelectedIndexChange = { index ->
                        onResetMatchChange(RuleEditorOptions.RESET_MATCHES.getOrNull(index))
                    },
                )
            }
        }
        if (!uiState.isGlobal) {
            item(key = "group-scope-heading") {
                SectionHeading(titleResId = RuleRes.string.rule_editor_group_section_scope)
            }
            item(key = "group-activity-ids") {
                ListFieldSection(
                    field = GroupListField.ACTIVITY_IDS,
                    draft = draft,
                    onListChange = onListChange,
                )
            }
            item(key = "group-exclude-activity-ids") {
                ListFieldSection(
                    field = GroupListField.EXCLUDE_ACTIVITY_IDS,
                    draft = draft,
                    onListChange = onListChange,
                )
            }
            item(key = "group-version-heading") {
                SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_version)
            }
            item(key = "group-version-matchers") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                    AppListGroup {
                        item(key = "group-version-code") {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_editor_matcher_version_code),
                                summary = RuleEditorMatcherTarget.of(draft.versionCode).compactText()
                                    .ifEmpty { stringResource(RuleRes.string.rule_editor_info_not_set) },
                                onClick = {
                                    RuleEditorMatcherSheet.show(
                                        target = RuleEditorMatcherTarget.of(draft.versionCode),
                                        onConfirm = { edited -> onVersionCodeChange(edited.toIntMatcher()) },
                                        onClear = { onVersionCodeChange(null) },
                                    )
                                },
                            )
                        }
                        item(key = "group-version-name") {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_editor_matcher_version_name),
                                summary = RuleEditorMatcherTarget.of(draft.versionName).compactText()
                                    .ifEmpty { stringResource(RuleRes.string.rule_editor_info_not_set) },
                                onClick = {
                                    RuleEditorMatcherSheet.show(
                                        target = RuleEditorMatcherTarget.of(draft.versionName),
                                        onConfirm = { edited -> onVersionNameChange(edited.toStringMatcher()) },
                                        onClear = { onVersionNameChange(null) },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        if (uiState.isGlobal) {
            item(key = "group-global-heading") {
                SectionHeading(titleResId = RuleRes.string.rule_editor_group_section_global)
            }
            // 应用例外逐条作为独立列表条目：可能有上百条，放在同一张卡片里会一次性组合全部行
            val appExceptions = draft.apps.orEmpty()
            if (appExceptions.isEmpty()) {
                item(key = "group-app-exceptions-empty") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_editor_group_app_exceptions_empty),
                            summary = stringResource(RuleRes.string.rule_editor_group_app_exceptions_hint),
                        )
                    }
                }
            } else {
                items(
                    count = appExceptions.size,
                    key = { index -> "group-app-exception-${appExceptions[index].id}" },
                ) { index ->
                    val app = appExceptions[index]
                    AppCard(modifier = Modifier.fillMaxWidth().animateItem()) {
                        RuleEditorFieldRow(
                            title = appNames[app.id] ?: app.id,
                            summary = app.id,
                            leading = { AppIcon(name = appNames[app.id] ?: app.id, icon = rememberAppIconByPackage(app.id)) },
                            actions = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                    onClick = { onAppExceptionRemove(app.id) },
                                )
                            },
                        )
                    }
                }
            }
                item(key = "group-app-exceptions-add") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_editor_group_app_exceptions_add),
                            onClick = {
                                RuleEditorAppPickerSheet.show(
                                    installed = uiState.installedApps,
                                    usedAppIds = usedAppIds,
                                    onPick = onAppExceptionAdd,
                                    onManualInput = {
                                        AppDialogState.input(
                                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_pick),
                                            label = AppDialogState.resolveString(RuleRes.string.rule_editor_app_id_hint),
                                            onConfirm = { text ->
                                                val appId = text.trim()
                                                if (appId.isNotEmpty()) {
                                                    onAppExceptionAdd(appId)
                                                }
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    }
                }
        }
        item(key = "group-advanced") {
            // 标题行单独成卡；展开后输入卡与设置卡落在页面背景上，不再卡片套卡片
            RuleEditorCollapsibleCard(
                collapsedTitleResId = RuleRes.string.rule_editor_group_advanced_expand,
                expandedTitleResId = RuleRes.string.rule_editor_group_advanced_collapse,
                expanded = advancedExpanded,
                onToggle = { advancedExpanded = !advancedExpanded },
            ) {
                RuleEditorTextFieldGroup(
                    fields = GroupTextField.advancedOf(scope),
                    valueOf = { field -> (field as GroupTextField).valueOf(draft) },
                    onValueChange = { field, value -> onTextChange(field as GroupTextField, value) },
                )
                // 开关设置行收敛进卡片：与输入框之间靠卡片边界断组，不再叠一条手写分隔线
                if (GroupSwitchField.advancedOf(scope).isNotEmpty()) {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        RuleEditorSwitchGroup(
                            fields = GroupSwitchField.advancedOf(scope),
                            draft = draft,
                            onSwitchChange = onSwitchChange,
                        )
                    }
                }
            }
        }
        item(key = "group-rules-heading") {
            // 标题只保留规则条数；新增入口固定在底部操作栏
            SectionHeading(
                titleText = stringResource(
                    RuleRes.string.rule_editor_group_section_rules,
                    uiState.rules.size,
                ),
            )
        }
        // 存在"不会触发"的规则时给一条汇总：这类问题原先只在单个规则里隐含，列表看不出
        uiState.rules.count { row -> row.problemResId != null }.takeIf { count -> count > 0 }?.let { count ->
            item(key = "group-rules-problem") {
                AppText(
                    text = stringResource(RuleRes.string.rule_editor_group_rules_problem_count, count),
                    level = AppTextLevel.LABEL,
                    color = AppColors.error,
                )
            }
        }
        if (uiState.rules.isEmpty()) {
            item(key = "group-rules-empty") {
                AppText(
                    text = stringResource(RuleRes.string.rule_editor_rules_empty),
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceContainerVariant,
                )
            }
        } else {
            items(
                count = uiState.rules.size,
                key = { index -> "group-rule-${uiState.rules[index].ruleKey}-$index" },
            ) { index ->
                val row = uiState.rules[index]
                // 删除与复制会改变列表，条目自带位置与淡入淡出动画，避免列表硬跳
                Box(modifier = Modifier.animateItem()) {
                    RuleEditorRuleCard(
                        row = row,
                        onOpen = { onOpenRule(row) },
                        onDuplicate = {
                            onDuplicateRule(
                                row,
                                row.name?.let { name ->
                                    AppDialogState.resolveString(RuleRes.string.rule_editor_rule_copy_name, name)
                                },
                            )
                        },
                        onDelete = {
                            AppDialogState.confirm(
                                title = AppDialogState.resolveString(RuleRes.string.rule_editor_rule_delete),
                                summary = AppDialogState.resolveString(RuleRes.string.rule_editor_rule_delete_text),
                                confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                                cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                                onConfirm = { onDeleteRule(row) },
                            )
                        },
                    )
                }
            }
        }
    }


}

/**
 * 规则组的列表字段。
 *
 * 用统一的字段卡片承载：字段名与说明在卡片首行，逐条取值一行一条，添加行主题色可点。
 * 界面地址、快照地址等字段都很长，逐行展示便于核对与单独删除。
 *
 * @param field 字段
 * @param draft 规则组草稿
 * @param onListChange 列表变更回调
 * @author Joker.X
 */
@Composable
private fun ListFieldSection(
    field: GroupListField,
    draft: GroupDraft,
    onListChange: (GroupListField, List<String>) -> Unit,
) {
    val values = field.valueOf(draft)
    RuleEditorFieldListCard(
        fieldTitleResId = field.labelResId,
        fieldSummaryResId = field.hintResId,
        itemCount = values.size,
        onAdd = {
            AppDialogState.input(
                title = AppDialogState.resolveString(field.labelResId),
                label = AppDialogState.resolveString(RuleRes.string.rule_editor_list_add),
                initialValue = "",
                keyboardType = KeyboardType.Text,
                onConfirm = { text ->
                    if (text.isNotBlank()) {
                        onListChange(field, values + text.trim())
                    }
                },
            )
        },
    ) { index ->
        RuleEditorFieldRow(
            title = values.getOrNull(index).orEmpty(),
            actions = {
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                    onClick = { onListChange(field, values.filterIndexed { i, _ -> i != index }) },
                )
            },
        )
    }
}

/**
 * 组内规则条目。
 *
 * 规则字段在规则编辑页维护，这里只展示定位信息与选择器摘要；选择器摘要使用等宽字体，
 * 便于与规则作者给出的书写形式对照。
 *
 * @param row 规则条目
 * @param onOpen 进入规则编辑回调
 * @param onDuplicate 复制规则回调
 * @param onDelete 删除规则回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorRuleCard(
    row: RuleEditorRuleRow,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val fallbackName = stringResource(RuleRes.string.rule_editor_rule_untitled)
    // 标题用规则名，编号作为副标题：编号是规则之间互相引用的凭据，但对普通用户不该占主位
    val title = row.name ?: fallbackName
    val summary = buildString {
        append(actionLabelRes(row.action)?.let { resId -> stringResource(resId) } ?: row.action)
        row.ruleKey?.let { key ->
            append(" · ")
            append(stringResource(RuleRes.string.rule_editor_field_rule_key))
            append(" ")
            append(key)
        }
    }
    val selectorText = row.selectorPreview ?: stringResource(RuleRes.string.rule_editor_rule_no_selector)
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 左侧整行进入规则编辑，右侧复制与删除是独立操作，用竖分隔线隔开。
        AppActionWithDividerPreference(
            title = title,
            summary = summary,
            onClick = onOpen,
            trailing = {
                // 动作按钮之间必须有间距：直接并排会贴在一起看不出是两个按钮
                AppRow(
                    fillMaxWidth = false,
                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                ) {
                    // 复制用复制图标：加号会被理解成「新增」，与真实含义不符
                    CardActionButton(
                        icon = painterResource(CoreRes.drawable.ic_tabler_copy),
                        contentDescription = stringResource(RuleRes.string.rule_editor_rule_copy),
                        onClick = onDuplicate,
                    )
                    CardActionButton(
                        icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                        onClick = onDelete,
                    )
                }
            },
            bottomAction = {
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                    // 规则无法触发时在列表里直接说明原因，不必逐条点进去才发现
                    row.problemResId?.let { resId ->
                        AppText(
                            text = stringResource(resId),
                            level = AppTextLevel.LABEL,
                            color = AppColors.error,
                        )
                    }
                    AppText(
                        text = selectorText,
                        style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            },
        )
    }
}

/** 重置匹配下拉中「跟随默认」项的下标。 */
private const val DEFAULT_RESET_MATCH_INDEX = 0

/** 吸底操作栏最多展示的阻断问题条数，避免提示撑满屏幕。 */
private const val MAX_BLOCKING_MESSAGES = 2

/**
 * 规则组编辑页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleEditorGroupPreview(
    // 预览数据覆盖全局规则组与应用规则组两种形态。
    @PreviewParameter(RuleEditorGroupPreviewStateProvider::class) state: RuleEditorGroupUiState,
) {
    AppTheme {
        RuleEditorGroupScreen(uiState = state)
    }
}

/**
 * 规则组编辑页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleEditorGroupPreviewDark(
    // 预览数据覆盖全局规则组与应用规则组两种形态。
    @PreviewParameter(RuleEditorGroupPreviewStateProvider::class) state: RuleEditorGroupUiState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorGroupScreen(uiState = state)
    }
}
