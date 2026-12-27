package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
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
import com.joker.defthand.feature.rule.impl.editor.domain.RuleEditorTab
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorDraft
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorField
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorFocusTarget
import com.joker.defthand.feature.rule.impl.editor.domain.SubscriptionEditorLayout
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorViewModel
import com.joker.defthand.feature.rule.impl.preview.RuleEditorPreviewState
import com.joker.defthand.feature.rule.impl.preview.RuleEditorPreviewStateProvider
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 编辑模式标签顺序：订阅信息、规则类别、全局规则组、应用规则组。 */
private val EditorTabTitles = listOf(
    RuleRes.string.rule_editor_tab_info,
    RuleRes.string.rule_editor_tab_category,
    RuleRes.string.rule_editor_tab_global,
    RuleRes.string.rule_editor_tab_app,
)

/** 标签页数量，与 [EditorTabTitles] 一致。 */
private const val EDITOR_TAB_COUNT = 4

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
    // 全局规则组列表：仅在全局规则组变化时重建
    val globalGroups by viewModel.globalGroups.collectAsState()
    // 应用列表：仅在应用或本机应用信息变化时重建
    val apps by viewModel.apps.collectAsState()
    // 类别列表：仅在类别或应用规则组变化时重建
    val categories by viewModel.categories.collectAsState()
    // 本机已安装应用列表：用于应用选择弹层
    val installedApps by viewModel.installedApps.collectAsState()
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
        globalGroups = globalGroups,
        apps = apps,
        categories = categories,
        installedApps = installedApps,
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
 * 四个标签页通过水平分页容器切换并保持各自滚动位置，共用同一份草稿；标签切换只改变展示范围，不触发保存。
 * 保存、重置与返回确认由 [AppFormScaffold] 统一处理。
 *
 * @param uiState 页面阶段状态
 * @param draft 当前订阅草稿
 * @param errors 字段级阻断错误
 * @param warnings 字段级提醒信息
 * @param initialTab 初始展示的标签页
 * @param globalGroups 全局规则组列表
 * @param apps 应用列表
 * @param categories 类别列表
 * @param installedApps 本机已安装应用列表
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
    initialTab: RuleEditorTab = RuleEditorTab.Info,
    globalGroups: List<RuleEditorGroupRow> = emptyList(),
    apps: List<RuleEditorAppRow> = emptyList(),
    categories: List<RuleEditorCategoryRow> = emptyList(),
    installedApps: List<InstalledAppRow> = emptyList(),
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
            val pagerState = rememberPagerState(
                initialPage = initialTab.ordinal,
                pageCount = { EDITOR_TAB_COUNT },
            )
            // 每个标签页独立的列表滚动状态，切换标签不丢失各自位置
            val tabListStates = remember { List(EDITOR_TAB_COUNT) { LazyListState() } }
            val scope = rememberCoroutineScope()
            var pendingFocus by remember { mutableStateOf<SubscriptionEditorFocusTarget?>(null) }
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
                val field = focusField ?: return@LaunchedEffect
                pendingFocus = SubscriptionEditorLayout.focusTarget(field)
                onFocusFieldConsumed()
            }
            // 先切换到目标标签页，再滚动到该页目标条目；MiuixPageLazyColumn 在正文前插入一个边缘占位
            LaunchedEffect(pendingFocus) {
                val target = pendingFocus ?: return@LaunchedEffect
                val page = target.tab.ordinal
                pagerState.scrollToPage(page)
                tabListStates[page].scrollToItem(target.itemIndex + 1)
                pendingFocus = null
            }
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
                        pendingFocus = SubscriptionEditorLayout.focusTarget(field)
                    }
                    null
                },
                onResetRequest = onResetRequest,
                onConfirmDiscard = onConfirmDiscard,
                onConfirmReset = onConfirmReset,
                onDismissConfirmation = onDismissConfirmation,
                actionRunning = actionRunning,
                actions = {
                    // AI 写规则入口：生成链路尚未完善，保持屏蔽
                },
                topBarBottomContent = {
                    AppSegmentButton(
                        items = EditorTabTitles.map { stringResource(it) },
                        selectedIndex = pagerState.currentPage,
                        onSelectedIndexChange = { index ->
                            if (editable) {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                        },
                        enabled = editable,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpaceHorizontalMedium)
                            .padding(bottom = SpaceVerticalSmall),
                    )
                },
                body = { padding ->
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = editable,
                    ) { page ->
                        when (page) {
                            RuleEditorTab.Info.ordinal -> SubscriptionInfoPage(
                                listState = tabListStates[page],
                                contentPadding = padding,
                                draft = draft,
                                appCount = apps.size,
                                groupCount = uiState.groupCount,
                                ruleCount = uiState.ruleCount,
                                errors = errors,
                                warnings = warnings,
                                editable = editable,
                                onNameChange = onNameChange,
                                onVersionChange = onVersionChange,
                            )

                            RuleEditorTab.Category.ordinal -> SubscriptionCategoryPage(
                                listState = tabListStates[page],
                                contentPadding = padding,
                                categories = categories,
                                error = errors[SubscriptionEditorField.CATEGORIES],
                                warning = warnings[SubscriptionEditorField.CATEGORIES],
                                editable = editable,
                                onAddCategory = onAddCategory,
                                onUpdateCategory = onUpdateCategory,
                                onDeleteCategory = onDeleteCategory,
                            )

                            RuleEditorTab.Global.ordinal -> SubscriptionGlobalPage(
                                listState = tabListStates[page],
                                contentPadding = padding,
                                globalGroups = globalGroups,
                                error = errors[SubscriptionEditorField.GLOBAL_GROUPS],
                                warning = warnings[SubscriptionEditorField.GLOBAL_GROUPS],
                                editable = editable,
                                onAddGlobalGroup = onAddGlobalGroup,
                                onOpenGroup = onOpenGroup,
                                onDeleteGroup = onDeleteGroup,
                                onDuplicateGroup = onDuplicateGroup,
                            )

                            else -> SubscriptionAppPage(
                                listState = tabListStates[page],
                                contentPadding = padding,
                                apps = apps,
                                installedApps = installedApps,
                                error = errors[SubscriptionEditorField.APPS],
                                warning = warnings[SubscriptionEditorField.APPS],
                                editable = editable,
                                onOpenApp = onOpenApp,
                                onUpsertApp = onUpsertApp,
                                onRenameApp = onRenameApp,
                                onDeleteApp = onDeleteApp,
                            )
                        }
                    }
                },
            )
        }
    }
}

/** 订阅信息标签页，展示规模统计、可编辑基础字段与只读信息。 */
@Composable
private fun SubscriptionInfoPage(
    listState: LazyListState,
    contentPadding: PaddingValues,
    draft: SubscriptionEditorDraft,
    appCount: Int,
    groupCount: Int,
    ruleCount: Int,
    errors: Map<SubscriptionEditorField, String>,
    warnings: Map<SubscriptionEditorField, String>,
    editable: Boolean,
    onNameChange: (String) -> Unit,
    onVersionChange: (String) -> Unit,
) {
    val nameWarning = warnings[SubscriptionEditorField.NAME]?.takeIf { it.isNotBlank() }
    val versionWarning = warnings[SubscriptionEditorField.VERSION]?.takeIf { it.isNotBlank() }
    MiuixPageLazyColumn(state = listState, contentPadding = contentPadding) {
        item(key = SubscriptionEditorLayout.INFO_SCALE_KEY) {
            RuleEditorScaleCard(
                categoryCount = draft.info.categories.size,
                appCount = appCount,
                groupCount = groupCount,
                ruleCount = ruleCount,
            )
        }
        item(key = SubscriptionEditorLayout.INFO_NAME_KEY) {
            AppFormSection(
                title = stringResource(RuleRes.string.rule_editor_info_heading),
                action = "",
                onAction = null,
            ) {
                AppInputView(
                    value = draft.info.name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(SubscriptionInfoField.NAME.titleResId),
                    label = SubscriptionInfoField.NAME.hintResId?.let { stringResource(it) }.orEmpty(),
                    errorMessage = errors[SubscriptionEditorField.NAME].orEmpty(),
                    enabled = editable,
                    showClearButton = true,
                    trailingIcon = if (nameWarning != null) {
                        { AppInfoTooltip(text = nameWarning, showArrow = false) }
                    } else {
                        null
                    },
                )
            }
        }
        item(key = SubscriptionEditorLayout.INFO_VERSION_KEY) {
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
                trailingIcon = if (versionWarning != null) {
                    { AppInfoTooltip(text = versionWarning, showArrow = false) }
                } else {
                    null
                },
            )
        }
        item(key = SubscriptionEditorLayout.INFO_READONLY_KEY) {
            AppFormGroup {
                item("info-id") {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_editor_info_id),
                        summary = draft.info.id?.toString() ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    )
                }
                item("info-author") {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_editor_info_author),
                        summary = draft.info.author?.takeIf { it.isNotBlank() }
                            ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    )
                }
                animatedFormItem(
                    key = "info-update-url",
                    expanded = !draft.info.updateUrl.isNullOrBlank(),
                ) {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_editor_info_update_url),
                        summary = draft.info.updateUrl.orEmpty(),
                    )
                }
            }
        }
    }
}

/** 规则类别标签页，每个类别卡片作为独立懒加载条目。 */
@Composable
private fun SubscriptionCategoryPage(
    listState: LazyListState,
    contentPadding: PaddingValues,
    categories: List<RuleEditorCategoryRow>,
    error: String?,
    warning: String?,
    editable: Boolean,
    onAddCategory: (String, String) -> Unit,
    onUpdateCategory: (Int, String, String) -> Unit,
    onDeleteCategory: (Int) -> Unit,
) {
    val title = stringResource(RuleRes.string.rule_editor_tab_category)
    MiuixPageLazyColumn(state = listState, contentPadding = contentPadding) {
        if (!error.isNullOrBlank()) {
            animatedPageItem(key = SubscriptionEditorLayout.CATEGORY_FEEDBACK_KEY) {
                AppFormFieldError(error)
            }
        }
        if (categories.isEmpty()) {
            animatedPageItem(key = SubscriptionEditorLayout.CATEGORY_EMPTY_KEY) {
                AppColumn {
                    SubscriptionListHeading(title = title, warning = warning)
                    EmptyData(
                        message = RuleRes.string.rule_editor_category_empty,
                        subtitle = null,
                    )
                }
            }
        } else {
            categories.forEachIndexed { index, category ->
                val card: @Composable () -> Unit = {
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
                animatedPageItem(key = SubscriptionEditorLayout.categoryKey(index, category.key)) {
                    if (index == 0) {
                        AppColumn {
                            SubscriptionListHeading(title = title, warning = warning)
                            card()
                        }
                    } else {
                        card()
                    }
                }
            }
        }
        animatedPageItem(key = SubscriptionEditorLayout.CATEGORY_ADD_KEY) {
            // 新增是列表主要动作：底部整宽主题色按钮
            RuleEditorAddButton(
                textResId = RuleRes.string.rule_editor_category_add,
                enabled = editable,
                onClick = {
                    RuleEditorCategorySheet.show(
                        target = RuleEditorCategoryTarget(
                            originalKey = null,
                            name = "",
                            keyText = ((categories.maxOfOrNull { it.key } ?: -1) + 1).toString(),
                        ),
                        onConfirm = { name, keyText -> onAddCategory(name, keyText) },
                    )
                },
            )
        }
    }
}

/** 全局规则组标签页，每个规则组卡片作为独立懒加载条目。 */
@Composable
private fun SubscriptionGlobalPage(
    listState: LazyListState,
    contentPadding: PaddingValues,
    globalGroups: List<RuleEditorGroupRow>,
    error: String?,
    warning: String?,
    editable: Boolean,
    onAddGlobalGroup: () -> Unit,
    onOpenGroup: (RuleEditorGroupRow) -> Unit,
    onDeleteGroup: (RuleEditorGroupRow) -> Unit,
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit,
) {
    val title = stringResource(RuleRes.string.rule_editor_tab_global)
    MiuixPageLazyColumn(state = listState, contentPadding = contentPadding) {
        if (!error.isNullOrBlank()) {
            animatedPageItem(key = SubscriptionEditorLayout.GLOBAL_LIST_KEY) {
                AppFormFieldError(error)
            }
        }
        if (globalGroups.isEmpty()) {
            animatedPageItem(key = SubscriptionEditorLayout.GLOBAL_EMPTY_KEY) {
                AppColumn {
                    SubscriptionListHeading(title = title, warning = warning)
                    EmptyData(
                        message = RuleRes.string.rule_editor_global_empty,
                        subtitle = null,
                    )
                }
            }
        } else {
            globalGroups.forEachIndexed { index, group ->
                val card: @Composable () -> Unit = {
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
                animatedPageItem(
                    key = SubscriptionEditorLayout.groupKey(index, group.scope.name, group.appId, group.groupKey),
                ) {
                    if (index == 0) {
                        AppColumn {
                            SubscriptionListHeading(title = title, warning = warning)
                            card()
                        }
                    } else {
                        card()
                    }
                }
            }
        }
        animatedPageItem(key = SubscriptionEditorLayout.GLOBAL_ADD_KEY) {
            // 新增是列表主要动作：底部整宽主题色按钮
            RuleEditorAddButton(
                textResId = RuleRes.string.rule_editor_group_add_global,
                enabled = editable,
                onClick = onAddGlobalGroup,
            )
        }
    }
}

/** 应用规则标签页，每个应用卡片作为独立懒加载条目，应用图标仅在条目可见时加载。 */
@Composable
private fun SubscriptionAppPage(
    listState: LazyListState,
    contentPadding: PaddingValues,
    apps: List<RuleEditorAppRow>,
    installedApps: List<InstalledAppRow>,
    error: String?,
    warning: String?,
    editable: Boolean,
    onOpenApp: (String) -> Unit,
    onUpsertApp: (String?, String, String?) -> Unit,
    onRenameApp: (RuleEditorAppRow, String) -> Unit,
    onDeleteApp: (String) -> Unit,
) {
    val usedAppIds = remember(apps) { apps.map { it.appId }.toSet() }
    val title = stringResource(RuleRes.string.rule_editor_tab_app)
    MiuixPageLazyColumn(state = listState, contentPadding = contentPadding) {
        if (!error.isNullOrBlank()) {
            animatedPageItem(key = SubscriptionEditorLayout.APP_LIST_KEY) {
                AppFormFieldError(error)
            }
        }
        if (apps.isEmpty()) {
            animatedPageItem(key = SubscriptionEditorLayout.APP_EMPTY_KEY) {
                AppColumn {
                    SubscriptionListHeading(title = title, warning = warning)
                    EmptyData(
                        message = RuleRes.string.rule_editor_app_empty,
                        subtitle = null,
                    )
                }
            }
        } else {
            apps.forEachIndexed { index, app ->
                val card: @Composable () -> Unit = {
                    RuleEditorEntryCard(
                        title = app.appName ?: app.appId,
                        summary = if (app.appName != null) {
                            app.appId
                        } else {
                            stringResource(RuleRes.string.rule_editor_app_groups_count, app.groups.size)
                        },
                        containerTransform = true,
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
                animatedPageItem(key = SubscriptionEditorLayout.appKey(index, app.appId)) {
                    if (index == 0) {
                        AppColumn {
                            SubscriptionListHeading(title = title, warning = warning)
                            card()
                        }
                    } else {
                        card()
                    }
                }
            }
        }
        animatedPageItem(key = SubscriptionEditorLayout.APP_ADD_KEY) {
            // 新增是列表主要动作：底部整宽主题色按钮
            RuleEditorAddButton(
                textResId = RuleRes.string.rule_editor_app_add,
                enabled = editable,
                onClick = {
                    RuleEditorAppPickerSheet.show(
                        installed = installedApps,
                        usedAppIds = usedAppIds,
                        onPick = { appId ->
                            onUpsertApp(
                                null,
                                appId,
                                installedApps.firstOrNull { it.appId == appId }?.name,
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

/**
 * 订阅列表分组标题，提醒文案放入标题右侧信息提示。
 * @param title 分组标题
 * @param warning 字段提醒
 */
@Composable
private fun SubscriptionListHeading(title: String, warning: String?) {
    val warningText = warning?.takeIf { it.isNotBlank() }
    AppPreferenceCategory(
        title = title,
        endWidget = if (warningText != null) {
            { AppInfoTooltip(text = warningText, compact = true) }
        } else {
            null
        },
    )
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
            globalGroups = state.globalGroups,
            apps = state.apps,
            categories = state.categories,
            installedApps = state.installedApps,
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
            globalGroups = state.globalGroups,
            apps = state.apps,
            categories = state.categories,
            installedApps = state.installedApps,
        )
    }
}

/** 订阅编辑页标签页预览，覆盖已有订阅与空订阅两种数据形态。 */
@Composable
private fun RuleEditorScreenTabPreview(
    tab: RuleEditorTab,
    loaded: Boolean,
) {
    val states = RuleEditorPreviewStateProvider().values
    val state = if (loaded) states.first() else states.last()
    AppTheme {
        RuleEditorScreen(
            uiState = state.uiState,
            draft = state.draft,
            globalGroups = state.globalGroups,
            apps = state.apps,
            categories = state.categories,
            installedApps = state.installedApps,
            initialTab = tab,
        )
    }
}

/** 规则类别标签页已有类别预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenCategoryPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.Category, loaded = true)
}

/** 规则类别标签页空态预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenCategoryEmptyPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.Category, loaded = false)
}

/** 全局规则组标签页已有规则组预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenGlobalPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.Global, loaded = true)
}

/** 全局规则组标签页空态预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenGlobalEmptyPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.Global, loaded = false)
}

/** 应用规则组标签页已有应用预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenAppPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.App, loaded = true)
}

/** 应用规则组标签页空态预览。 */
@ScreenPreview
@Composable
private fun RuleEditorScreenAppEmptyPreview() {
    RuleEditorScreenTabPreview(RuleEditorTab.App, loaded = false)
}
