package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.rememberContainerNavigation
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormCardSection
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormRow
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppHorizontalDivider
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupSwitchField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCollapsibleCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldAddRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldListCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorFieldRow
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorMatcherTarget
import com.joker.defthand.feature.rule.impl.editor.component.actionLabelRes
import com.joker.defthand.feature.rule.impl.editor.component.resetMatchIconRes
import com.joker.defthand.feature.rule.impl.editor.component.resetMatchLabelRes
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupMeta
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorRuleRow
import com.joker.defthand.feature.rule.impl.editor.viewmodel.GroupEditorActionKey
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorGroupViewModel
import com.joker.defthand.feature.rule.impl.preview.RuleEditorGroupPreviewState
import com.joker.defthand.feature.rule.impl.preview.RuleEditorGroupPreviewStateProvider
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组编辑页面路由入口。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun RuleEditorGroupRoute(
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
    // 页面加载阶段：仅表示读取中、缺失或可编辑
    val uiState by viewModel.uiState.collectAsState()
    // 不随草稿变化的规则组元信息
    val meta by viewModel.meta.collectAsState()
    // 当前规则组草稿，表单唯一数据源
    val draft by viewModel.draft.collectAsState()
    // 当前草稿按字段展示的阻断级校验错误
    val errors by viewModel.errors.collectAsState()
    // 当前草稿按字段展示的提醒级校验信息
    val warnings by viewModel.fieldWarnings.collectAsState()
    // 组内规则列表条目
    val rules by viewModel.rules.collectAsState()
    // 保存任务是否进行中
    val saving by viewModel.saving.collectAsState()
    // 草稿相对最近保存基准是否存在未保存修改
    val dirty by viewModel.isDirty.collectAsState()
    // 当前等待用户确认的放弃或重置操作
    val confirmation by viewModel.confirmation.collectAsState()
    // AI 写规则状态：右上角入口生成的选择器候选与提示
    val aiAuthoring by viewModel.aiAuthoring.collectAsState()
    // 当前运行的辅助任务标识
    val activeAction by viewModel.activeAction.collectAsState()
    // 辅助任务是否运行中：运行期间锁定表单编辑与跳转
    val actionRunning by viewModel.actionRunning.collectAsState()
    // 进入下级页前保存失败时需要定位的首错字段
    val focusField by viewModel.focusField.collectAsState()

    RuleEditorGroupScreen(
        uiState = uiState,
        meta = meta,
        draft = draft,
        errors = errors,
        warnings = warnings,
        rules = rules,
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        aiAuthoring = aiAuthoring,
        activeAction = activeAction,
        actionRunning = actionRunning,
        focusField = focusField,
        onSave = viewModel::save,
        onFocusFieldConsumed = viewModel::onFocusFieldConsumed,
        onResetRequest = viewModel::requestReset,
        onBackRequest = viewModel::requestBack,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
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
}

/**
 * 规则组编辑页面骨架。
 *
 * 页面阶段只决定加载、缺失或表单三种骨架；草稿、校验与保存状态由表单 ViewModel 独立提供。
 * 保存成功后由 ViewModel 返回上一页，失败时保留草稿并提示。
 *
 * @param uiState 页面阶段状态
 * @param meta 规则组元信息
 * @param draft 当前规则组草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param rules 组内规则列表条目
 * @param saving 是否正在保存
 * @param dirty 是否存在未保存修改
 * @param confirmation 待确认的放弃或重置操作
 * @param aiAuthoring AI 写规则状态
 * @param activeAction 当前运行的辅助任务标识
 * @param actionRunning 辅助任务是否运行中
 * @param focusField 进入下级页前保存失败时需要定位的首错字段
 * @param onSave 保存回调，返回首个错误字段
 * @param onFocusFieldConsumed 消费待定位首错字段的回调
 * @param onResetRequest 请求重置回调
 * @param onBackRequest 请求返回回调
 * @param onConfirmDiscard 确认放弃修改回调
 * @param onConfirmReset 确认重置回调
 * @param onDismissConfirmation 关闭确认弹窗回调
 * @param onAskAiForRule 请求 AI 写规则回调
 * @param onApplyAiSelector 应用 AI 选择器回调
 * @param onDismissAi 清理 AI 状态回调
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
    uiState: RuleEditorGroupUiState = RuleEditorGroupUiState.Loading,
    meta: RuleEditorGroupMeta = RuleEditorGroupMeta(),
    draft: GroupDraft = GroupDraft(scope = meta.scope),
    errors: Map<GroupField, String> = emptyMap(),
    warnings: Map<GroupField, String> = emptyMap(),
    rules: List<RuleEditorRuleRow> = emptyList(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    aiAuthoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
    activeAction: FormActionKey? = null,
    actionRunning: Boolean = false,
    focusField: GroupField? = null,
    onSave: () -> GroupField? = { null },
    onFocusFieldConsumed: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onBackRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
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
        meta.isNew && meta.isGlobal -> stringResource(RuleRes.string.rule_editor_group_add_global)
        meta.isNew -> stringResource(RuleRes.string.rule_editor_group_add_app)
        else -> draft.name.ifBlank { stringResource(RuleRes.string.rule_group_detail_title) }
    }
    val subtitle = if (meta.isGlobal) {
        stringResource(RuleRes.string.rule_editor_tab_global)
    } else {
        meta.appName ?: meta.appId.orEmpty()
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

    when (uiState) {
        RuleEditorGroupUiState.Loading -> AppScaffold(
            titleText = title,
            subtitle = subtitle,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        RuleEditorGroupUiState.Missing -> AppScaffold(
            titleText = title,
            subtitle = subtitle,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) {
            EmptyData(
                message = RuleRes.string.rule_editor_group_missing,
                subtitle = null,
            )
        }

        RuleEditorGroupUiState.Ready -> {
            // 保存或辅助任务期间表单输入、显隐切换、增删、弹层入口全部锁定
            val editable = !saving && !actionRunning
            // 校验失败后待滚动定位的首错字段，由最新组合状态下的表单条目解析下标
            var focusTarget by remember { mutableStateOf<GroupField?>(null) }
            LaunchedEffect(focusField) {
                focusField?.let { field ->
                    focusTarget = field
                    onFocusFieldConsumed()
                }
            }
            // 内容函数只负责注册表单条目，交互状态统一由页面阶段持有，避免条目重组时丢失状态
            // 高级参数默认折叠，存在高级字段错误时保持展开以便定位首错
            var advancedUserExpanded by remember { mutableStateOf(false) }
            val advancedExpanded = resolveAdvancedExpanded(
                userExpanded = advancedUserExpanded,
                errors = errors,
                advancedFields = ADVANCED_GROUP_FIELDS,
            )
            // 已加入应用例外的包名，用于在选择器中标记「已在订阅中」
            val usedAppIds = remember(draft.apps) { draft.apps.orEmpty().map { it.id }.toSet() }
            // 包名到应用名的映射按已安装应用列表缓存
            val appNames = remember(meta.installedApps) {
                meta.installedApps.associate { it.appId to it.name }
            }
            val rows = AppFormItems<GroupField>().apply {
                ruleEditorGroupContent(
                    meta = meta,
                    draft = draft,
                    errors = errors,
                    warnings = warnings,
                    rules = rules,
                    editable = editable,
                    advancedExpanded = advancedExpanded,
                    onAdvancedToggle = { advancedUserExpanded = !advancedExpanded },
                    usedAppIds = usedAppIds,
                    appNames = appNames,
                    onTextChange = onTextChange,
                    onSwitchChange = onSwitchChange,
                    onListChange = onListChange,
                    onResetMatchChange = onResetMatchChange,
                    onVersionCodeChange = onVersionCodeChange,
                    onVersionNameChange = onVersionNameChange,
                    onAppExceptionAdd = onAppExceptionAdd,
                    onAppExceptionRemove = onAppExceptionRemove,
                    onAddRule = onAddRule,
                    onOpenRule = onOpenRule,
                    onDeleteRule = onDeleteRule,
                    onDuplicateRule = onDuplicateRule,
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
 * 规则组编辑表单正文。
 *
 * 所有条目按页面展示顺序注册，保存时通过字段定位首错条目；隐藏字段只保留草稿不参与校验与定位。
 *
 * @param meta 规则组元信息
 * @param draft 当前规则组草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param rules 组内规则列表条目
 * @param editable 是否允许编辑
 * @param advancedExpanded 高级参数是否展开
 * @param onAdvancedToggle 高级参数展开状态切换回调
 * @param usedAppIds 已加入应用例外的包名集合
 * @param appNames 包名到应用名的映射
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
 * @param onDuplicateRule 复制规则回调
 * @author Joker.X
 */
@Composable
private fun AppFormItems<GroupField>.ruleEditorGroupContent(
    meta: RuleEditorGroupMeta,
    draft: GroupDraft,
    errors: Map<GroupField, String>,
    warnings: Map<GroupField, String>,
    rules: List<RuleEditorRuleRow>,
    editable: Boolean,
    advancedExpanded: Boolean,
    onAdvancedToggle: () -> Unit,
    usedAppIds: Set<String>,
    appNames: Map<String, String>,
    onTextChange: (GroupTextField, String) -> Unit,
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit,
    onListChange: (GroupListField, List<String>) -> Unit,
    onResetMatchChange: (String?) -> Unit,
    onVersionCodeChange: (IntMatcherDraft?) -> Unit,
    onVersionNameChange: (StringMatcherDraft?) -> Unit,
    onAppExceptionAdd: (String) -> Unit,
    onAppExceptionRemove: (String) -> Unit,
    onAddRule: () -> Unit,
    onOpenRule: (RuleEditorRuleRow) -> Unit,
    onDeleteRule: (RuleEditorRuleRow) -> Unit,
    onDuplicateRule: (RuleEditorRuleRow, String?) -> Unit,
) {
    val isGlobal = meta.isGlobal
    val scope = meta.scope

    // 基础信息：名称与说明
    row("name", GroupField.NAME) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_group_section_basic),
            action = "",
            onAction = null,
        ) {
            GroupTextInput(
                field = GroupTextField.NAME,
                draft = draft,
                error = errors[GroupField.NAME],
                warning = warnings[GroupField.NAME],
                enabled = editable,
                onTextChange = onTextChange,
            )
        }
    }
    row("desc", GroupField.DESC) {
        GroupTextInput(
            field = GroupTextField.DESC,
            draft = draft,
            error = errors[GroupField.DESC],
            warning = warnings[GroupField.DESC],
            enabled = editable,
            onTextChange = onTextChange,
        )
    }

    // 组内规则列表：锚点参与首错定位，标题与首条或空态共用条目，标题右侧提供新增入口
    anchor("rules", GroupField.RULES)
    lazyItems {
        val problemCount = rules.count { row -> row.problemResId != null }
        val rulesError = errors[GroupField.RULES]
        val rulesHeading: @Composable () -> Unit = {
            AppPreferenceCategory(
                title = stringResource(RuleRes.string.rule_editor_group_section_rules, rules.size),
                endWidget = {
                    warnings[GroupField.RULES]?.takeIf { it.isNotBlank() }?.let { message ->
                        AppInfoTooltip(text = message, compact = true)
                    }
                    AppCategoryTextButton(
                        text = stringResource(RuleRes.string.rule_editor_rule_add),
                        color = if (editable) AppColors.primary else AppColors.disabledOnSurface,
                        onClick = { if (editable) onAddRule() },
                    )
                },
            )
        }
        if (rules.isEmpty()) {
            item(key = "rules-empty") {
                AppColumn(
                    modifier = Modifier.animateItem(),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                ) {
                    rulesHeading()
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyData(
                            modifier = Modifier.fillMaxWidth().height(EmptyCardHeight),
                            message = RuleRes.string.rule_editor_rules_empty,
                            subtitle = null,
                            onRetryClick = null,
                        )
                    }
                    if (!rulesError.isNullOrEmpty()) {
                        AppFormFieldError(rulesError)
                    }
                }
            }
        } else {
            rules.forEachIndexed { index, row ->
                item(key = "group-rule-${row.ruleKey}-${row.index}") {
                    AppColumn(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                    ) {
                        if (index == 0) {
                            rulesHeading()
                            if (problemCount > 0) {
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    AppBasicComponent(
                                        title = stringResource(
                                            RuleRes.string.rule_editor_group_rules_problem_count,
                                            problemCount,
                                        ),
                                        titleColor = AppColors.error,
                                    )
                                }
                            }
                        }
                        RuleEditorRuleCard(
                            row = row,
                            enabled = editable,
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
                                if (editable) {
                                    AppDialogState.confirm(
                                        title = AppDialogState.resolveString(RuleRes.string.rule_editor_rule_delete),
                                        summary = AppDialogState.resolveString(
                                            RuleRes.string.rule_editor_rule_delete_text,
                                        ),
                                        confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                                        cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                                        onConfirm = { onDeleteRule(row) },
                                    )
                                }
                            },
                        )
                    }
                }
            }
            if (!rulesError.isNullOrEmpty()) {
                item(key = "rules-error") {
                    AppFormFieldError(rulesError)
                }
            }
        }
    }

    // 再次触发条件
    row("reset-match", GroupField.RESET_MATCH) {
        AppFormGroup {
            item(key = "reset-match") {
                AppDropdownPreference(
                    // 选项只放中文说法；未设置与「每次打开新页面」等价，不再单列一项「默认」
                    items = RuleEditorOptions.RESET_MATCHES.map { value ->
                        resetMatchLabelRes(value)?.let { resId -> stringResource(resId) } ?: value
                    },
                    selectedIndex = RuleEditorOptions.RESET_MATCHES
                        .indexOf(draft.resetMatch)
                        .let { if (it < 0) DEFAULT_RESET_MATCH_INDEX else it },
                    title = stringResource(RuleRes.string.rule_editor_group_reset_match),
                    summary = stringResource(RuleRes.string.rule_editor_group_reset_match_hint),
                    // 菜单项按重置范围给出页面、重置与应用图标
                    itemIcons = RuleEditorOptions.RESET_MATCHES.map { value -> resetMatchIconRes(value) },
                    enabled = editable,
                    onSelectedIndexChange = { index ->
                        onResetMatchChange(RuleEditorOptions.RESET_MATCHES.getOrNull(index))
                    },
                )
            }
        }
        AppFormFieldError(errors[GroupField.RESET_MATCH])
    }

    // 作用范围：仅应用规则组展示生效界面与排除界面，字符串列表按条目懒加载
    listFieldSection(
        field = GroupListField.ACTIVITY_IDS,
        ruleField = GroupField.ACTIVITY_IDS,
        draft = draft,
        enabled = editable,
        visible = !isGlobal,
        sectionTitleResId = RuleRes.string.rule_editor_group_section_scope,
        error = errors[GroupField.ACTIVITY_IDS],
        warning = warnings[GroupField.ACTIVITY_IDS],
        onListChange = onListChange,
    )
    listFieldSection(
        field = GroupListField.EXCLUDE_ACTIVITY_IDS,
        ruleField = GroupField.EXCLUDE_ACTIVITY_IDS,
        draft = draft,
        enabled = editable,
        visible = !isGlobal,
        error = errors[GroupField.EXCLUDE_ACTIVITY_IDS],
        warning = warnings[GroupField.EXCLUDE_ACTIVITY_IDS],
        onListChange = onListChange,
    )

    // 全局基础开关：匹配任意应用
    row("match-any-app", GroupField.MATCH_ANY_APP, visible = isGlobal) {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
            AppFormGroup {
                item(key = GroupSwitchField.MATCH_ANY_APP.key) {
                    AppSwitchPreference(
                        title = stringResource(GroupSwitchField.MATCH_ANY_APP.labelResId),
                        summary = GroupSwitchField.MATCH_ANY_APP.hintResId?.let { stringResource(it) },
                        checked = GroupSwitchField.MATCH_ANY_APP.valueOf(draft),
                        onCheckedChange = { onSwitchChange(GroupSwitchField.MATCH_ANY_APP, it) },
                        enabled = editable,
                        endActions = {
                            warnings[GroupField.MATCH_ANY_APP]?.takeIf { it.isNotBlank() }?.let { message ->
                                AppInfoTooltip(text = message, showArrow = false)
                            }
                        },
                    )
                }
            }
            AppFormFieldError(errors[GroupField.MATCH_ANY_APP])
        }
    }

    // 高级参数收敛为单个列表项：标题卡与展开内容共同参与条目位移
    GroupField.entries
        .filter { field -> field.advanced && field.scope.matches(scope) }
        .forEach { field ->
            anchor("advanced-${field.name}", field, visible = advancedExpanded)
        }
    row("advanced") {
        RuleEditorCollapsibleCard(
            collapsedTitleResId = RuleRes.string.rule_editor_group_advanced_expand,
            expandedTitleResId = RuleRes.string.rule_editor_group_advanced_collapse,
            expanded = advancedExpanded,
            onToggle = onAdvancedToggle,
            enabled = editable,
        ) {
            GroupAdvancedFields(
                scope = scope,
                draft = draft,
                errors = errors,
                warnings = warnings,
                editable = editable,
                onTextChange = onTextChange,
                onSwitchChange = onSwitchChange,
            )
        }
    }

    // 版本匹配器：仅应用规则组展示
    // 版本名错误定位到同一张版本卡片的首行，锚点放在卡片行之前
    anchor("version-name-anchor", GroupField.VERSION_NAME, visible = !isGlobal)
    row("version-code", GroupField.VERSION_CODE, visible = !isGlobal) {
        AppColumn {
            AppFormCardSection(
                title = stringResource(RuleRes.string.rule_editor_rule_section_version),
            ) {
                item(key = "version-code-row") {
                    VersionMatcherRow(
                        titleResId = RuleRes.string.rule_editor_matcher_version_code,
                        summary = RuleEditorMatcherTarget.of(draft.versionCode).compactText()
                            .ifEmpty { stringResource(RuleRes.string.rule_editor_info_not_set) },
                        warning = warnings[GroupField.VERSION_CODE],
                        enabled = editable,
                        onClick = {
                            if (editable) {
                                RuleEditorMatcherSheet.show(
                                    target = RuleEditorMatcherTarget.of(draft.versionCode),
                                    onConfirm = { edited -> onVersionCodeChange(edited.toIntMatcher()) },
                                    onClear = { onVersionCodeChange(null) },
                                )
                            }
                        },
                    )
                }
                item(key = "version-name-row") {
                    VersionMatcherRow(
                        titleResId = RuleRes.string.rule_editor_matcher_version_name,
                        summary = RuleEditorMatcherTarget.of(draft.versionName).compactText()
                            .ifEmpty { stringResource(RuleRes.string.rule_editor_info_not_set) },
                        warning = warnings[GroupField.VERSION_NAME],
                        enabled = editable,
                        onClick = {
                            if (editable) {
                                RuleEditorMatcherSheet.show(
                                    target = RuleEditorMatcherTarget.of(draft.versionName),
                                    onConfirm = { edited -> onVersionNameChange(edited.toStringMatcher()) },
                                    onClear = { onVersionNameChange(null) },
                                )
                            }
                        },
                    )
                }
            }
            AppFormFieldError(errors[GroupField.VERSION_CODE] ?: errors[GroupField.VERSION_NAME])
        }
    }

    // 应用例外：仅全局规则组展示，标题与首张卡片共用条目，逐条应用保持独立懒加载
    anchor("apps", GroupField.APPS, visible = isGlobal)
    if (isGlobal) {
        // 打开应用选择器，支持已安装应用列表与手动输入包名两种来源
        val openAppPicker: () -> Unit = {
            if (editable) {
                RuleEditorAppPickerSheet.show(
                    installed = meta.installedApps,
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
            }
        }
        lazyItems {
            val apps = draft.apps.orEmpty()
            val appsError = errors[GroupField.APPS]
            val appsHeading: @Composable () -> Unit = {
                AppPreferenceCategory(
                    title = stringResource(RuleRes.string.rule_editor_group_section_global),
                    endWidget = warnings[GroupField.APPS]?.takeIf { it.isNotBlank() }?.let { message ->
                        {
                            AppInfoTooltip(text = message, compact = true)
                        }
                    },
                )
            }
            if (apps.isEmpty()) {
                item(key = "apps-empty") {
                    AppColumn(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                    ) {
                        appsHeading()
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            EmptyData(
                                modifier = Modifier.fillMaxWidth().height(EmptyCardHeight),
                                message = RuleRes.string.rule_editor_group_app_exceptions_empty,
                                subtitle = RuleRes.string.rule_editor_group_app_exceptions_hint,
                                retryButtonText = RuleRes.string.rule_editor_group_app_exceptions_add,
                                onRetryClick = if (editable) openAppPicker else null,
                            )
                        }
                        if (!appsError.isNullOrEmpty()) {
                            AppFormFieldError(appsError)
                        }
                    }
                }
            } else {
                apps.forEachIndexed { index, app ->
                    item(key = "app-exception-${app.id}") {
                        AppColumn(
                            modifier = Modifier.animateItem(),
                            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                        ) {
                            if (index == 0) appsHeading()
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
                item(key = "apps-add") {
                    // 新增行与字段错误收敛为同一条目，错误就近显示在新增行下方
                    AppColumn(
                        modifier = Modifier.animateItem(),
                        verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                    ) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            RuleEditorFieldAddRow(
                                textResId = RuleRes.string.rule_editor_group_app_exceptions_add,
                                enabled = editable,
                                onAdd = openAppPicker,
                            )
                        }
                        if (!appsError.isNullOrEmpty()) {
                            AppFormFieldError(appsError)
                        }
                    }
                }
            }
        }
    }

}

/**
 * 规则组高级参数两列栅格与开关分组。
 *
 * @param scope 规则组作用域，决定可见高级字段
 * @param draft 规则组草稿
 * @param errors 按字段展示的阻断级校验错误
 * @param warnings 按字段展示的提醒级校验信息
 * @param editable 是否允许编辑
 * @param onTextChange 文本与数值字段变更回调
 * @param onSwitchChange 开关字段变更回调
 * @author Joker.X
 */
@Composable
private fun GroupAdvancedFields(
    scope: RuleGroupScope,
    draft: GroupDraft,
    errors: Map<GroupField, String>,
    warnings: Map<GroupField, String>,
    editable: Boolean,
    onTextChange: (GroupTextField, String) -> Unit,
    onSwitchChange: (GroupSwitchField, Boolean) -> Unit,
) {
    val advancedFields = GroupField.entries
        .filter { field -> field.advanced && field.scope.matches(scope) }
    val textFields = advancedFields.mapNotNull { field ->
        GroupTextField.entries.firstOrNull { it.name == field.name }?.let { field to it }
    }
    val switchFields = advancedFields.mapNotNull { field ->
        GroupSwitchField.entries.firstOrNull { it.name == field.name }?.let { field to it }
    }
    val keyField = textFields.firstOrNull { (_, textField) -> textField == GroupTextField.KEY }
    val gridTextFields = textFields.filterNot { (_, textField) -> textField == GroupTextField.KEY }
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        keyField?.let { (field, textField) ->
            val summary = listOfNotNull(
                textField.hintResId?.let { stringResource(it) },
                warnings[field]?.takeIf { it.isNotBlank() },
            ).joinToString("\n").takeIf { it.isNotBlank() }
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppStepperPreference(
                        value = textField.valueOf(draft).toIntOrNull() ?: 0,
                        onValueChange = { value -> onTextChange(textField, value.toString()) },
                        title = stringResource(textField.labelResId),
                        summary = summary,
                        minValue = 0,
                        enabled = editable,
                    )
                }
                AppFormFieldError(errors[field])
            }
        }
        // 短小高级参数按两列栅格排列，减少展开后的垂直占用
        gridTextFields.chunked(2).forEach { rowFields ->
            AppFormRow {
                rowFields.forEach { (field, textField) ->
                    val unit = textField.unitResId?.let { stringResource(it) }
                    val label = unit?.let { "${stringResource(textField.labelResId)} · $it" }
                        ?: stringResource(textField.labelResId)
                    val tip = groupFieldTipResId(textField)?.let { stringResource(it) }
                    AppInputView(
                        value = textField.valueOf(draft),
                        onValueChange = { value -> onTextChange(textField, value) },
                        modifier = Modifier.weight(1f),
                        title = label,
                        showClearButton = true,
                        errorMessage = errors[field].orEmpty(),
                        enabled = editable,
                        keyboardOptions = if (textField.numeric) {
                            KeyboardOptions(keyboardType = KeyboardType.Number)
                        } else {
                            KeyboardOptions.Default
                        },
                        required = field.isRequired(draft),
                        trailingIcon = {
                            val message = warnings[field]?.takeIf { it.isNotBlank() } ?: tip
                            if (message != null) {
                                AppInfoTooltip(text = message, showArrow = false)
                            } else {
                                // 无说明时保留与图标按钮等高的空占位，保证两列输入卡片等高
                                Spacer(modifier = Modifier.height(SizeIconButton))
                            }
                        },
                    )
                }
            }
        }
        if (switchFields.isNotEmpty()) {
            AppFormGroup {
                switchFields.forEach { (field, switchField) ->
                    item(key = field.key) {
                        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                            AppSwitchPreference(
                                title = stringResource(switchField.labelResId),
                                summary = switchField.hintResId?.let { stringResource(it) },
                                checked = switchField.valueOf(draft),
                                onCheckedChange = { value -> onSwitchChange(switchField, value) },
                                enabled = editable,
                                endActions = {
                                    warnings[field]?.takeIf { it.isNotBlank() }?.let { message ->
                                        AppInfoTooltip(text = message, showArrow = false)
                                    }
                                },
                            )
                            AppFormFieldError(errors[field])
                        }
                    }
                }
            }
        }
    }
}

/**
 * 规则组文本与数值输入项。
 *
 * @param field 字段
 * @param draft 规则组草稿
 * @param error 字段错误文案
 * @param enabled 是否允许编辑
 * @param onTextChange 文本变更回调
 * @author Joker.X
 */
@Composable
private fun GroupTextInput(
    field: GroupTextField,
    draft: GroupDraft,
    error: String?,
    warning: String? = null,
    enabled: Boolean,
    onTextChange: (GroupTextField, String) -> Unit,
) {
    val unit = field.unitResId?.let { stringResource(it) }
    val title = unit?.let { "${stringResource(field.labelResId)} · $it" }
        ?: stringResource(field.labelResId)
    val tip = groupFieldTipResId(field)?.let { stringResource(it) }
    AppInputView(
        value = field.valueOf(draft),
        onValueChange = { value -> onTextChange(field, value) },
        modifier = Modifier.fillMaxWidth(),
        title = title,
        label = field.hintResId?.let { stringResource(it) }.orEmpty(),
        errorMessage = error.orEmpty(),
        enabled = enabled,
        showClearButton = true,
        keyboardOptions = if (field.numeric) {
            KeyboardOptions(keyboardType = KeyboardType.Number)
        } else {
            KeyboardOptions.Default
        },
        required = GroupField.valueOf(field.name).isRequired(draft),
        trailingIcon = (warning?.takeIf { it.isNotBlank() } ?: tip)?.let { message ->
            {
                AppInfoTooltip(text = message, showArrow = false)
            }
        },
    )
}

/**
 * 获取规则组文本字段的提示文案资源；含义不够直观的高级参数提供说明，其余字段返回 null。
 *
 * @param field 规则组文本字段
 * @return 提示文案资源 ID，不需要说明时返回 null
 * @author Joker.X
 */
private fun groupFieldTipResId(field: GroupTextField): Int? = when (field) {
    GroupTextField.ORDER -> RuleRes.string.rule_editor_field_order_hint
    GroupTextField.MATCH_TIME -> RuleRes.string.rule_editor_field_match_time_hint
    GroupTextField.MATCH_DELAY -> RuleRes.string.rule_editor_field_match_delay_hint
    GroupTextField.ACTION_CD -> RuleRes.string.rule_editor_field_action_cd_hint
    GroupTextField.ACTION_CD_KEY -> RuleRes.string.rule_editor_field_action_cd_key_hint
    GroupTextField.ACTION_DELAY -> RuleRes.string.rule_editor_field_action_delay_hint
    GroupTextField.ACTION_MAXIMUM -> RuleRes.string.rule_editor_field_action_maximum_hint
    GroupTextField.ACTION_MAXIMUM_KEY -> RuleRes.string.rule_editor_field_action_maximum_key_hint
    GroupTextField.FORCED_TIME -> RuleRes.string.rule_editor_field_forced_time_hint
    GroupTextField.PRIORITY_TIME -> RuleRes.string.rule_editor_field_priority_time_hint
    GroupTextField.PRIORITY_ACTION_MAXIMUM -> RuleRes.string.rule_editor_field_priority_action_maximum_hint
    else -> null
}

/**
 * 版本匹配器设置行。
 *
 * @param titleResId 行标题资源 ID
 * @param summary 当前匹配器摘要
 * @param enabled 是否允许编辑
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun VersionMatcherRow(
    titleResId: Int,
    summary: String,
    warning: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AppArrowPreference(
        title = stringResource(titleResId),
        summary = summary,
        enabled = enabled,
        onClick = onClick,
        endActions = warning?.takeIf { it.isNotBlank() }?.let { message ->
            {
                AppInfoTooltip(text = message, showArrow = false)
            }
        } ?: {},
    )
}

/**
 * 规则组的列表字段。
 *
 * 字段头作为字段定位行，逐条取值、空态、添加行与错误提醒拆分为独立懒加载条目，
 * 条目仅在滚动到可见区域时组合。
 *
 * @param field 字段
 * @param ruleField 字段对应的校验字段
 * @param draft 规则组草稿
 * @param enabled 是否允许编辑
 * @param visible 是否展示，隐藏字段不注册懒加载条目且不参与定位
 * @param sectionTitleResId 区块标题资源 ID，为空时不展示
 * @param error 字段错误文案
 * @param warning 字段提醒文案
 * @param onListChange 列表变更回调
 * @author Joker.X
 */
private fun AppFormItems<GroupField>.listFieldSection(
    field: GroupListField,
    ruleField: GroupField,
    draft: GroupDraft,
    enabled: Boolean,
    visible: Boolean,
    sectionTitleResId: Int? = null,
    error: String? = null,
    warning: String? = null,
    onListChange: (GroupListField, List<String>) -> Unit,
) {
    anchor("list-${field.name}", ruleField, visible)
    if (visible) {
        lazyItems {
            item(key = "list-${field.name}-group") {
                val values = field.valueOf(draft)
                // 字段头、条目、空态、添加行与错误提醒收敛为单个条目，由页面统一提供条目间距
                AppColumn(
                    modifier = Modifier.animateItem(),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                ) {
                    if (sectionTitleResId != null) {
                        AppPreferenceCategory(title = stringResource(sectionTitleResId))
                    }
                    RuleEditorFieldListCard(
                        fieldTitleResId = field.labelResId,
                        fieldSummaryResId = field.hintResId,
                        headerEndWidget = warning?.takeIf { it.isNotBlank() }?.let { message ->
                            {
                                AppInfoTooltip(text = message, showArrow = false)
                            }
                        },
                        itemCount = values.size,
                        emptyTextResId = RuleRes.string.rule_editor_list_empty,
                        addTextResId = RuleRes.string.rule_editor_list_add,
                        enabled = enabled,
                        onAdd = {
                            if (enabled) {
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
                            }
                        },
                    ) { index ->
                        RuleEditorFieldRow(
                            title = values.getOrNull(index).orEmpty(),
                            actions = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                                    enabled = enabled,
                                    onClick = { onListChange(field, values.filterIndexed { i, _ -> i != index }) },
                                )
                            },
                        )
                    }
                    if (!error.isNullOrEmpty()) {
                        AppFormFieldError(error)
                    }
                }
            }
        }
    }
}

/**
 * 组内规则条目。
 *
 * 规则字段在规则编辑页维护，这里只展示定位信息与选择器摘要；选择器摘要使用等宽字体，
 * 便于与规则作者给出的书写形式对照。
 *
 * @param row 规则条目
 * @param enabled 是否允许操作
 * @param onOpen 进入规则编辑回调
 * @param onDuplicate 复制规则回调
 * @param onDelete 删除规则回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorRuleCard(
    row: RuleEditorRuleRow,
    enabled: Boolean,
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
    val navigation = rememberContainerNavigation(onOpen)
    AppCard(modifier = Modifier.fillMaxWidth().then(navigation.modifier)) {
        AppBasicComponent(
            title = title,
            summary = summary,
            enabled = enabled,
            onClick = if (enabled) navigation.onClick else null,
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
        // 卡片底部操作行：低频动作统一收敛到右下角
        AppHorizontalDivider(modifier = Modifier.padding(horizontal = SpacePaddingLarge))
        AppRow(
            modifier = Modifier.fillMaxWidth(),
            padding = SpacePaddingLarge,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.End),
        ) {
            // 复制用复制图标：加号会被理解成「新增」，与真实含义不符
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_copy),
                contentDescription = stringResource(RuleRes.string.rule_editor_rule_copy),
                enabled = enabled,
                onClick = onDuplicate,
            )
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                enabled = enabled,
                onClick = onDelete,
            )
        }
    }
}

/**
 * 字段提醒文案。
 *
 * @param message 提醒内容，为空时不展示
 * @author Joker.X
 */
/** 重置匹配下拉中「跟随默认」项的下标。 */
private const val DEFAULT_RESET_MATCH_INDEX = 0

/**
 * 规则组编辑页面浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleEditorGroupPreview(
    // 预览数据覆盖全局规则组与应用规则组两种形态。
    @PreviewParameter(RuleEditorGroupPreviewStateProvider::class) state: RuleEditorGroupPreviewState,
) {
    AppTheme {
        RuleEditorGroupScreen(
            uiState = state.uiState,
            meta = state.meta,
            draft = state.draft,
            errors = state.errors,
            warnings = state.warnings,
            rules = state.rules,
        )
    }
}

/**
 * 规则组编辑页面深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleEditorGroupPreviewDark(
    // 预览数据覆盖全局规则组与应用规则组两种形态。
    @PreviewParameter(RuleEditorGroupPreviewStateProvider::class) state: RuleEditorGroupPreviewState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorGroupScreen(
            uiState = state.uiState,
            meta = state.meta,
            draft = state.draft,
            errors = state.errors,
            warnings = state.warnings,
            rules = state.rules,
        )
    }
}

/**
 * 规则组高级参数栅格浅色 + 深色预览。
 *
 * 覆盖有说明图标与无说明占位混排的两列输入卡片。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorGroupAdvancedPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorCollapsibleCard(
                collapsedTitleResId = RuleRes.string.rule_editor_group_advanced_expand,
                expandedTitleResId = RuleRes.string.rule_editor_group_advanced_collapse,
                expanded = true,
                onToggle = {},
            ) {
                GroupAdvancedFields(
                    scope = RuleGroupScope.App,
                    draft = GroupDraft(scope = RuleGroupScope.App),
                    errors = emptyMap(),
                    warnings = emptyMap(),
                    editable = true,
                    onTextChange = { _, _ -> },
                    onSwitchChange = { _, _ -> },
                )
            }
        }
    }
}
