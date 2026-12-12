package com.joker.defthand.feature.rule.impl.editor.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.util.isValidAppId
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.feature.rule.impl.component.RuleSubsTabbedScaffold
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAddButton
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorBlockingBar
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorAppPickerSheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCategorySheet
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorCategoryTarget
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorGroupCard
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorEntryCard
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorInfoFields
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorInfoReadOnlyFields
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorScaleCard
import com.joker.defthand.feature.rule.impl.editor.component.resolveText
import com.joker.defthand.feature.rule.impl.preview.RuleEditorPreviewStateProvider
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAuthoringUiState
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorUiState
import com.joker.defthand.feature.rule.impl.editor.viewmodel.RuleEditorViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.rule.impl.editor.component.RuleAiChatSheet
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes


/** 编辑模式标签顺序：订阅信息、规则类别、全局规则组、应用规则组。 */
private val EditorTabTitles = listOf(
    RuleRes.string.rule_editor_tab_info,
    RuleRes.string.rule_editor_tab_category,
    RuleRes.string.rule_editor_tab_global,
    RuleRes.string.rule_editor_tab_app,
)

/** 规则类别标签页下标。 */
private const val TAB_CATEGORY = 1

/** 全局规则组标签页下标。 */
private const val TAB_GLOBAL = 2

/** 吸底操作栏最多展示的阻断问题条数，避免提示撑满屏幕。 */
private const val MAX_BLOCKING_MESSAGES = 2

/**
 * 规则编辑模式主页路由入口
 *
 * 编辑模式与订阅详情完全分离：详情页负责查看与启用，本页负责改写订阅正文。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleEditorRoute(
    navKey: RuleRoutes.RuleEditor,
    viewModel: RuleEditorViewModel = hiltViewModel<
        RuleEditorViewModel,
        RuleEditorViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 编辑会话状态：草稿、校验、脏标记、规则组列表与远程订阅标记。
    // 页面状态：订阅草稿、校验结果与列表数据
    val uiState by viewModel.uiState.collectAsState()
    // AI 写规则对话状态：直接交给弹层收集，保证流式追加时实时刷新
    val aiAuthoring = viewModel.aiAuthoring
    RuleEditorScreen(
        uiState = uiState,
        onFieldChange = viewModel::onFieldChange,
        onAddCategory = viewModel::onAddCategory,
        onUpdateCategory = viewModel::onUpdateCategory,
        onDeleteCategory = viewModel::onDeleteCategory,
        onDeleteGroup = viewModel::onDeleteGroup,
        onOpenGroup = viewModel::onOpenGroup,
        onAddGlobalGroup = viewModel::onAddGlobalGroup,
        onUpsertApp = viewModel::onUpsertApp,
        onDuplicateGroup = viewModel::onDuplicateGroup,
        onOpenApp = viewModel::onOpenApp,
        onDeleteApp = viewModel::onDeleteApp,
        // AI 写规则状态：右上角入口生成的选择器候选与提示
        aiAuthoring = aiAuthoring,
        onAiInputChange = viewModel::onAiInputChange,
        onAiSend = viewModel::onAiSend,
        onCaptureAiSnapshot = viewModel::onCaptureAiSnapshot,
        onApplyAiSelector = viewModel::onApplyAiSelector,
        onDismissAi = viewModel::onDismissAi,
        onRemoteNoticeShown = viewModel::onRemoteNoticeShown,
    )

    // 离开页面时冲刷尚未落盘的改动：编辑模式所有改动都是实时的，返回不应丢内容
    DisposableEffect(Unit) {
        onDispose { viewModel.flushPendingChanges() }
    }
}

/**
 * 规则编辑模式主页骨架
 *
 * @param uiState 页面状态
 * @param onFieldChange 订阅信息字段变更回调
 * @param onAddCategory 新增类别回调
 * @param onUpdateCategory 更新类别回调
 * @param onDeleteCategory 删除类别回调
 * @param onDeleteGroup 删除规则组回调
 * @param onOpenGroup 进入规则组编辑回调
 * @param onAddGlobalGroup 新建全局规则组回调
 * @param onOpenApp 进入应用编辑回调
 * @param onUpsertApp 新增或修改应用回调，供应用选择弹层与改名写回
 * @param onDeleteApp 删除应用回调
 * @param onDuplicateGroup 复制规则组回调
 * @param onRemoteNoticeShown 远程订阅提示已展示回调
 * @author Joker.X
 */
@Composable
fun RuleEditorScreen(
    uiState: RuleEditorUiState = RuleEditorUiState(),
    onFieldChange: (SubscriptionInfoField, String) -> Unit = { _, _ -> },
    onAddCategory: (String, String) -> Unit = { _, _ -> },
    onUpdateCategory: (Int, String, String) -> Unit = { _, _, _ -> },
    onDeleteCategory: (Int) -> Unit = {},
    onDeleteGroup: (RuleEditorGroupRow) -> Unit = {},
    onOpenGroup: (RuleEditorGroupRow) -> Unit = {},
    onAddGlobalGroup: () -> Unit = {},
    onOpenApp: (String) -> Unit = {},
    onUpsertApp: (String?, String, String?) -> Unit = { _, _, _ -> },
    onDeleteApp: (String) -> Unit = {},
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit = { _, _ -> },
    aiAuthoring: StateFlow<RuleEditorAuthoringUiState> = MutableStateFlow(RuleEditorAuthoringUiState()),
    onAiInputChange: (String) -> Unit = {},
    onAiSend: (String) -> Unit = {},
    onCaptureAiSnapshot: () -> Unit = {},
    onApplyAiSelector: (String) -> Unit = {},
    onDismissAi: () -> Unit = {},
    onRemoteNoticeShown: () -> Unit = {},
) {
    // 订阅内已占用的包名，用于在应用选择器中标记「已在订阅中」。
    val usedAppIds = remember(uiState.apps) { uiState.apps.map { it.appId }.toSet() }

    // 远程订阅的改动可能被后续更新覆盖，进入页面时提示一次。
    LaunchedEffect(uiState.isRemote, uiState.remoteNoticeShown, uiState.loaded) {
        if (uiState.loaded && uiState.isRemote && !uiState.remoteNoticeShown) {
            AppSnackbar.show(RuleRes.string.rule_editor_remote_notice)
            onRemoteNoticeShown()
        }
    }

    // 阻断保存的问题文案：顶栏保存图标承载不了原因，统一交给底部提示栏
    val blockingMessages = uiState.validation.issues
        .filter { it.isBlocking }
        .take(MAX_BLOCKING_MESSAGES)
        .map { it.resolveText() }

    RuleSubsTabbedScaffold(
        title = stringResource(
            if (uiState.isNew) RuleRes.string.rule_editor_title_new else RuleRes.string.rule_editor_title,
        ),
        subtitle = uiState.draft.name,
        tabTitleResIds = EditorTabTitles,
        // 右上角 AI 入口：用一句话让 AI 在最近快照里找目标并写规则（三个编辑页位置一致）
        topBarActions = {
// 暂时屏蔽 AI 写规则入口（生成链路待完善，定稿后取消注释即可恢复）
//             // AI 入口暂由开关隐藏：生成链路还在打磨，定稿后改 RuleEditorAiEntry.ENABLED 即可恢复
//             if (RuleEditorAiEntry.ENABLED) {
//                 IconButton(
//                     onClick = {
//                         // 对话式弹层：能连续追问、能看候选卡片，单个输入框装不下这种用法
//                         RuleAiChatSheet.show(
//                             state = aiAuthoring,
//                             onInputChange = onAiInputChange,
//                             onSend = onAiSend,
//                             onCapture = onCaptureAiSnapshot,
//                             onApply = onApplyAiSelector,
//                             onDismiss = onDismissAi,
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
        // 保存固定在顶栏最右侧；底部只在存在阻断问题时展示原因
        bottomBar = {
            RuleEditorBlockingBar(blockingMessages = blockingMessages)
        },
    ) { index, contentPadding ->
        when (index) {
            0 -> RuleEditorInfoContent(
                contentPadding = contentPadding,
                uiState = uiState,
                onFieldChange = onFieldChange,
            )

            TAB_CATEGORY -> RuleEditorCategoryContent(
                contentPadding = contentPadding,
                uiState = uiState,
                onCreateCategory = {
                    RuleEditorCategorySheet.show(
                        target = RuleEditorCategoryTarget(null, "", ""),
                        onConfirm = onAddCategory,
                    )
                },
                onEditCategory = { row ->
                    RuleEditorCategorySheet.show(
                        target = RuleEditorCategoryTarget(row.key, row.name, row.key.toString()),
                        onConfirm = { name, keyText -> onUpdateCategory(row.key, name, keyText) },
                    )
                },
                onDeleteCategory = onDeleteCategory,
            )

            TAB_GLOBAL -> RuleEditorGroupList(
                contentPadding = contentPadding,
                addTextResId = RuleRes.string.rule_editor_group_add_global,
                emptyResId = RuleRes.string.rule_editor_global_empty,
                groups = uiState.globalGroups,
                onAdd = onAddGlobalGroup,
                onOpenGroup = onOpenGroup,
                onDeleteGroup = onDeleteGroup,
            )

            else -> RuleEditorAppContent(
                contentPadding = contentPadding,
                uiState = uiState,
                onOpenApp = { app -> onOpenApp(app.appId) },
                onRenameApp = { app, name -> onUpsertApp(app.appId, app.appId, name.trim().ifEmpty { null }) },
                onDeleteApp = { app -> onDeleteApp(app.appId) },
                onOpenAppPicker = {
                    RuleEditorAppPickerSheet.show(
                        installed = uiState.installedApps,
                        usedAppIds = usedAppIds,
                        onPick = { appId ->
                            // 从系统应用列表选中的应用名一并带入，用户不必再手填
                            val name = uiState.installedApps.firstOrNull { it.appId == appId }?.name
                            onUpsertApp(null, appId, name)
                        },
                        onManualInput = {
                            AppDialogState.input(
                                title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_pick),
                                label = AppDialogState.resolveString(RuleRes.string.rule_editor_app_id_hint),
                                onConfirm = { text ->
                                    val appId = text.trim()
                                    when {
                                        appId.isEmpty() -> Unit
                                        // 包名格式与 Android 构建要求一致，非法包名写进订阅不会被规则引擎识别
                                        !appId.isValidAppId() ->
                                            AppSnackbar.show(RuleRes.string.rule_editor_app_id_invalid)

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

/**
 * 订阅信息标签页
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onFieldChange 字段变更回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorInfoContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorUiState,
    onFieldChange: (SubscriptionInfoField, String) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "editor-info-scale") {
            RuleEditorScaleCard(
                categoryCount = uiState.draft.categories.size,
                appCount = uiState.apps.size,
                groupCount = uiState.groupCount,
                ruleCount = uiState.ruleCount,
            )
        }
        item(key = "editor-info-heading") {
            SectionHeading(titleResId = RuleRes.string.rule_editor_info_heading, topSpacing = 0.dp)
        }
        item(key = "editor-info-fields") {
            RuleEditorInfoFields(
                draft = uiState.draft,
                onFieldClick = { field, value ->
                    // 点击回调不在组合上下文中，标题与提示通过全局对话框宿主解析资源。
                    AppDialogState.input(
                        title = AppDialogState.resolveString(field.titleResId),
                        label = field.hintResId?.let { AppDialogState.resolveString(it) }.orEmpty(),
                        initialValue = value,
                        keyboardType = if (field.numeric) KeyboardType.Number else KeyboardType.Text,
                        onConfirm = { text -> onFieldChange(field, text) },
                    )
                },
            )
        }
        item(key = "editor-info-readonly") {
            RuleEditorInfoReadOnlyFields(draft = uiState.draft)
        }
    }
}

/**
 * 规则类别标签页
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onCreateCategory 新增类别回调
 * @param onEditCategory 编辑类别回调
 * @param onDeleteCategory 删除类别回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorCategoryContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorUiState,
    onCreateCategory: () -> Unit,
    onEditCategory: (RuleEditorCategoryRow) -> Unit,
    onDeleteCategory: (Int) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (uiState.categories.isEmpty()) {
            item(key = "editor-category-empty") {
                AppColumn {
                    AppText(
                        text = stringResource(RuleRes.string.rule_editor_category_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        } else {
            items(
                count = uiState.categories.size,
                key = { index -> "editor-category-${uiState.categories[index].key}-$index" },
            ) { index ->
                val row = uiState.categories[index]
                RuleEditorCategoryCard(
                    row = row,
                    onEdit = { onEditCategory(row) },
                    onDelete = {
                        // 删除类别会同时影响归类结果，先确认再执行。
                        AppDialogState.confirm(
                            title = AppDialogState.resolveString(RuleRes.string.rule_editor_category_delete),
                            summary = AppDialogState.resolveString(RuleRes.string.rule_editor_category_delete_text),
                            confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                            cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                            onConfirm = { onDeleteCategory(row.key) },
                        )
                    },
                )
            }
        }
        // 新增入口放在列表末尾，配主题色，作为列表页的主要动作
        item(key = "editor-category-add") {
            RuleEditorAddButton(
                textResId = RuleRes.string.rule_editor_category_add,
                onClick = onCreateCategory,
            )
        }
    }
}

/**
 * 规则类别条目。
 *
 * 行点击进入编辑弹层；启用与关闭属于运行期状态，统一在订阅详情页操作，编辑模式只负责类别内容。
 *
 * @param row 类别条目
 * @param onEdit 编辑回调
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorCategoryCard(
    row: RuleEditorCategoryRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    RuleEditorEntryCard(
        title = row.name,
        summary = stringResource(RuleRes.string.rule_editor_category_scope, row.groupCount, row.appCount),
        onClick = onEdit,
        actions = {
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(RuleRes.string.rule_editor_category_delete),
                onClick = onDelete,
            )
        },
    )
}

/**
 * 应用规则标签页。
 *
 * 应用是规则组的上一层容器，因此这里只列出应用本身，进入应用页再管理它的规则组，
 * 与订阅正文 `apps[].groups[]` 的结构一致，也与订阅详情页的应用列表行为一致。
 *
 * 每个应用独立成一个列表条目：应用数量可达数百，同一张卡片内堆叠全部条目会让页面一次性组合所有行而卡住。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onOpenApp 进入应用编辑回调
 * @param onRenameApp 修改应用名称回调
 * @param onDeleteApp 删除应用回调
 * @param onOpenAppPicker 打开应用选择弹层回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorAppContent(
    contentPadding: PaddingValues,
    uiState: RuleEditorUiState,
    onOpenApp: (RuleEditorAppRow) -> Unit,
    onRenameApp: (RuleEditorAppRow, String) -> Unit,
    onDeleteApp: (RuleEditorAppRow) -> Unit,
    onOpenAppPicker: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (uiState.apps.isEmpty()) {
            item(key = "editor-app-empty") {
                AppColumn {
                    AppText(
                        text = stringResource(RuleRes.string.rule_editor_app_empty),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        } else {
            items(
                count = uiState.apps.size,
                key = { index -> "editor-app-${uiState.apps[index].appId}" },
            ) { index ->
                val app = uiState.apps[index]
                RuleEditorEntryCard(
                    title = app.appName ?: app.appId,
                    // 有应用名时副标题补包名；没有应用名时标题已经是包名，副标题改为规则组数量，避免重复
                    summary = if (app.appName != null) {
                        app.appId
                    } else {
                        stringResource(RuleRes.string.rule_editor_app_groups_count, app.groups.size)
                    },
                    leadingIcon = {
                        AppIcon(
                            name = app.appName ?: app.appId,
                            icon = rememberAppIconByPackage(app.appId),
                        )
                    },
                    onClick = { onOpenApp(app) },
                    actions = {
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                            contentDescription = stringResource(RuleRes.string.rule_editor_app_rename),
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
                            onClick = {
                                AppDialogState.confirm(
                                    title = AppDialogState.resolveString(RuleRes.string.rule_editor_app_delete),
                                    summary = AppDialogState.resolveString(RuleRes.string.rule_editor_app_delete_text) +
                                        "\n\n" + (app.appName ?: app.appId),
                                    confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
                                    cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                                    onConfirm = { onDeleteApp(app) },
                                )
                            },
                        )
                    },
                )
            }
        }
        // 新增入口放在列表末尾，配主题色，作为列表页的主要动作
        item(key = "editor-app-add") {
            RuleEditorAddButton(
                textResId = RuleRes.string.rule_editor_app_add,
                onClick = onOpenAppPicker,
            )
        }
    }
}

/**
 * 规则组列表区块
 *
 * @param contentPadding 页面安全区边距
 * @param addTextResId 末尾新增按钮文案资源 ID
 * @param emptyResId 空态文案资源 ID
 * @param groups 规则组列表
 * @param onAdd 新建回调
 * @param onOpenGroup 进入规则组编辑回调
 * @param onDeleteGroup 删除规则组回调
 * @param onDuplicateGroup 复制规则组回调
 * @author Joker.X
 */
@Composable
private fun RuleEditorGroupList(
    contentPadding: PaddingValues,
    addTextResId: Int,
    emptyResId: Int,
    groups: List<RuleEditorGroupRow>,
    onAdd: () -> Unit,
    onOpenGroup: (RuleEditorGroupRow) -> Unit,
    onDeleteGroup: (RuleEditorGroupRow) -> Unit,
    onDuplicateGroup: (RuleEditorGroupRow, String?) -> Unit = { _, _ -> },
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (groups.isEmpty()) {
            item(key = "editor-group-empty-$addTextResId") {
                AppColumn {
                    AppText(
                        text = stringResource(emptyResId),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
        } else {
            items(
                count = groups.size,
                key = { index ->
                    val row = groups[index]
                    "editor-group-${row.scope}-${row.appId}-${row.groupKey}"
                },
            ) { index ->
                val row = groups[index]
                RuleEditorGroupCard(
                    row = row,
                    onDelete = { confirmDeleteGroup(row, onDeleteGroup) },
                    onOpen = { onOpenGroup(row) },
                    onDuplicate = {
                        onDuplicateGroup(
                            row,
                            AppDialogState.resolveString(RuleRes.string.rule_editor_group_copy_name, row.name),
                        )
                    },
                )
            }
        }
        // 新增入口放在列表末尾，配主题色，作为列表页的主要动作
        item(key = "editor-group-add-$addTextResId") {
            RuleEditorAddButton(
                textResId = addTextResId,
                onClick = onAdd,
            )
        }
    }
}

/**
 * 弹出删除规则组确认
 *
 * @param row 目标规则组
 * @param onDeleteGroup 删除回调
 * @author Joker.X
 */
private fun confirmDeleteGroup(
    row: RuleEditorGroupRow,
    onDeleteGroup: (RuleEditorGroupRow) -> Unit,
) {
    AppDialogState.confirm(
        title = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete),
        summary = AppDialogState.resolveString(RuleRes.string.rule_editor_group_delete_text) + "\n\n" + row.name,
        confirmText = AppDialogState.resolveString(RuleRes.string.rule_editor_delete),
        cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
        onConfirm = { onDeleteGroup(row) },
    )
}

/**
 * 规则编辑模式主页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleEditorPreview(
    // 预览数据覆盖完整订阅与新建订阅两种形态。
    @PreviewParameter(RuleEditorPreviewStateProvider::class) state: RuleEditorUiState,
) {
    AppTheme {
        RuleEditorScreen(uiState = state)
    }
}

/**
 * 规则编辑模式主页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleEditorPreviewDark(
    // 预览数据覆盖完整订阅与新建订阅两种形态。
    @PreviewParameter(RuleEditorPreviewStateProvider::class) state: RuleEditorUiState,
) {
    AppTheme(darkTheme = true) {
        RuleEditorScreen(uiState = state)
    }
}
