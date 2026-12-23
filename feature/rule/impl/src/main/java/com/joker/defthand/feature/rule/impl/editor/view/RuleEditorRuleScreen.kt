package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormCardSection
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleInheritSwitchField
import com.joker.defthand.feature.rule.api.model.RuleListField
import com.joker.defthand.feature.rule.api.model.RuleMatcherField
import com.joker.defthand.feature.rule.api.model.RuleSelectorField
import com.joker.defthand.feature.rule.api.model.RuleTextField
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SwipeDraft
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorActionCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldAddRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldHeader
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherTarget
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorPositionCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSelectorSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSwipeCard
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorMatchUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleMeta
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleUiState
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorActionKey
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorRuleViewModel
import com.joker.defthand.feature.rule.impl.preview.RuleEditorRulePreviewState
import com.joker.defthand.feature.rule.impl.preview.RuleEditorRulePreviewStateProvider
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑页面路由入口。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun RuleEditorRuleRoute(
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
    // 页面加载阶段：仅表示读取中、缺失或可编辑
    val uiState by viewModel.uiState.collectAsState()
    // 当前规则草稿，表单唯一数据源
    val draft by viewModel.draft.collectAsState()
    // 当前草稿按字段展示的阻断级校验错误
    val errors by viewModel.errors.collectAsState()
    // 当前草稿按字段展示的提醒级校验信息
    val warnings by viewModel.fieldWarnings.collectAsState()
    // 完整校验结果，用于选择器条目级的合法标记
    val validation by viewModel.validation.collectAsState()
    // 保存任务是否进行中
    val saving by viewModel.saving.collectAsState()
    // 草稿相对最近保存基准是否存在未保存修改
    val dirty by viewModel.isDirty.collectAsState()
    // 当前等待用户确认的放弃或重置操作
    val confirmation by viewModel.confirmation.collectAsState()
    // 当前运行的辅助任务标识
    val activeAction by viewModel.activeAction.collectAsState()
    // 是否存在正在运行的辅助任务
    val actionRunning by viewModel.actionRunning.collectAsState()
    // 不随草稿变化的规则元信息
    val meta by viewModel.meta.collectAsState()
    // AI 生成选择器的会话状态
    val authoring by viewModel.authoringState.collectAsState()
    // 选择器试匹配与快照状态
    val matchState by viewModel.matchState.collectAsState()

    RuleEditorRuleScreen(
        uiState = uiState,
        meta = meta,
        draft = draft,
        errors = errors,
        warnings = warnings,
        validation = validation,
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        activeAction = activeAction,
        actionRunning = actionRunning,
        authoring = authoring,
        matchState = matchState,
        onSave = viewModel::save,
        onResetRequest = viewModel::requestReset,
        onBackRequest = viewModel::requestBack,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onCancelAction = viewModel::onCancelAction,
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
        onTestSelector = viewModel::onTestSelector,
        onSelectSnapshot = viewModel::onSelectSnapshot,
        onCaptureSnapshot = viewModel::onCaptureSnapshot,
        onAuthorSelectorForNode = viewModel::onAuthorSelectorForNode,
        onAuthorSelectorByKeyword = viewModel::onAuthorSelectorByKeyword,
        onDismissAuthoring = viewModel::onDismissAuthoring,
        onDismissMatch = viewModel::onDismissMatch,
    )
}

/**
 * 规则编辑页面骨架。
 *
 * 页面阶段只决定加载、缺失或表单三种骨架；草稿、校验与保存状态由表单 ViewModel 独立提供。
 * 保存成功后由 ViewModel 返回上一页，失败时保留草稿并提示。
 *
 * @param uiState 页面阶段状态
 * @param meta 规则元信息
 * @param draft 当前规则草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param validation 完整校验结果
 * @param saving 是否正在保存
 * @param dirty 是否存在未保存修改
 * @param confirmation 待确认的放弃或重置操作
 * @param activeAction 当前运行的辅助任务标识
 * @param actionRunning 是否存在正在运行的辅助任务
 * @param authoring AI 生成选择器状态
 * @param matchState 选择器试匹配状态
 * @param onSave 保存回调，返回首个错误字段
 * @param onResetRequest 请求重置回调
 * @param onBackRequest 请求返回回调
 * @param onConfirmDiscard 确认放弃修改回调
 * @param onConfirmReset 确认重置回调
 * @param onDismissConfirmation 关闭确认弹窗回调
 * @param onCancelAction 取消当前辅助任务回调
 * @param onTextChange 规则文本字段变更回调
 * @param onInheritNumberChange 可继承数值字段变更回调
 * @param onInheritSwitchChange 可继承三态开关变更回调
 * @param onActionChange 执行动作变更回调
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
 * @param onTestSelector 试匹配回调
 * @param onSelectSnapshot 切换试匹配快照回调
 * @param onCaptureSnapshot 采集快照回调
 * @param onAuthorSelectorForNode 用 AI 为目标节点生成选择器回调
 * @param onAuthorSelectorByKeyword 用 AI 按关键词生成选择器回调
 * @param onDismissAuthoring 清理 AI 生成状态回调
 * @param onDismissMatch 关闭试匹配状态回调
 * @author Joker.X
 */
@Composable
fun RuleEditorRuleScreen(
    uiState: RuleEditorRuleUiState = RuleEditorRuleUiState.Loading,
    meta: RuleEditorRuleMeta = RuleEditorRuleMeta(),
    draft: RuleDraft = RuleDraft(scope = meta.scope),
    errors: Map<RuleField, String> = emptyMap(),
    warnings: Map<RuleField, String> = emptyMap(),
    validation: RuleEditorValidation = RuleEditorValidation(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    activeAction: FormActionKey? = null,
    actionRunning: Boolean = false,
    authoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
    matchState: RuleEditorMatchUiState = RuleEditorMatchUiState(),
    onSave: () -> RuleField? = { null },
    onResetRequest: () -> Unit = {},
    onBackRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onTextChange: (RuleTextField, String) -> Unit = { _, _ -> },
    onInheritNumberChange: (RuleInheritNumberField, String) -> Unit = { _, _ -> },
    onInheritSwitchChange: (RuleInheritSwitchField, Boolean?) -> Unit = { _, _ -> },
    onActionChange: (String) -> Unit = {},
    onPositionEnabledChange: (Boolean) -> Unit = {},
    onPositionChange: (PositionDraft) -> Unit = {},
    onSwipeEnabledChange: (Boolean) -> Unit = {},
    onSwipeChange: (SwipeDraft) -> Unit = {},
    onSelectorChange: (RuleSelectorField, List<String>) -> Unit = { _, _ -> },
    onPreKeysChange: (List<String>) -> Unit = {},
    onListChange: (RuleListField, List<String>?) -> Unit = { _, _ -> },
    onVersionCodeChange: (IntMatcherDraft?) -> Unit = {},
    onVersionNameChange: (StringMatcherDraft?) -> Unit = {},
    onAppsOverrideChange: (Boolean) -> Unit = {},
    onAppExceptionAdd: (String) -> Unit = {},
    onAppExceptionRemove: (String) -> Unit = {},
    onTestSelector: (String) -> Unit = {},
    onSelectSnapshot: (Long) -> Unit = {},
    onCaptureSnapshot: () -> Unit = {},
    onAuthorSelectorForNode: (Int, String) -> Unit = { _, _ -> },
    onAuthorSelectorByKeyword: (String) -> Unit = {},
    onDismissAuthoring: () -> Unit = {},
    onDismissMatch: () -> Unit = {},
) {
    val title = if (meta.isNew) {
        stringResource(RuleRes.string.rule_editor_rule_create)
    } else {
        draft.name?.takeIf { it.isNotBlank() }
            ?: stringResource(RuleRes.string.rule_editor_rule_untitled)
    }
    when (uiState) {
        RuleEditorRuleUiState.Loading -> AppScaffold(
            titleText = title,
            subtitle = meta.groupName,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        RuleEditorRuleUiState.Missing -> AppScaffold(
            titleText = title,
            subtitle = meta.groupName,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) {
            EmptyData(
                message = RuleRes.string.rule_editor_rule_missing,
                subtitle = null,
            )
        }

        RuleEditorRuleUiState.Ready -> {
            // 独立输入与设置行共用编辑锁：保存或辅助任务运行期间全部只读
            val editable = !saving && !actionRunning
            // 校验失败后待滚动定位的首错字段，由最新组合状态下的表单条目解析下标
            var focusTarget by remember { mutableStateOf<RuleField?>(null) }
            // 内容函数只负责注册表单条目，交互状态统一由页面阶段持有，避免条目重组时丢失状态
            // AI 结果写回哪个选择器字段，从字段弹层内发起生成时记录
            var authoringField by remember { mutableStateOf(RuleSelectorField.MATCHES) }
            // 高级设置默认折叠，存在高级字段错误时保持展开以便定位首错
            var advancedUserExpanded by remember { mutableStateOf(false) }
            val advancedExpanded = resolveAdvancedExpanded(
                userExpanded = advancedUserExpanded,
                errors = errors,
                advancedFields = ADVANCED_RULE_FIELDS,
            )
            // 包名到应用名的映射按已安装应用列表缓存
            val appNames = remember(meta.installedApps) {
                meta.installedApps.associate { it.appId to it.name }
            }
            // AI 生成结果与失败提示统一用确认弹窗呈现，候选应用后写回当前选择器字段
            LaunchedEffect(authoring.suggestions, authoring.message) {
                val suggestion = authoring.suggestions.firstOrNull()
                when {
                    suggestion != null -> AppDialogState.confirm(
                        title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_suggestion_title),
                        summary = AppDialogState.resolveString(
                            RuleRes.string.rule_editor_ai_suggestion_summary,
                            authoring.targetText.orEmpty(),
                            suggestion.selector,
                            suggestion.matchCount,
                        ),
                        confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_apply),
                        cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                        onConfirm = {
                            onSelectorChange(
                                authoringField,
                                authoringField.valueOf(draft) + suggestion.selector,
                            )
                            AppBottomSheetState.hide()
                            onDismissAuthoring()
                        },
                    )

                    authoring.message != null -> AppDialogState.confirm(
                        title = AppDialogState.resolveString(RuleRes.string.rule_editor_ai_author),
                        summary = authoring.message,
                        confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_confirm),
                        onConfirm = onDismissAuthoring,
                    )
                }
            }
            val rows = AppFormItems<RuleField>().apply {
                ruleEditorRuleContent(
                    meta = meta,
                    draft = draft,
                    errors = errors,
                    warnings = warnings,
                    validation = validation,
                    editable = editable,
                    activeAction = activeAction,
                    actionRunning = actionRunning,
                    onCancelAction = onCancelAction,
                    authoring = authoring,
                    authoringField = authoringField,
                    onAuthoringFieldChange = { authoringField = it },
                    advancedExpanded = advancedExpanded,
                    onAdvancedToggle = { advancedUserExpanded = !advancedExpanded },
                    appNames = appNames,
                    matchState = matchState,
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
                    onTestSelector = onTestSelector,
                    onSelectSnapshot = onSelectSnapshot,
                    onCaptureSnapshot = onCaptureSnapshot,
                    onAuthorSelectorForNode = onAuthorSelectorForNode,
                    onDismissAuthoring = onDismissAuthoring,
                    onDismissMatch = onDismissMatch,
                )
            }
            val focusIndex = resolveFocusIndex(rows, focusTarget)
            AppFormScaffold(
                title = title,
                saving = saving,
                dirty = dirty,
                confirmation = confirmation,
                onBackRequest = onBackRequest,
                onSave = {
                    val field = onSave()
                    if (field != null) {
                        focusTarget = field
                    }
                    null
                },
                onResetRequest = onResetRequest,
                onConfirmDiscard = onConfirmDiscard,
                onConfirmReset = onConfirmReset,
                onDismissConfirmation = onDismissConfirmation,
                actionRunning = actionRunning,
                focusIndex = focusIndex,
                onFocusHandled = { focusTarget = null },
                actions = {
                    // AI 写规则入口：生成链路尚未完善，保持屏蔽
                },
            ) {
                rows.render(this)
            }
        }
    }
}

/**
 * 规则编辑表单正文。
 *
 * 所有条目按页面展示顺序注册，保存时通过字段定位首错条目；隐藏字段只保留草稿不参与校验与定位。
 *
 * @param meta 规则元信息
 * @param draft 当前规则草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param validation 完整校验结果
 * @param editable 是否允许编辑
 * @param activeAction 当前运行的辅助任务标识
 * @param actionRunning 是否存在正在运行的辅助任务
 * @param authoring AI 生成选择器状态
 * @param authoringField AI 结果写回的目标选择器字段
 * @param onAuthoringFieldChange AI 目标选择器字段变更回调
 * @param advancedExpanded 高级设置是否展开
 * @param onAdvancedToggle 高级设置展开状态切换回调
 * @param appNames 包名到应用名的映射
 * @param matchState 选择器试匹配状态
 * @param onTextChange 规则文本字段变更回调
 * @param onInheritNumberChange 可继承数值字段变更回调
 * @param onInheritSwitchChange 可继承三态开关变更回调
 * @param onActionChange 执行动作变更回调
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
 * @param onTestSelector 试匹配回调
 * @param onSelectSnapshot 切换试匹配快照回调
 * @param onCaptureSnapshot 采集快照回调
 * @param onAuthorSelectorForNode 用 AI 为目标节点生成选择器回调
 * @param onDismissAuthoring 清理 AI 生成状态回调
 * @param onDismissMatch 关闭试匹配状态回调
 */
@Composable
private fun AppFormItems<RuleField>.ruleEditorRuleContent(
    meta: RuleEditorRuleMeta,
    draft: RuleDraft,
    errors: Map<RuleField, String>,
    warnings: Map<RuleField, String>,
    validation: RuleEditorValidation,
    editable: Boolean,
    activeAction: FormActionKey?,
    actionRunning: Boolean,
    onCancelAction: () -> Unit,
    authoring: RuleEditorAuthoringUiState,
    authoringField: RuleSelectorField,
    onAuthoringFieldChange: (RuleSelectorField) -> Unit,
    advancedExpanded: Boolean,
    onAdvancedToggle: () -> Unit,
    appNames: Map<String, String>,
    matchState: RuleEditorMatchUiState,
    onTextChange: (RuleTextField, String) -> Unit,
    onInheritNumberChange: (RuleInheritNumberField, String) -> Unit,
    onInheritSwitchChange: (RuleInheritSwitchField, Boolean?) -> Unit,
    onActionChange: (String) -> Unit,
    onPositionEnabledChange: (Boolean) -> Unit,
    onPositionChange: (PositionDraft) -> Unit,
    onSwipeEnabledChange: (Boolean) -> Unit,
    onSwipeChange: (SwipeDraft) -> Unit,
    onSelectorChange: (RuleSelectorField, List<String>) -> Unit,
    onPreKeysChange: (List<String>) -> Unit,
    onListChange: (RuleListField, List<String>?) -> Unit,
    onVersionCodeChange: (IntMatcherDraft?) -> Unit,
    onVersionNameChange: (StringMatcherDraft?) -> Unit,
    onAppsOverrideChange: (Boolean) -> Unit,
    onAppExceptionAdd: (String) -> Unit,
    onAppExceptionRemove: (String) -> Unit,
    onTestSelector: (String) -> Unit,
    onSelectSnapshot: (Long) -> Unit,
    onCaptureSnapshot: () -> Unit,
    onAuthorSelectorForNode: (Int, String) -> Unit,
    onDismissAuthoring: () -> Unit,
    onDismissMatch: () -> Unit,
) {
    val group = meta.group
    val selectorActionRunning = activeAction is RuleEditorActionKey
    val testing = activeAction == RuleEditorActionKey.TestSelector
    val capturing = activeAction == RuleEditorActionKey.CaptureSnapshot

    // 选择器弹层入口：replaceIndex 为空表示追加，非空表示替换对应条目
    val openSelectorSheet: (RuleSelectorField, String, String, Int?) -> Unit = { field, title, initialText, replaceIndex ->
        RuleEditorSelectorSheet.show(
            title = title,
            initialText = initialText,
            match = matchState,
            enabled = editable,
            actionRunning = selectorActionRunning,
            testing = testing,
            capturing = capturing,
            onTest = onTestSelector,
            onSelectSnapshot = onSelectSnapshot,
            onCaptureSnapshot = onCaptureSnapshot,
            onCancelAction = onCancelAction,
            authoring = authoring,
            onAuthorForNode = { nodeIndex, intent ->
                onAuthoringFieldChange(field)
                onAuthorSelectorForNode(nodeIndex, intent)
            },
            onConfirm = { text ->
                if (replaceIndex == null) {
                    if (text.isNotBlank()) {
                        onSelectorChange(field, field.valueOf(draft) + text)
                    }
                } else {
                    onSelectorChange(
                        field,
                        field.valueOf(draft).toMutableList().also { list ->
                            if (replaceIndex in list.indices) list[replaceIndex] = text
                        },
                    )
                }
            },
            onDismiss = onDismissMatch,
        )
    }

    // 基础信息：规则编号与名称
    row("key", RuleField.KEY) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_basic),
            action = "",
            onAction = null,
        ) {
            AppInputView(
                value = RuleTextField.KEY.valueOf(draft),
                onValueChange = { onTextChange(RuleTextField.KEY, it) },
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(RuleTextField.KEY.labelResId),
                label = RuleTextField.KEY.hintResId?.let { stringResource(it) }.orEmpty(),
                errorMessage = errors[RuleField.KEY].orEmpty(),
                enabled = editable,
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                required = RuleField.KEY.isRequired(draft),
                trailingIcon = warnings[RuleField.KEY]?.takeIf { it.isNotBlank() }?.let { message ->
                    {
                        AppInfoTooltip(text = message, showArrow = false)
                    }
                },
            )
        }
    }
    row("name", RuleField.NAME) {
        AppInputView(
            value = RuleTextField.NAME.valueOf(draft),
            onValueChange = { onTextChange(RuleTextField.NAME, it) },
            modifier = Modifier.fillMaxWidth(),
            title = stringResource(RuleTextField.NAME.labelResId),
            label = RuleTextField.NAME.hintResId?.let { stringResource(it) }.orEmpty(),
            errorMessage = errors[RuleField.NAME].orEmpty(),
            enabled = editable,
            showClearButton = true,
            required = RuleField.NAME.isRequired(draft),
            trailingIcon = warnings[RuleField.NAME]?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, showArrow = false)
                }
            },
        )
    }

    // 执行动作
    row("action", RuleField.ACTION) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_action),
            action = "",
            onAction = null,
            endWidget = warnings[RuleField.ACTION]?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, compact = true)
                }
            },
        ) {
            RuleEditorActionCard(
                action = draft.action,
                enabled = editable,
                onActionChange = onActionChange,
            )
        }
    }

    // 点击位置：仅对读取坐标的动作展示
    val supportsPosition = RuleEditorOptions.supportsPosition(draft.action)
    row("position", RuleField.POSITION, visible = supportsPosition) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_position),
            action = "",
            onAction = null,
            endWidget = warnings[RuleField.POSITION]?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, compact = true)
                }
            },
        ) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                RuleEditorPositionCard(
                    position = draft.position,
                    enabled = editable,
                    onEnabledChange = onPositionEnabledChange,
                    onPositionChange = onPositionChange,
                )
                AppFormFieldError(errors[RuleField.POSITION])
            }
        }
    }

    // 滑动参数：仅对滑动动作展示，启用时该组必填
    val needsSwipe = RuleEditorOptions.needsSwipeArgument(draft.action)
    row("swipe", RuleField.SWIPE_ARG, visible = needsSwipe) {
        AppFormSection(
            title = formFieldTitle(
                stringResource(RuleRes.string.rule_editor_rule_section_swipe),
                RuleField.SWIPE_ARG.isRequired(draft),
            ),
            action = "",
            onAction = null,
            endWidget = warnings[RuleField.SWIPE_ARG]?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, compact = true)
                }
            },
        ) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                RuleEditorSwipeCard(
                    swipeArg = draft.swipeArg,
                    enabled = editable,
                    onEnabledChange = onSwipeEnabledChange,
                    onSwipeChange = onSwipeChange,
                )
                AppFormFieldError(errors[RuleField.SWIPE_ARG])
            }
        }
    }

    // 选择器字段按 gkd 四种语义分组，字段头作为定位行，条目与添加行按独立懒加载条目注册
    RuleSelectorField.entries.forEach { field ->
        val ruleField = RuleField.of(field)
        val fieldTitle = stringResource(field.labelResId)
        anchor("selector-${field.key}", ruleField)
        lazyItems {
            val values = field.valueOf(draft)
            val selectorHeading: @Composable () -> Unit = {
                if (field == RuleSelectorField.entries.first()) {
                    AppPreferenceCategory(
                        title = stringResource(RuleRes.string.rule_editor_rule_section_selectors),
                    )
                }
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = SpaceVerticalMedium),
                ) {
                    AppBasicComponent(
                        title = fieldTitle,
                        summary = stringResource(field.hintResId),
                        endActions = warnings[ruleField]?.takeIf { it.isNotBlank() }?.let { message ->
                            {
                                AppInfoTooltip(text = message, showArrow = false)
                            }
                        },
                    )
                }
            }
            if (values.isEmpty()) {
                item(key = "selector-${field.key}-empty") {
                    AppColumn(modifier = Modifier.animateItem()) {
                        selectorHeading()
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            AppBasicComponent(
                                title = stringResource(RuleRes.string.rule_editor_list_empty),
                                titleColor = AppColors.onSurfaceContainerVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    count = values.size,
                    key = { index -> "selector-${field.key}-row-$index" },
                ) { index ->
                    AppColumn(modifier = Modifier.animateItem()) {
                        if (index == 0) selectorHeading()
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            RuleEditorFieldRow(
                                title = values.getOrNull(index).orEmpty()
                                    .ifBlank { stringResource(RuleRes.string.rule_editor_rule_selector_empty) },
                                index = index,
                                valid = validation.firstFor(ruleField, index) == null,
                                actions = {
                                    CardActionButton(
                                        icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                        contentDescription = stringResource(RuleRes.string.rule_editor_rule_selector_edit),
                                        enabled = editable,
                                        onClick = {
                                            openSelectorSheet(
                                                field,
                                                fieldTitle,
                                                values.getOrNull(index).orEmpty(),
                                                index,
                                            )
                                        },
                                    )
                                    CardActionButton(
                                        icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                        contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                        enabled = editable,
                                        onClick = {
                                            onSelectorChange(
                                                field,
                                                values.filterIndexed { i, _ -> i != index },
                                            )
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
            val selectorError = errors[ruleField]
            item(key = "selector-${field.key}-add") {
                AppColumn(
                    modifier = Modifier
                        .animateItem()
                        .then(
                            if (selectorError.isNullOrEmpty()) {
                                Modifier.padding(bottom = SpaceVerticalXSmall)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        RuleEditorFieldAddRow(
                            textResId = RuleRes.string.rule_editor_rule_selector_add,
                            enabled = editable,
                            onAdd = { openSelectorSheet(field, fieldTitle, "", null) },
                        )
                    }
                }
            }
            if (!selectorError.isNullOrEmpty()) {
                item(key = "selector-${field.key}-error") {
                    AppColumn(
                        modifier = Modifier
                            .animateItem()
                            .padding(bottom = SpaceVerticalXSmall),
                    ) {
                        AppFormFieldError(selectorError)
                    }
                }
            }
        }
    }

    // 前置规则
    anchor("prekeys", RuleField.PRE_KEYS)
    lazyItems {
        val values = draft.preKeys
        val preKeysHeading: @Composable () -> Unit = {
            AppPreferenceCategory(
                title = stringResource(RuleRes.string.rule_editor_rule_section_prekeys),
                endWidget = warnings[RuleField.PRE_KEYS]?.takeIf { it.isNotBlank() }?.let { message ->
                    {
                        AppInfoTooltip(text = message, compact = true)
                    }
                },
            )
        }
        if (values.isEmpty()) {
            item(key = "prekeys-empty") {
                AppColumn(modifier = Modifier.animateItem()) {
                    preKeysHeading()
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_editor_rule_prekeys_empty),
                        )
                    }
                }
            }
        } else {
            items(
                count = values.size,
                key = { index -> "prekeys-$index" },
            ) { index ->
                AppColumn(modifier = Modifier.animateItem()) {
                    if (index == 0) preKeysHeading()
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppActionWithDividerPreference(
                            title = values.getOrNull(index).orEmpty(),
                            trailing = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                    enabled = editable,
                                    onClick = {
                                        onPreKeysChange(values.filterIndexed { i, _ -> i != index })
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
        val preKeysError = errors[RuleField.PRE_KEYS]
        item(key = "prekeys-add") {
            AppColumn(
                modifier = Modifier
                    .animateItem()
                    .then(
                        if (preKeysError.isNullOrEmpty()) {
                            Modifier.padding(bottom = SpaceVerticalXSmall)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppArrowPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_prekeys_add),
                        summary = stringResource(RuleRes.string.rule_editor_rule_prekeys_hint) +
                            meta.availablePreKeys.joinToString(prefix = " · ", separator = ", "),
                        enabled = editable,
                        onClick = {
                            AppDialogState.input(
                                title = AppDialogState.resolveString(RuleRes.string.rule_editor_rule_prekeys_add),
                                keyboardType = KeyboardType.Number,
                                onConfirm = { text ->
                                    if (text.isNotBlank()) onPreKeysChange(draft.preKeys + text.trim())
                                },
                            )
                        },
                    )
                }
            }
        }
        if (!preKeysError.isNullOrEmpty()) {
            item(key = "prekeys-error") {
                AppColumn(
                    modifier = Modifier
                        .animateItem()
                        .padding(bottom = SpaceVerticalXSmall),
                ) {
                    AppFormFieldError(preKeysError)
                }
            }
        }
    }

    // 页面与版本：仅应用规则可覆盖规则组声明
    row("scope-hint", visible = !meta.isGlobal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_scope),
            action = "",
            onAction = null,
        ) {
            AppFormGroup {
                item(key = "scope-hint") {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_editor_rule_scope_hint),
                        titleColor = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        }
    }
    RuleListField.of(meta.scope).filter { it.inheritable }.forEach { field ->
        val ruleField = RuleField.of(field)
        val visible = !meta.isGlobal
        anchor("list-${field.name}", ruleField, visible = visible)
        if (visible) {
            lazyItems {
                val values = field.valueOf(draft)
                val declared = field.isDeclared(draft)
                val groupValues = group?.let { field.groupValueOf(it) }.orEmpty()
                val listHeading: @Composable () -> Unit = {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = SpaceVerticalMedium),
                    ) {
                        AppBasicComponent(
                            title = stringResource(field.labelResId),
                            summary = field.hintResId?.let { stringResource(it) },
                            endActions = warnings[ruleField]?.takeIf { it.isNotBlank() }?.let { message ->
                                {
                                    AppInfoTooltip(text = message, showArrow = false)
                                }
                            },
                        )
                    }
                }
                if (values.isEmpty()) {
                    item(key = "list-${field.name}-empty") {
                        AppColumn(modifier = Modifier.animateItem()) {
                            listHeading()
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                AppBasicComponent(
                                    title = if (groupValues.isEmpty()) {
                                        stringResource(RuleRes.string.rule_editor_rule_inherit_none)
                                    } else {
                                        stringResource(
                                            RuleRes.string.rule_editor_rule_inherit_placeholder,
                                            groupValues.joinToString(", "),
                                        )
                                    },
                                    titleColor = AppColors.onSurfaceContainerVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        count = values.size,
                        key = { index -> "list-${field.name}-row-$index" },
                    ) { index ->
                        AppColumn(modifier = Modifier.animateItem()) {
                            if (index == 0) listHeading()
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                RuleEditorFieldRow(
                                    title = values.getOrNull(index).orEmpty(),
                                    actions = {
                                        CardActionButton(
                                            icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                            contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                            enabled = editable,
                                            onClick = {
                                                onListChange(field, values.filterIndexed { i, _ -> i != index })
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                val listError = errors[ruleField]
                item(key = "list-${field.name}-add") {
                    AppColumn(
                        modifier = Modifier
                            .animateItem()
                            .then(
                                if (!declared && listError.isNullOrEmpty()) {
                                    Modifier.padding(bottom = SpaceVerticalXSmall)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            RuleEditorFieldAddRow(
                                textResId = RuleRes.string.rule_editor_list_add,
                                enabled = editable,
                                onAdd = {
                                    AppDialogState.input(
                                        title = AppDialogState.resolveString(field.labelResId),
                                        onConfirm = { text ->
                                            if (text.isNotBlank()) onListChange(field, values + text.trim())
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                if (declared) {
                    item(key = "list-${field.name}-restore") {
                        AppColumn(
                            modifier = Modifier
                                .animateItem()
                                .then(
                                    if (listError.isNullOrEmpty()) {
                                        Modifier.padding(bottom = SpaceVerticalXSmall)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                AppArrowPreference(
                                    title = stringResource(RuleRes.string.rule_editor_rule_inherit_restore),
                                    enabled = editable,
                                    onClick = { onListChange(field, null) },
                                )
                            }
                        }
                    }
                }
                if (!listError.isNullOrEmpty()) {
                    item(key = "list-${field.name}-error") {
                        AppColumn(
                            modifier = Modifier
                                .animateItem()
                                .padding(bottom = SpaceVerticalXSmall),
                        ) {
                            AppFormFieldError(listError)
                        }
                    }
                }
            }
        }
    }
    val matcherVisible = !meta.isGlobal
    // 版本名错误定位到同一张版本卡片的首行，锚点放在卡片行之前
    anchor("matcher-version-name-anchor", RuleField.VERSION_NAME, visible = matcherVisible)
    row("matcher-version-code", RuleField.VERSION_CODE, visible = matcherVisible) {
        val onMatcherEdit: (RuleMatcherField) -> Unit = { matcherField ->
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
        }
        val onMatcherClear: (RuleMatcherField) -> Unit = { matcherField ->
            when (matcherField) {
                RuleMatcherField.VERSION_CODE -> onVersionCodeChange(null)
                RuleMatcherField.VERSION_NAME -> onVersionNameChange(null)
            }
        }
        AppColumn {
            AppFormCardSection(
                title = stringResource(RuleRes.string.rule_editor_rule_section_version),
            ) {
                item(key = "matcher-version-code-row") {
                    RuleEditorMatcherRow(
                        field = RuleMatcherField.VERSION_CODE,
                        draft = draft,
                        group = group,
                        warning = warnings[RuleField.VERSION_CODE],
                        enabled = editable,
                        onEdit = onMatcherEdit,
                        onClear = onMatcherClear,
                    )
                }
                item(key = "matcher-version-name-row") {
                    RuleEditorMatcherRow(
                        field = RuleMatcherField.VERSION_NAME,
                        draft = draft,
                        group = group,
                        warning = warnings[RuleField.VERSION_NAME],
                        enabled = editable,
                        onEdit = onMatcherEdit,
                        onClear = onMatcherClear,
                    )
                }
            }
            AppFormFieldError(errors[RuleField.VERSION_CODE] ?: errors[RuleField.VERSION_NAME])
        }
    }

    // 应用例外：仅全局规则可覆盖规则组声明
    row("apps", RuleField.APPS, visible = meta.isGlobal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_apps),
            action = "",
            onAction = null,
            endWidget = warnings[RuleField.APP_EXCEPTIONS]?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, compact = true)
                }
            },
        ) {
            AppFormGroup {
                item(key = "apps-override") {
                    AppSwitchWithDividerPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_apps_override),
                        checked = draft.apps != null,
                        onCheckedChange = onAppsOverrideChange,
                        enabled = editable,
                    )
                }
            }
        }
    }
    val appExceptions = draft.apps
    val appExceptionsVisible = meta.isGlobal && appExceptions != null
    anchor("app-exceptions", RuleField.APP_EXCEPTIONS, visible = appExceptionsVisible)
    if (appExceptionsVisible) {
        // 应用例外逐条作为独立懒加载条目：数量可能上百，放在同一卡片会一次性组合全部行与图标
        lazyItems {
            val apps = draft.apps.orEmpty()
            if (apps.isEmpty()) {
                item(key = "apps-empty") {
                    AppColumn(modifier = Modifier.animateItem()) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            AppBasicComponent(title = stringResource(RuleRes.string.rule_editor_rule_apps_empty))
                        }
                    }
                }
            } else {
                apps.forEach { app ->
                    item(key = "app-exception-${app.id}") {
                        AppColumn(modifier = Modifier.animateItem()) {
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                RuleEditorFieldRow(
                                    title = appNames[app.id] ?: app.id,
                                    summary = app.id,
                                    leading = {
                                        AppIcon(
                                            name = appNames[app.id] ?: app.id,
                                            icon = rememberAppIconByPackage(app.id),
                                        )
                                    },
                                    actions = {
                                        CardActionButton(
                                            icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                            contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                            enabled = editable,
                                            onClick = { onAppExceptionRemove(app.id) },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
            val appsError = errors[RuleField.APP_EXCEPTIONS]
            item(key = "apps-add") {
                AppColumn(
                    modifier = Modifier
                        .animateItem()
                        .then(
                            if (appsError.isNullOrEmpty()) {
                                Modifier.padding(bottom = SpaceVerticalXSmall)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_editor_rule_apps_add),
                            enabled = editable,
                            onClick = {
                                RuleEditorAppPickerSheet.show(
                                    installed = meta.installedApps,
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
            if (!appsError.isNullOrEmpty()) {
                item(key = "apps-error") {
                    AppColumn(
                        modifier = Modifier
                            .animateItem()
                            .padding(bottom = SpaceVerticalXSmall),
                    ) {
                        AppFormFieldError(appsError)
                    }
                }
            }
        }
    }

    // 高级设置：数值输入逐字段注册，三态开关无校验错误合并为一张卡片
    row("advanced-toggle") {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_rule_section_advanced),
            action = stringResource(
                if (advancedExpanded) {
                    RuleRes.string.rule_editor_group_advanced_collapse
                } else {
                    RuleRes.string.rule_editor_group_advanced_expand
                },
            ),
            onAction = if (editable) onAdvancedToggle else null,
        ) {}
    }
    RuleInheritNumberField.entries.forEach { field ->
        val ruleField = RuleField.of(field)
        row("advanced-${field.name}", ruleField, visible = advancedExpanded) {
            val unit = field.unitResId?.let { stringResource(it) }
            val label = unit?.let { "${stringResource(field.labelResId)} · $it" }
                ?: stringResource(field.labelResId)
            val groupValue = group?.let { field.groupValueOf(it) }.orEmpty()
            val supporting = if (field.valueOf(draft).isEmpty()) {
                if (groupValue.isEmpty()) {
                    stringResource(RuleRes.string.rule_editor_rule_inherit_none)
                } else {
                    stringResource(RuleRes.string.rule_editor_rule_inherit_follow, groupValue)
                }
            } else {
                field.hintResId?.let { stringResource(it) }.orEmpty()
            }
            AppInputView(
                value = field.valueOf(draft),
                onValueChange = { value -> onInheritNumberChange(field, value) },
                modifier = Modifier.fillMaxWidth(),
                title = label,
                label = supporting,
                showClearButton = true,
                errorMessage = errors[ruleField].orEmpty(),
                enabled = editable,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                required = ruleField.isRequired(draft),
                trailingIcon = warnings[ruleField]?.takeIf { it.isNotBlank() }?.let { message ->
                    {
                        AppInfoTooltip(text = message, showArrow = false)
                    }
                },
            )
        }
    }
    row("advanced-switches", visible = advancedExpanded) {
        AppFormGroup {
            RuleInheritSwitchField.of(meta.scope).forEach { field ->
                item(key = field) {
                    val groupValue = group?.let { field.groupValueOf(it) }
                    AppDropdownPreference(
                        items = listOf(
                            stringResource(RuleRes.string.rule_editor_rule_inherit_follow_short),
                            stringResource(RuleRes.string.rule_editor_rule_value_on),
                            stringResource(RuleRes.string.rule_editor_rule_value_off),
                        ),
                        selectedIndex = when (field.valueOf(draft)) {
                            null -> 0
                            true -> 1
                            false -> 2
                        },
                        title = stringResource(field.labelResId),
                        summary = stringResource(
                            RuleRes.string.rule_editor_rule_group_current,
                            stringResource(
                                RuleRes.string.rule_editor_rule_effective,
                                groupValue?.toString()
                                    ?: stringResource(RuleRes.string.rule_editor_rule_effective_unset),
                            ),
                        ),
                        itemIcons = listOf(
                            CoreRes.drawable.ic_tabler_link,
                            CoreRes.drawable.ic_tabler_check,
                            CoreRes.drawable.ic_tabler_x,
                        ),
                        enabled = editable,
                        onSelectedIndexChange = { index ->
                            onInheritSwitchChange(
                                field,
                                when (index) {
                                    1 -> true
                                    2 -> false
                                    else -> null
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * 规则级版本匹配器行。
 *
 * 标题是字段名，说明是当前取值或继承状态；已声明取值时行尾提供清除动作。
 *
 * @param field 当前匹配器字段
 * @param draft 规则草稿
 * @param group 所属规则组草稿，用于展示继承状态
 * @param enabled 是否允许编辑
 * @param onEdit 点击编辑回调
 * @param warning 字段提醒文案，非空时在行尾提供说明入口
 * @param onClear 清除回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorMatcherRow(
    field: RuleMatcherField,
    draft: RuleDraft,
    group: GroupDraft?,
    warning: String?,
    enabled: Boolean,
    onEdit: (RuleMatcherField) -> Unit,
    onClear: (RuleMatcherField) -> Unit,
) {
    val target = when (field) {
        RuleMatcherField.VERSION_CODE -> RuleEditorMatcherTarget.of(draft.versionCode)
        RuleMatcherField.VERSION_NAME -> RuleEditorMatcherTarget.of(draft.versionName)
    }
    val declared = when (field) {
        RuleMatcherField.VERSION_CODE -> draft.versionCode != null
        RuleMatcherField.VERSION_NAME -> draft.versionName != null
    }
    val groupTarget = when (field) {
        RuleMatcherField.VERSION_CODE -> RuleEditorMatcherTarget.of(group?.versionCode)
        RuleMatcherField.VERSION_NAME -> RuleEditorMatcherTarget.of(group?.versionName)
    }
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
    if (declared) {
        AppActionWithDividerPreference(
            title = stringResource(field.labelResId),
            summary = summary,
            enabled = enabled,
            onClick = { onEdit(field) },
            trailing = {
                if (!warning.isNullOrBlank()) {
                    AppInfoTooltip(text = warning, showArrow = false)
                }
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(RuleRes.string.rule_editor_matcher_clear),
                    enabled = enabled,
                    onClick = { onClear(field) },
                )
            },
        )
    } else {
        AppArrowPreference(
            title = stringResource(field.labelResId),
            summary = summary,
            enabled = enabled,
            onClick = { onEdit(field) },
            endActions = warning?.takeIf { it.isNotBlank() }?.let { message ->
                {
                    AppInfoTooltip(text = message, showArrow = false)
                }
            } ?: {},
        )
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
    @PreviewParameter(RuleEditorRulePreviewStateProvider::class) state: RuleEditorRulePreviewState,
) {
    AppTheme {
        RuleEditorRuleScreen(
            uiState = RuleEditorRuleUiState.Ready,
            meta = state.meta,
            draft = state.draft,
            errors = state.errors,
            warnings = state.warnings,
            validation = state.validation,
        )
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
    @PreviewParameter(RuleEditorRulePreviewStateProvider::class) state: RuleEditorRulePreviewState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorRuleScreen(
            uiState = RuleEditorRuleUiState.Ready,
            meta = state.meta,
            draft = state.draft,
            errors = state.errors,
            warnings = state.warnings,
            validation = state.validation,
        )
    }
}
