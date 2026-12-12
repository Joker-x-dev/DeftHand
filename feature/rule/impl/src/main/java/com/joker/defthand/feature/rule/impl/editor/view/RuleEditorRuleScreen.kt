package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.PaddingValues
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
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import androidx.compose.runtime.LaunchedEffect
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.state.AppBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCollapsibleCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorTextFieldGroup
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorTriStateGroup
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorBlockingBar
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldListCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorActionCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherTarget
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorPositionCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSelectorSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSwipeCard
import com.joker.defthand.feature.rule.impl.editor.component.resolveText
import com.joker.defthand.feature.rule.impl.preview.RuleEditorRulePreviewStateProvider
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleInheritSwitchField
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleListField
import com.joker.defthand.feature.rule.api.model.RuleMatcherField
import com.joker.defthand.feature.rule.api.model.RuleSelectorField
import com.joker.defthand.feature.rule.api.model.RuleTextField
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SwipeDraft
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorRuleViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 吸底操作栏最多展示的阻断问题条数，避免提示撑满屏幕。 */
private const val MAX_BLOCKING_MESSAGES = 2

/**
 * 规则编辑页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleEditorRuleRoute(
    navKey: RuleRoutes.RuleEditorRule,
    viewModel: RuleEditorRuleViewModel = hiltViewModel<
        RuleEditorRuleViewModel,
        RuleEditorRuleViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 规则草稿、所属规则组草稿与校验结果。
    val uiState by viewModel.uiState.collectAsState()

    RuleEditorRuleScreen(
        uiState = uiState,
        onTextChange = viewModel::onTextChange,
        onInheritNumberChange = viewModel::onInheritNumberChange,
        onInheritSwitchChange = viewModel::onInheritSwitchChange,
        onActionChange = viewModel::onActionChange,
        onPositionEnabledChange = viewModel::onPositionEnabledChange,
        onPositionChange = viewModel::onPositionChange,
        onSwipeEnabledChange = viewModel::onSwipeEnabledChange,
        onSwipeChange = viewModel::onSwipeChange,
        onSelectorChange = viewModel::onSelectorChange,
        onPreKeysChange = viewModel::onPreKeysChange,
        onListChange = viewModel::onListChange,
        onVersionCodeChange = viewModel::onVersionCodeChange,
        onVersionNameChange = viewModel::onVersionNameChange,
        onAppsOverrideChange = viewModel::onAppsOverrideChange,
        onAppExceptionAdd = viewModel::onAppExceptionAdd,
        onAppExceptionRemove = viewModel::onAppExceptionRemove,
        matchState = viewModel.matchState,
        onTestSelector = viewModel::onTestSelector,
        onSelectSnapshot = viewModel::onSelectSnapshot,
        onCaptureSnapshot = viewModel::onCaptureSnapshot,
        onAuthorSelectorForNode = viewModel::onAuthorSelectorForNode,
        onAuthorSelectorByKeyword = viewModel::onAuthorSelectorByKeyword,
        onDismissAuthoring = viewModel::onDismissAuthoring,
        onDismissMatch = viewModel::onDismissMatch,
    )

    // 离开页面时冲刷尚未落盘的改动：编辑模式所有改动都是实时的，返回不应丢内容
    DisposableEffect(Unit) {
        onDispose { viewModel.flushPendingChanges() }
    }
}

/**
 * 规则编辑页面骨架
 *
 * @param uiState 页面状态
 * @param onTextChange 规则自身文本字段变更回调
 * @param onInheritNumberChange 可继承数值字段变更回调
 * @param onInheritSwitchChange 可继承三态开关变更回调
 * @param onActionChange 动作变更回调
 * @param onPositionEnabledChange 坐标启用切换回调
 * @param onPositionChange 坐标变更回调
 * @param onSwipeEnabledChange 滑动启用切换回调
 * @param onSwipeChange 滑动参数变更回调
 * @param onSelectorChange 选择器字段变更回调
 * @param onPreKeysChange 前置键变更回调
 * @param onListChange 可继承列表字段变更回调
 * @param onVersionCodeChange 版本号匹配器变更回调
 * @param onVersionNameChange 版本名匹配器变更回调
 * @param onAppsOverrideChange 规则级应用例外覆盖开关回调
 * @param onAppExceptionAdd 新增规则级应用例外回调
 * @param onAppExceptionRemove 删除规则级应用例外回调
 * @param matchState 试匹配状态流
 * @param onTestSelector 试匹配回调
 * @param onSelectSnapshot 切换试匹配快照回调
 * @param onCaptureSnapshot 采集当前页面快照回调
 * @param onAuthorSelectorForNode 用 AI 为目标节点写选择器回调
 * @param onDismissAuthoring 清理 AI 写选择器状态回调
 * @param onDismissMatch 关闭试匹配回调
 * @author Joker.X
 */
@Composable
fun RuleEditorRuleScreen(
    uiState: RuleEditorRuleUiState = RuleEditorRuleUiState(),
    onTextChange: (RuleTextField, String) -> Unit = { _, _ -> },
    onInheritNumberChange: (RuleInheritNumberField, String) -> Unit = { _, _ -> },
    onInheritSwitchChange: (RuleInheritSwitchField, Boolean?) -> Unit = { _, _ -> },
    onActionChange: (String) -> Unit = {},
    onPositionEnabledChange: (Boolean) -> Unit = {},
    onPositionChange: (PositionDraft?) -> Unit = {},
    onSwipeEnabledChange: (Boolean) -> Unit = {},
    onSwipeChange: (SwipeDraft?) -> Unit = {},
    onSelectorChange: (RuleSelectorField, List<String>) -> Unit = { _, _ -> },
    onPreKeysChange: (List<String>) -> Unit = {},
    onListChange: (RuleListField, List<String>?) -> Unit = { _, _ -> },
    onVersionCodeChange: (IntMatcherDraft?) -> Unit = {},
    onVersionNameChange: (StringMatcherDraft?) -> Unit = {},
    onAppsOverrideChange: (Boolean) -> Unit = {},
    onAppExceptionAdd: (String) -> Unit = {},
    onAppExceptionRemove: (String) -> Unit = {},
    matchState: StateFlow<RuleEditorMatchUiState> = MutableStateFlow(RuleEditorMatchUiState()),
    onTestSelector: (String) -> Unit = {},
    onSelectSnapshot: (Long) -> Unit = {},
    onCaptureSnapshot: () -> Unit = {},
    onAuthorSelectorForNode: (Int, String) -> Unit = { _, _ -> },
    onAuthorSelectorByKeyword: (String) -> Unit = {},
    onDismissAuthoring: () -> Unit = {},
    onDismissMatch: () -> Unit = {},
) {
    val title = uiState.draft.name?.takeIf { it.isNotBlank() }
        ?: stringResource(RuleRes.string.rule_editor_rule_untitled)
    AppScaffold(
        titleText = if (uiState.isNew) stringResource(RuleRes.string.rule_editor_rule_create) else title,
        // 顶栏入口：说不出节点属性时，直接给一句话让 AI 在最近快照里按关键词找目标再写选择器
        topBarActions = {
// 暂时屏蔽 AI 写规则入口（生成链路待完善，定稿后取消注释即可恢复）
//             // AI 入口暂由开关隐藏：生成链路还在打磨，定稿后改 RuleEditorAiEntry.ENABLED 即可恢复
//             if (RuleEditorAiEntry.ENABLED) {
//                 IconButton(
//                     onClick = {
//                         AppDialogState.input(
//                             title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
//                             label = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_intent_hint),
//                             onConfirm = { keyword ->
//                                 if (keyword.isNotBlank()) onAuthorSelectorByKeyword(keyword)
//                             },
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
        subtitle = uiState.groupName,
        onBackClick = { navigateBack() },
        // 编辑模式实时落盘，不需要保存按钮；仅在存在阻断问题时提示原因
        bottomBar = {
            if (!uiState.missing) {
                RuleEditorBlockingBar(
                    blockingMessages = uiState.validation.issues
                        .filter { it.isBlocking }
                        .take(MAX_BLOCKING_MESSAGES)
                        .map { it.resolveText() },
                )
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        if (uiState.missing) {
            EmptyData(
                message = RuleRes.string.rule_editor_rule_missing,
                subtitle = null,
            )
        } else {
            RuleEditorRuleContent(
                contentPadding = paddingValues,
                uiState = uiState,
                onTextChange = onTextChange,
                onInheritNumberChange = onInheritNumberChange,
                onInheritSwitchChange = onInheritSwitchChange,
                onActionChange = onActionChange,
                onPositionEnabledChange = onPositionEnabledChange,
                onPositionChange = onPositionChange,
                onSwipeEnabledChange = onSwipeEnabledChange,
                onSwipeChange = onSwipeChange,
                onSelectorChange = onSelectorChange,
                onPreKeysChange = onPreKeysChange,
                onListChange = onListChange,
                onVersionCodeChange = onVersionCodeChange,
                onVersionNameChange = onVersionNameChange,
                onAppsOverrideChange = onAppsOverrideChange,
                onAppExceptionAdd = onAppExceptionAdd,
                onAppExceptionRemove = onAppExceptionRemove,
                matchState = matchState,
                onTestSelector = onTestSelector,
                onSelectSnapshot = onSelectSnapshot,
                onCaptureSnapshot = onCaptureSnapshot,
                onAuthorSelectorForNode = onAuthorSelectorForNode,
                onAuthorSelectorByKeyword = onAuthorSelectorByKeyword,
                onDismissAuthoring = onDismissAuthoring,
                onDismissMatch = onDismissMatch,
            )
        }
    }
}

/**
 * 规则编辑页面内容
 *
 * 选择器字段按 gkd 的四种语义分组展示；规则级可继承字段留空即跟随规则组，
 * 页面同时展示规则组当前取值，让用户知道「跟随」的实际结果。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onTextChange 规则自身文本字段变更回调
 * @param onInheritNumberChange 可继承数值字段变更回调
 * @param onInheritSwitchChange 可继承三态开关变更回调
 * @param onActionChange 动作变更回调
 * @param onPositionEnabledChange 坐标启用切换回调
 * @param onPositionChange 坐标变更回调
 * @param onSwipeEnabledChange 滑动启用切换回调
 * @param onSwipeChange 滑动参数变更回调
 * @param onSelectorChange 选择器字段变更回调
 * @param onPreKeysChange 前置键变更回调
 * @param onListChange 可继承列表字段变更回调
 * @param onVersionCodeChange 版本号匹配器变更回调
 * @param onVersionNameChange 版本名匹配器变更回调
 * @param onAppsOverrideChange 规则级应用例外覆盖开关回调
 * @param onAppExceptionAdd 新增规则级应用例外回调
 * @param onAppExceptionRemove 删除规则级应用例外回调
 * @param matchState 试匹配状态流
 * @param onTestSelector 试匹配回调
 * @param onSelectSnapshot 切换试匹配快照回调
 * @param onCaptureSnapshot 采集当前页面快照回调
 * @param onAuthorSelectorForNode 用 AI 为目标节点写选择器回调
 * @param onDismissAuthoring 清理 AI 写选择器状态回调
 * @param onDismissMatch 关闭试匹配回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorRuleContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorRuleUiState,
    onTextChange: (RuleTextField, String) -> Unit,
    onInheritNumberChange: (RuleInheritNumberField, String) -> Unit,
    onInheritSwitchChange: (RuleInheritSwitchField, Boolean?) -> Unit,
    onActionChange: (String) -> Unit,
    onPositionEnabledChange: (Boolean) -> Unit,
    onPositionChange: (PositionDraft?) -> Unit,
    onSwipeEnabledChange: (Boolean) -> Unit,
    onSwipeChange: (SwipeDraft?) -> Unit,
    onSelectorChange: (RuleSelectorField, List<String>) -> Unit,
    onPreKeysChange: (List<String>) -> Unit,
    onListChange: (RuleListField, List<String>?) -> Unit,
    onVersionCodeChange: (IntMatcherDraft?) -> Unit,
    onVersionNameChange: (StringMatcherDraft?) -> Unit,
    onAppsOverrideChange: (Boolean) -> Unit,
    onAppExceptionAdd: (String) -> Unit,
    onAppExceptionRemove: (String) -> Unit,
    matchState: StateFlow<RuleEditorMatchUiState>,
    onTestSelector: (String) -> Unit,
    onSelectSnapshot: (Long) -> Unit,
    onCaptureSnapshot: () -> Unit,
    onAuthorSelectorForNode: (Int, String) -> Unit,
    onAuthorSelectorByKeyword: (String) -> Unit,
    onDismissAuthoring: () -> Unit,
    onDismissMatch: () -> Unit,
) {
    // AI 结果写回哪个选择器字段：从该字段的弹层里点 AI 时记住它，顶栏入口默认写「必须全部命中」
    var authoringField by remember { mutableStateOf(RuleSelectorField.MATCHES) }
    // 两个入口（顶栏关键词、试匹配节点行）共用同一个确认弹窗：候选已通过本地校验，这里只让用户拍板
    LaunchedEffect(uiState.authoring.suggestions, uiState.authoring.message) {
        val suggestion = uiState.authoring.suggestions.firstOrNull()
        when {
            suggestion != null -> AppDialogState.confirm(
                title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_suggestion_title),
                summary = AppDialogState.resolveString(
                    RuleRes.string.rule_editor_ai_suggestion_summary,
                    uiState.authoring.targetText.orEmpty(),
                    suggestion.selector,
                    suggestion.matchCount,
                ),
                confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_apply),
                cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                onConfirm = {
                    onSelectorChange(
                        authoringField,
                        authoringField.valueOf(uiState.draft) + suggestion.selector,
                    )
                    AppBottomSheetState.hide()
                    onDismissAuthoring()
                },
            )

            uiState.authoring.message != null -> AppDialogState.confirm(
                title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
                summary = uiState.authoring.message,
                confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_confirm),
                onConfirm = onDismissAuthoring,
            )
        }
    }
    // 高级参数默认折叠，展开状态在页面内保持。
    var advancedExpanded by remember { mutableStateOf(false) }
    // 匹配器编辑对象与它对应的字段，为空表示弹层关闭。
    val draft = uiState.draft
    val group = uiState.group
    // 包名到应用名的映射在组合里构建成本高，按已安装应用列表缓存
    val appNames = remember(uiState.installedApps) {
        uiState.installedApps.associate { it.appId to it.name }
    }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "rule-basic-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_basic, topSpacing = 0.dp)
        }
        item(key = "rule-basic-fields") {
            RuleEditorTextFieldGroup(
                fields = listOf(RuleTextField.KEY, RuleTextField.NAME),
                valueOf = { field -> (field as RuleTextField).valueOf(draft) },
                onValueChange = { field, value -> onTextChange(field as RuleTextField, value) },
            )
        }
        item(key = "rule-action-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_action)
        }
        item(key = "rule-action") {
            RuleEditorActionCard(action = draft.action, onActionChange = onActionChange)
        }
        if (RuleEditorOptions.supportsPosition(draft.action)) {
            item(key = "rule-position") {
                RuleEditorPositionCard(
                    position = draft.position,
                    onEnabledChange = onPositionEnabledChange,
                    onPositionChange = onPositionChange,
                )
            }
        }
        if (RuleEditorOptions.needsSwipeArgument(draft.action)) {
            item(key = "rule-swipe") {
                RuleEditorSwipeCard(
                    swipeArg = draft.swipeArg,
                    onEnabledChange = onSwipeEnabledChange,
                    onSwipeChange = onSwipeChange,
                )
            }
        }
        item(key = "rule-selector-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_selectors)
        }
        RuleSelectorField.entries.forEach { field ->
            item(key = "rule-selector-${field.key}") {
                val values = field.valueOf(draft)
                RuleEditorFieldListCard(
                    fieldTitleResId = field.labelResId,
                    fieldSummaryResId = field.hintResId,
                    addTextResId = RuleRes.string.rule_editor_rule_selector_add,
                    itemCount = values.size,
                    onAdd = {
                        RuleEditorSelectorSheet.show(
                            title = AppDialogState.resolveString(field.labelResId),
                            initialText = "",
                            matchState = matchState,
                            onTest = onTestSelector,
                            onSelectSnapshot = onSelectSnapshot,
                            onCaptureSnapshot = onCaptureSnapshot,
                            authoring = uiState.authoring,
                            onAuthorForNode = { nodeIndex, intent ->
                                authoringField = field
                                onAuthorSelectorForNode(nodeIndex, intent)
                            },
                            onConfirm = { text ->
                                if (text.isNotBlank()) {
                                    onSelectorChange(field, field.valueOf(draft) + text)
                                }
                            },
                            onDismiss = onDismissMatch,
                        )
                    },
                ) { index ->
                    RuleEditorFieldRow(
                        title = values.getOrNull(index).orEmpty()
                            .ifBlank { stringResource(RuleRes.string.rule_editor_rule_selector_empty) },
                        index = index,
                        // 选择器是否合法直接来自校验结果，页面不重复解析表达式
                        valid = uiState.validation.firstFor(field.key, index) == null,
                        actions = {
                            CardActionButton(
                                icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                contentDescription = stringResource(RuleRes.string.rule_editor_rule_selector_edit),
                                onClick = {
                                    RuleEditorSelectorSheet.show(
                                        title = AppDialogState.resolveString(field.labelResId),
                                        initialText = values.getOrNull(index).orEmpty(),
                                        matchState = matchState,
                                        onTest = onTestSelector,
                                        onSelectSnapshot = onSelectSnapshot,
                            onCaptureSnapshot = onCaptureSnapshot,
                            authoring = uiState.authoring,
                            onAuthorForNode = { nodeIndex, intent ->
                                authoringField = field
                                onAuthorSelectorForNode(nodeIndex, intent)
                            },
                                        onConfirm = { text ->
                                            onSelectorChange(
                                                field,
                                                field.valueOf(draft).toMutableList().also { list ->
                                                    if (index in list.indices) list[index] = text
                                                },
                                            )
                                        },
                                        onDismiss = onDismissMatch,
                                    )
                                },
                            )
                            CardActionButton(
                                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                onClick = {
                                    onSelectorChange(
                                        field,
                                        field.valueOf(draft).filterIndexed { i, _ -> i != index },
                                    )
                                },
                            )
                        },
                    )
                }
            }
        }
        item(key = "rule-prekeys-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_prekeys)
        }
        item(key = "rule-prekeys") {
            RuleEditorPreKeysCard(
                values = draft.preKeys,
                candidates = uiState.availablePreKeys,
                onAdd = { text -> onPreKeysChange(draft.preKeys + text) },
                onDelete = { index -> onPreKeysChange(draft.preKeys.filterIndexed { i, _ -> i != index }) },
            )
        }
        if (!uiState.isGlobal) {
            item(key = "rule-scope-hint") {
                AppText(
                    text = stringResource(RuleRes.string.rule_editor_rule_scope_hint),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
                )
            }
            RuleListField.of(uiState.scope).filter { it.inheritable }.forEach { field ->
                item(key = "rule-scope-${field.name}") {
                    RuleEditorInheritListSection(
                        field = field,
                        values = field.valueOf(draft),
                        groupValues = field.groupValueOf(group),
                        declared = field.isDeclared(draft),
                        onListChange = onListChange,
                    )
                }
            }
            item(key = "rule-version-heading") {
                // 用一句「只对指定版本生效」把这两个字段的用途说清楚，避免只剩「版本号/版本名」两个抽象名词
                SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_version)
            }
            item(key = "rule-scope-matchers") {
                RuleEditorMatcherSection(
                    draft = draft,
                    group = group,
                    scope = uiState.scope,
                    onEdit = { matcherField ->
                        when (matcherField) {
                            RuleMatcherField.VERSION_CODE -> RuleEditorMatcherSheet.show(
                                target = RuleEditorMatcherTarget.of(draft.versionCode),
                                onConfirm = { edited -> onVersionCodeChange(edited.toIntMatcher()) },
                                onClear = { onVersionCodeChange(null) },
                            )

                            RuleMatcherField.VERSION_NAME -> RuleEditorMatcherSheet.show(
                                target = RuleEditorMatcherTarget.of(draft.versionName),
                                onConfirm = { edited -> onVersionNameChange(edited.toStringMatcher()) },
                                onClear = { onVersionNameChange(null) },
                            )
                        }
                    },
                    onClear = { matcherField ->
                        when (matcherField) {
                            RuleMatcherField.VERSION_CODE -> onVersionCodeChange(null)
                            RuleMatcherField.VERSION_NAME -> onVersionNameChange(null)
                        }
                    },
                )
            }
        }
        if (uiState.isGlobal) {
            item(key = "rule-apps-heading") {
                SectionHeading(titleResId = RuleRes.string.rule_editor_rule_section_apps)
            }
            item(key = "rule-apps-override") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppSwitchPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_apps_override),
                        checked = draft.apps != null,
                        onCheckedChange = onAppsOverrideChange,
                    )
                }
            }
            draft.apps?.let { apps ->
                if (apps.isEmpty()) {
                    item(key = "rule-apps-empty") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            AppBasicComponent(title = stringResource(RuleRes.string.rule_editor_rule_apps_empty))
                        }
                    }
                } else {
                    // 应用例外逐条作为独立列表条目：可能有上百条，放在同一张卡片里会一次性组合全部行
                    items(
                        count = apps.size,
                        key = { index -> "rule-app-exception-${apps[index].id}" },
                    ) { index ->
                        val app = apps[index]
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
                item(key = "rule-apps-add") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_editor_rule_apps_add),
                            onClick = {
                                RuleEditorAppPickerSheet.show(
                                    installed = uiState.installedApps,
                                    usedAppIds = apps.map { it.id }.toSet(),
                                    onPick = onAppExceptionAdd,
                                    onManualInput = {
                                        AppDialogState.input(
                                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_pick),
                                            label = AppDialogState.resolveString(
                                                RuleRes.string.rule_editor_app_id_hint,
                                            ),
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
        }
        item(key = "rule-advanced") {
            // 标题行单独成卡；展开后输入卡与设置卡落在页面背景上，不再卡片套卡片
            RuleEditorCollapsibleCard(
                collapsedTitleResId = RuleRes.string.rule_editor_group_advanced_expand,
                expandedTitleResId = RuleRes.string.rule_editor_group_advanced_collapse,
                expanded = advancedExpanded,
                onToggle = { advancedExpanded = !advancedExpanded },
            ) {
                RuleEditorTextFieldGroup(
                    fields = RuleInheritNumberField.entries,
                    valueOf = { field -> (field as RuleInheritNumberField).valueOf(draft) },
                    onValueChange = { field, value ->
                        onInheritNumberChange(field as RuleInheritNumberField, value)
                    },
                    supportingTextOf = { field ->
                        val groupValue = (field as RuleInheritNumberField).groupValueOf(group)
                        val current = field.valueOf(draft)
                        if (current.isEmpty()) {
                            if (groupValue.isEmpty()) {
                                stringResource(RuleRes.string.rule_editor_rule_inherit_none)
                            } else {
                                stringResource(RuleRes.string.rule_editor_rule_inherit_follow, groupValue)
                            }
                        } else {
                            null
                        }
                    },
                )
                // 三态设置行收敛进卡片：与输入框之间靠卡片边界断组，不再叠一条手写分隔线
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    RuleEditorTriStateGroup(
                        fields = RuleInheritSwitchField.of(uiState.scope),
                        valueOf = { field -> field.valueOf(draft) },
                        onValueChange = onInheritSwitchChange,
                        effectiveTextOf = { field ->
                            val groupValue = field.groupValueOf(group)
                            stringResource(
                                RuleRes.string.rule_editor_rule_effective,
                                groupValue?.toString() ?: stringResource(RuleRes.string.rule_editor_rule_effective_unset),
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * 前置键编辑卡。
 *
 * 新增时用输入对话框录入整数，说明里列出同组可选键，避免用户手写出不存在的键。
 *
 * @param values 前置键文本列表
 * @param candidates 同组可选键
 * @param onAdd 新增回调
 * @param onDelete 删除回调，参数为下标
 * @author Joker.X
 */
@Composable
private fun RuleEditorPreKeysCard(
    values: List<String>,
    candidates: List<Int>,
    onAdd: (String) -> Unit,
    onDelete: (Int) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 行间分隔线与首末行位置由 COUI 列表分组绘制；右侧删除是独立操作，单独用竖分隔线隔开。
        AppListGroup {
            if (values.isEmpty()) {
                item(key = "prekeys-empty") {
                    AppBasicComponent(title = stringResource(RuleRes.string.rule_editor_rule_prekeys_empty))
                }
            } else {
                values.forEachIndexed { index, value ->
                    item(key = "prekeys-$index") {
                        AppActionWithDividerPreference(
                            title = value,
                            trailing = {
                                // 白色卡片内的动作统一用圆形按钮，与其它列表保持一致
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                    onClick = { onDelete(index) },
                                )
                            },
                        )
                    }
                }
            }
            item(key = "prekeys-add") {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_rule_prekeys_add),
                    summary = stringResource(RuleRes.string.rule_editor_rule_prekeys_hint) +
                        candidates.joinToString(prefix = " · ", separator = ", "),
                    onClick = {
                        AppDialogState.input(
                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_rule_prekeys_add),
                            keyboardType = KeyboardType.Number,
                            onConfirm = { text ->
                                if (text.isNotBlank()) onAdd(text.trim())
                            },
                        )
                    },
                )
            }
        }
    }
}

/**
 * 可继承的列表字段。
 *
 * 交互与 gkd 一致：**加一条取值即为覆盖规则组，清空后回到继承**。因此不再提供单独的「覆盖开关」——
 * 开关与字段卡会重复表达同一件事，也会让卡片堆叠在一起。未覆盖时用空态文案说明当前继承到的值，
 * 覆盖后额外提供「恢复继承规则组」入口，避免用户加了值就回不去。
 *
 * @param field 字段
 * @param values 当前取值
 * @param groupValues 规则组中声明的取值
 * @param declared 是否已覆盖
 * @param onListChange 列表变更回调，传 null 表示恢复继承
 * @author Joker.X
 */
@Composable
private fun RuleEditorInheritListSection(
    field: RuleListField,
    values: List<String>,
    groupValues: List<String>,
    declared: Boolean,
    onListChange: (RuleListField, List<String>?) -> Unit,
) {
    RuleEditorFieldListCard(
            fieldTitleResId = field.labelResId,
            fieldSummaryResId = field.hintResId,
            itemCount = values.size,
            emptyText = if (groupValues.isEmpty()) {
                stringResource(RuleRes.string.rule_editor_rule_inherit_placeholder, stringResource(RuleRes.string.rule_editor_rule_inherit_none))
            } else {
                stringResource(
                    RuleRes.string.rule_editor_rule_inherit_placeholder,
                    groupValues.joinToString(", "),
                )
            },
            onAdd = {
                AppDialogState.input(
                    title = AppDialogState.resolveString(field.labelResId),
                    onConfirm = { text -> if (text.isNotBlank()) onListChange(field, values + text.trim()) },
                )
            },
            // 覆盖之后必须留一个还原入口，否则用户只能删完再退回继承；放在同一张卡里，不另起一张
            footer = if (declared) {
                {
                    AppArrowPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_inherit_restore),
                        onClick = { onListChange(field, null) },
                    )
                }
            } else {
                null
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
 * 规则级版本匹配器。
 *
 * 每个匹配器一行：标题是字段名，说明是当前取值或继承状态；已声明取值时行尾提供清除动作，
 * 与列表字段「行尾动作」的规则保持一致，用户不必进弹层才能清空。
 *
 * @param draft 规则草稿
 * @param group 所属规则组草稿，用于展示继承状态
 * @param scope 规则作用域
 * @param onEdit 点击编辑回调
 * @param onClear 清除回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorMatcherSection(
    draft: RuleDraft,
    group: GroupDraft?,
    scope: RuleGroupScope,
    onEdit: (RuleMatcherField) -> Unit,
    onClear: (RuleMatcherField) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 行间分隔线与首末行位置由 COUI 列表分组绘制。
        AppListGroup {
            RuleMatcherField.of(scope).forEach { field ->
                val target = when (field) {
                    RuleMatcherField.VERSION_CODE -> RuleEditorMatcherTarget.of(draft.versionCode)
                    RuleMatcherField.VERSION_NAME -> RuleEditorMatcherTarget.of(draft.versionName)
                }
                val declared = when (field) {
                    RuleMatcherField.VERSION_CODE -> draft.versionCode != null
                    RuleMatcherField.VERSION_NAME -> draft.versionName != null
                }
                // 未声明时说明继承到的规则组取值，声明后直接展示取值本身
                val groupTarget = when (field) {
                    RuleMatcherField.VERSION_CODE -> RuleEditorMatcherTarget.of(group?.versionCode)
                    RuleMatcherField.VERSION_NAME -> RuleEditorMatcherTarget.of(group?.versionName)
                }
                item(key = field) {
                    // 继承文案需要在组合中解析，放在行内容里计算。
                    val summary = if (declared) {
                        target.compactText()
                    } else {
                        stringResource(
                            RuleRes.string.rule_editor_rule_inherit_placeholder,
                            groupTarget.compactText().ifEmpty {
                                stringResource(RuleRes.string.rule_editor_rule_inherit_none)
                            },
                        )
                    }
                    // 已声明取值时行尾清除是独立操作，用竖分隔线与左侧点击区分；未声明时没有操作可用，不画分隔线。
                    if (declared) {
                        AppActionWithDividerPreference(
                            title = stringResource(field.labelResId),
                            summary = summary,
                            onClick = { onEdit(field) },
                            trailing = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_matcher_clear),
                                    onClick = { onClear(field) },
                                )
                            },
                        )
                    } else {
                        AppArrowPreference(
                            title = stringResource(field.labelResId),
                            summary = summary,
                            onClick = { onEdit(field) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 规则编辑页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleEditorRulePreview(
    // 预览数据覆盖应用规则与全局规则两种形态。
    @PreviewParameter(RuleEditorRulePreviewStateProvider::class) state: RuleEditorRuleUiState,
) {
    AppTheme {
        RuleEditorRuleScreen(uiState = state)
    }
}

/**
 * 规则编辑页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleEditorRulePreviewDark(
    // 预览数据覆盖应用规则与全局规则两种形态。
    @PreviewParameter(RuleEditorRulePreviewStateProvider::class) state: RuleEditorRuleUiState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorRuleScreen(uiState = state)
    }
}
