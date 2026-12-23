package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.util.isValidAppId
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAddButton
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCategorySheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCategoryTarget
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorEntryCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorGroupCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorScaleCard
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorDraft
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorField
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorTab
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorViewModel
import com.joker.defthand.feature.rule.impl.preview.RuleEditorPreviewState
import com.joker.defthand.feature.rule.impl.preview.RuleEditorPreviewStateProvider
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 编辑模式标签顺序：订阅信息、规则类别、全局规则组、应用规则组。 */
private val EditorTabTitles = listOf(
    RuleRes.string.rule_editor_tab_info,
    RuleRes.string.rule_editor_tab_category,
    RuleRes.string.rule_editor_tab_global,
    RuleRes.string.rule_editor_tab_app,
)

/**
 * 订阅编辑页路由入口。
 *
 * 页面状态由 ViewModel 逐项暴露，Route 只负责收集状态并转发事件。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun RuleEditorRoute(
    navKey: RuleRoutes.RuleEditor,
    viewModel: RuleEditorViewModel = hiltViewModel<
        RuleEditorViewModel,
        RuleEditorViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 页面阶段：Loading / Ready / NotFound
    val uiState by viewModel.uiState.collectAsState()
    // 订阅编辑草稿：基础信息、类别、全局规则组与应用
    val draft by viewModel.draft.collectAsState()
    // 字段级阻断错误：按字段展示在对应输入项下方
    val errors by viewModel.errors.collectAsState()
    // 字段级提醒信息：不阻断保存，仅作为提示展示
    val warnings by viewModel.fieldWarnings.collectAsState()
    // 保存进行中标记：保存期间禁用全部编辑与返回
    val saving by viewModel.saving.collectAsState()
    // 是否存在未保存改动：控制返回确认流程
    val dirty by viewModel.isDirty.collectAsState()
    // 当前确认弹窗：放弃修改或重置表单
    val confirmation by viewModel.confirmation.collectAsState()
    // 辅助任务运行标记：与保存互斥
    val actionRunning by viewModel.actionRunning.collectAsState()
    // 需要滚动定位的首个错误字段
    val focusField by viewModel.focusField.collectAsState()

    // 从下级编辑页返回时刷新草稿，避免下级页写入的内容被旧草稿覆盖
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPageResume()
    }

    RuleEditorScreen(
        uiState = uiState,
        draft = draft,
        errors = errors,
        warnings = warnings,
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        actionRunning = actionRunning,
        focusField = focusField,
        onFocusFieldConsumed = viewModel::consumeFocusField,
        onSave = { viewModel.save() },
        onResetRequest = viewModel::requestReset,
        onBackRequest = viewModel::requestBack,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onNameChange = viewModel::onNameChange,
        onVersionChange = viewModel::onVersionChange,
        onAddCategory = viewModel::onAddCategory,
        onUpdateCategory = viewModel::onUpdateCategory,
        onDeleteCategory = viewModel::onDeleteCategory,
        onDeleteGroup = viewModel::onDeleteGroup,
        onOpenGroup = viewModel::onOpenGroup,
        onAddGlobalGroup = viewModel::onAddGlobalGroup,
        onOpenApp = viewModel::onOpenApp,
        onUpsertApp = viewModel::onUpsertApp,
        onRenameApp = viewModel::onRenameApp,
        onDeleteApp = viewModel::onDeleteApp,
        onDuplicateGroup = viewModel::onDuplicateGroup,
        onRemoteNoticeShown = viewModel::onRemoteNoticeShown,
    )
}

/**
 * 订阅编辑页。
 *
 * 四个标签页共用同一份草稿，标签切换只改变展示范围，不触发保存。
 * 保存、重置与返回确认由 [AppFormScaffold] 统一处理。
 *
 * @param uiState 页面阶段状态
 * @param draft 当前订阅草稿
 * @param errors 字段级阻断错误
 * @param warnings 字段级提醒信息
 * @param validation 完整校验结果
 * @param saving 是否正在保存
 * @param dirty 是否存在未保存改动
 * @param confirmation 当前确认弹窗
 * @param actionRunning 辅助任务是否运行中
 * @param focusField 需要定位的错误字段
 * @param onFocusFieldConsumed 消费错误字段定位请求
 * @param onSave 保存入口，返回首个错误字段
 * @param onResetRequest 请求重置
 * @param onBackRequest 请求返回
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置
 * @param onDismissConfirmation 关闭确认弹窗
 * @param onNameChange 订阅名称变更
 * @param onVersionChange 版本号变更
 * @param onAddCategory 新增类别
 * @param onUpdateCategory 修改类别
 * @param onDeleteCategory 删除类别
 * @param onDeleteGroup 删除规则组
 * @param onOpenGroup 打开规则组
 * @param onAddGlobalGroup 新增全局规则组
 * @param onOpenApp 打开应用
 * @param onUpsertApp 新增或修改应用
 * @param onRenameApp 重命名应用
 * @param onDeleteApp 删除应用
 * @param onDuplicateGroup 复制规则组
 * @param onRemoteNoticeShown 远程订阅提示已展示
 * @author Joker.X
 */
@Composable
fun RuleEditorScreen(
    uiState: RuleEditorUiState = RuleEditorUiState.Loading,
    draft: SubscriptionEditorDraft = SubscriptionEditorDraft(info = SubscriptionDraft(version = "1")),
    errors: Map<SubscriptionEditorField, String> = emptyMap(),
    warnings: Map<SubscriptionEditorField, String> = emptyMap(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    actionRunning: Boolean = false,
    focusField: SubscriptionEditorField? = null,
    onFocusFieldConsumed: () -> Unit = {},
    onSave: () -> SubscriptionEditorField? = { null },
    onResetRequest: () -> Unit = {},
    onBackRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onNameChange: (String) -> Unit = {},
    onVersionChange: (String) -> Unit = {},
    onAddCategory: (String, String) -> Unit = { _, _ -> },
    onUpdateCategory: (Int, String, String) -> Unit = { _, _, _ -> },
    onDeleteCategory: (Int) -> Unit = {},
    onDeleteGroup: (RuleEditorGroupRow) -> Unit = {},
    onOpenGroup: (RuleEditorGroupRow) -> Unit = {},
    onAddGlobalGroup: () -> Unit = {},
    onOpenApp: (String) -> Unit = {},
    onUpsertApp: (String?, String, String?) -> Unit = { _, _, _ -> },
    onRenameApp: (RuleEditorAppRow, String) -> Unit = { _, _ -> },
    onDeleteApp: (String) -> Unit = {},
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit = { _, _ -> },
    onRemoteNoticeShown: () -> Unit = {},
) {
    val title = when (uiState) {
        RuleEditorUiState.Loading -> stringResource(RuleRes.string.rule_editor_title)
        RuleEditorUiState.NotFound -> stringResource(RuleRes.string.rule_editor_title)
        is RuleEditorUiState.Ready -> if (uiState.isNew) {
            stringResource(RuleRes.string.rule_editor_title_new)
        } else {
            stringResource(RuleRes.string.rule_editor_title)
        }
    }
    when (uiState) {
        RuleEditorUiState.Loading -> AppScaffold(
            titleText = title,
            subtitle = draft.info.name,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        RuleEditorUiState.NotFound -> AppScaffold(
            titleText = title,
            subtitle = draft.info.name,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) {
            EmptyData(
                message = RuleRes.string.rule_editor_load_failed,
                subtitle = null,
            )
        }

        is RuleEditorUiState.Ready -> {
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var focusTarget by remember { mutableStateOf<SubscriptionEditorField?>(null) }
            // 保存或辅助任务期间统一锁定全部编辑入口
            val editable = !saving && !actionRunning
            // 远程订阅首次进入时提示，提示后不重复展示
            LaunchedEffect(uiState.isRemote, uiState.remoteNoticeShown) {
                if (uiState.isRemote && !uiState.remoteNoticeShown) {
                    AppSnackbar.show(RuleRes.string.rule_editor_remote_notice)
                    onRemoteNoticeShown()
                }
            }
            // 进入下级页前的保存失败定位请求
            LaunchedEffect(focusField) {
                val target = focusField ?: return@LaunchedEffect
                selectedTab = target.tab.ordinal
                focusTarget = target
                onFocusFieldConsumed()
            }
            val rows = AppFormItems<SubscriptionEditorField>().apply {
                subscriptionEditorContent(
                    ready = uiState,
                    selectedTab = selectedTab,
                    draft = draft,
                    errors = errors,
                    warnings = warnings,
                    editable = editable,
                    onNameChange = onNameChange,
                    onVersionChange = onVersionChange,
                    onAddCategory = onAddCategory,
                    onUpdateCategory = onUpdateCategory,
                    onDeleteCategory = onDeleteCategory,
                    onDeleteGroup = onDeleteGroup,
                    onOpenGroup = onOpenGroup,
                    onAddGlobalGroup = onAddGlobalGroup,
                    onOpenApp = onOpenApp,
                    onUpsertApp = onUpsertApp,
                    onRenameApp = onRenameApp,
                    onDeleteApp = onDeleteApp,
                    onDuplicateGroup = onDuplicateGroup,
                )
            }
            val focusIndex = focusTarget?.let(rows::indexOf)
            AppFormScaffold(
                title = title,
                subtitle = draft.info.name,
                saving = saving,
                dirty = dirty,
                confirmation = confirmation,
                onBackRequest = onBackRequest,
                onSave = {
                    val field = onSave()
                    if (field != null) {
                        selectedTab = field.tab.ordinal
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
                topBarBottomContent = {
                    AppSegmentButton(
                        items = EditorTabTitles.map { stringResource(it) },
                        selectedIndex = selectedTab,
                        onSelectedIndexChange = { index ->
                            if (editable) selectedTab = index
                        },
                        enabled = editable,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpaceHorizontalMedium)
                            .padding(bottom = SpaceVerticalSmall),
                    )
                },
            ) {
                rows.render(this)
            }
        }
    }
}

/** 订阅编辑表单正文，按页面展示顺序注册全部字段。 */
private fun AppFormItems<SubscriptionEditorField>.subscriptionEditorContent(
    ready: RuleEditorUiState.Ready,
    selectedTab: Int,
    draft: SubscriptionEditorDraft,
    errors: Map<SubscriptionEditorField, String>,
    warnings: Map<SubscriptionEditorField, String>,
    editable: Boolean,
    onNameChange: (String) -> Unit,
    onVersionChange: (String) -> Unit,
    onAddCategory: (String, String) -> Unit,
    onUpdateCategory: (Int, String, String) -> Unit,
    onDeleteCategory: (Int) -> Unit,
    onDeleteGroup: (RuleEditorGroupRow) -> Unit,
    onOpenGroup: (RuleEditorGroupRow) -> Unit,
    onAddGlobalGroup: () -> Unit,
    onOpenApp: (String) -> Unit,
    onUpsertApp: (String?, String, String?) -> Unit,
    onRenameApp: (RuleEditorAppRow, String) -> Unit,
    onDeleteApp: (String) -> Unit,
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit,
) {
    row("scale", null, visible = selectedTab == RuleEditorTab.Info.ordinal) {
        RuleEditorScaleCard(
            categoryCount = draft.info.categories.size,
            appCount = ready.apps.size,
            groupCount = ready.groupCount,
            ruleCount = ready.ruleCount,
        )
    }
    row("info-name", SubscriptionEditorField.NAME, visible = selectedTab == RuleEditorTab.Info.ordinal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_info_heading),
            action = "",
            onAction = null,
        ) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                AppInputView(
                    value = draft.info.name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(SubscriptionInfoField.NAME.titleResId),
                    label = SubscriptionInfoField.NAME.hintResId?.let { stringResource(it) }.orEmpty(),
                    errorMessage = errors[SubscriptionEditorField.NAME].orEmpty(),
                    enabled = editable,
                    showClearButton = true,
                )
                SubscriptionEditorWarning(warnings[SubscriptionEditorField.NAME])
            }
        }
    }
    row("info-version", SubscriptionEditorField.VERSION, visible = selectedTab == RuleEditorTab.Info.ordinal) {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
            AppInputView(
                value = draft.info.version.orEmpty(),
                onValueChange = onVersionChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(SubscriptionInfoField.VERSION.titleResId),
                label = SubscriptionInfoField.VERSION.hintResId?.let { stringResource(it) }.orEmpty(),
                errorMessage = errors[SubscriptionEditorField.VERSION].orEmpty(),
                enabled = editable,
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            SubscriptionEditorWarning(warnings[SubscriptionEditorField.VERSION])
        }
    }
    row("info-readonly", null, visible = selectedTab == RuleEditorTab.Info.ordinal) {
        AppFormGroup {
            item("info-id") {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_info_id),
                    summary = draft.info.id?.toString() ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    enabled = false,
                    onClick = null,
                )
            }
            item("info-author") {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_info_author),
                    summary = draft.info.author?.takeIf { it.isNotBlank() }
                        ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    enabled = false,
                    onClick = null,
                )
            }
            animatedFormItem(
                key = "info-update-url",
                expanded = !draft.info.updateUrl.isNullOrBlank(),
            ) {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_info_update_url),
                    summary = draft.info.updateUrl.orEmpty(),
                    enabled = false,
                    onClick = null,
                )
            }
        }
    }
    row("categories", SubscriptionEditorField.CATEGORIES, visible = selectedTab == RuleEditorTab.Category.ordinal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_tab_category),
            action = "",
            onAction = null,
        ) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                AppFormFieldError(errors[SubscriptionEditorField.CATEGORIES])
                SubscriptionEditorWarning(warnings[SubscriptionEditorField.CATEGORIES])
                if (ready.categories.isEmpty()) {
                    AppText(
                        text = stringResource(RuleRes.string.rule_editor_category_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                } else {
                    ready.categories.forEach { category ->
                        RuleEditorEntryCard(
                            title = category.name,
                            summary = stringResource(
                                RuleRes.string.rule_editor_category_scope,
                                category.groupCount,
                                category.appCount,
                            ),
                            onClick = {
                                RuleEditorCategorySheet.show(
                                    target = RuleEditorCategoryTarget(
                                        originalKey = category.key,
                                        name = category.name,
                                        keyText = category.key.toString(),
                                    ),
                                    onConfirm = { name, keyText ->
                                        onUpdateCategory(category.key, name, keyText)
                                    },
                                )
                            },
                            enabled = editable,
                            actions = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_category_delete),
                                    enabled = editable,
                                    onClick = {
                                        AppDialogState.confirm(
                                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_category_delete),
                                            summary = AppDialogState.resolveString(RuleRes.string.rule_editor_category_delete_text),
                                            confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                                            cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                                            onConfirm = { onDeleteCategory(category.key) },
                                        )
                                    },
                                )
                            },
                        )
                    }
                }
                RuleEditorAddButton(
                    textResId = RuleRes.string.rule_editor_category_add,
                    enabled = editable,
                    onClick = {
                        RuleEditorCategorySheet.show(
                            target = RuleEditorCategoryTarget(originalKey = null, name = "", keyText = ""),
                            onConfirm = { name, keyText -> onAddCategory(name, keyText) },
                        )
                    },
                )
            }
        }
    }
    row("global-groups", SubscriptionEditorField.GLOBAL_GROUPS, visible = selectedTab == RuleEditorTab.Global.ordinal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_tab_global),
            action = "",
            onAction = null,
        ) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                if (ready.globalGroups.isEmpty()) {
                    AppText(
                        text = stringResource(RuleRes.string.rule_editor_global_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                } else {
                    ready.globalGroups.forEach { group ->
                        RuleEditorGroupCard(
                            row = group,
                            enabled = editable,
                            onDelete = { confirmDeleteGroup(group, onDeleteGroup) },
                            onOpen = { onOpenGroup(group) },
                            onDuplicate = {
                                onDuplicateGroup(
                                    group,
                                    AppDialogState.resolveString(RuleRes.string.rule_editor_group_copy_name, group.name),
                                )
                            },
                        )
                    }
                }
                RuleEditorAddButton(
                    textResId = RuleRes.string.rule_editor_group_add_global,
                    enabled = editable,
                    onClick = onAddGlobalGroup,
                )
            }
        }
    }
    row("apps", SubscriptionEditorField.APPS, visible = selectedTab == RuleEditorTab.App.ordinal) {
        AppFormSection(
            title = stringResource(RuleRes.string.rule_editor_tab_app),
            action = "",
            onAction = null,
        ) {
            val usedAppIds = remember(ready.apps) { ready.apps.map { it.appId }.toSet() }
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                if (ready.apps.isEmpty()) {
                    AppText(
                        text = stringResource(RuleRes.string.rule_editor_app_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                } else {
                    ready.apps.forEach { app ->
                        RuleEditorEntryCard(
                            title = app.appName ?: app.appId,
                            summary = if (app.appName != null) {
                                app.appId
                            } else {
                                stringResource(RuleRes.string.rule_editor_app_groups_count, app.groups.size)
                            },
                            onClick = { onOpenApp(app.appId) },
                            leadingIcon = {
                                AppIcon(
                                    name = app.appName ?: app.appId,
                                    icon = rememberAppIconByPackage(app.appId),
                                )
                            },
                            enabled = editable,
                            actions = {
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_app_rename),
                                    enabled = editable,
                                    onClick = {
                                        AppDialogState.input(
                                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_rename),
                                            label = AppDialogState.resolveString(RuleRes.string.rule_editor_app_name_hint),
                                            initialValue = app.appName.orEmpty(),
                                            onConfirm = { text -> onRenameApp(app, text) },
                                        )
                                    },
                                )
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_editor_app_delete),
                                    enabled = editable,
                                    onClick = {
                                        AppDialogState.confirm(
                                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_delete),
                                            summary = AppDialogState.resolveString(RuleRes.string.rule_editor_app_delete_text) +
                                                "\n" + (app.appName ?: app.appId),
                                            confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                                            cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                                            onConfirm = { onDeleteApp(app.appId) },
                                        )
                                    },
                                )
                            },
                        )
                    }
                }
                RuleEditorAddButton(
                    textResId = RuleRes.string.rule_editor_app_add,
                    enabled = editable,
                    onClick = {
                        RuleEditorAppPickerSheet.show(
                            installed = ready.installedApps,
                            usedAppIds = usedAppIds,
                            onPick = { appId ->
                                onUpsertApp(
                                    null,
                                    appId,
                                    ready.installedApps.firstOrNull { it.appId == appId }?.name,
                                )
                            },
                            onManualInput = {
                                AppDialogState.input(
                                    title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_pick),
                                    label = AppDialogState.resolveString(RuleRes.string.rule_editor_app_id_hint),
                                    onConfirm = { text ->
                                        val appId = text.trim()
                                        when {
                                            appId.isEmpty() -> Unit
                                            !appId.isValidAppId() -> AppSnackbar.show(RuleRes.string.rule_editor_app_id_invalid)
                                            else -> onUpsertApp(null, appId, null)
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

/** 确认删除规则组。 */
private fun confirmDeleteGroup(row: RuleEditorGroupRow, onDeleteGroup: (RuleEditorGroupRow) -> Unit) {
    AppDialogState.confirm(
        title = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete),
        summary = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete_text) + "\n" + row.name,
        confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
        cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
        onConfirm = { onDeleteGroup(row) },
    )
}

/** 订阅字段提醒文案。 */
@Composable
private fun SubscriptionEditorWarning(message: String?) {
    if (!message.isNullOrBlank()) {
        AppText(
            text = message,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
}

/** 订阅编辑页浅色预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenPreview(
    @PreviewParameter(RuleEditorPreviewStateProvider::class) state: RuleEditorPreviewState,
) {
    AppTheme {
        RuleEditorScreen(
            uiState = state.uiState,
            draft = state.draft,
        )
    }
}

/** 订阅编辑页深色预览。 */
@ScreenPreviewDark
@Composable
private fun RuleEditorScreenPreviewDark(
    @PreviewParameter(RuleEditorPreviewStateProvider::class) state: RuleEditorPreviewState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorScreen(
            uiState = state.uiState,
            draft = state.draft,
        )
    }
}
