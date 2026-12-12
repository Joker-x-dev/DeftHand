package com.joker.defthand.feature.record.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall as SpaceHorizontalSmallValue
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.ui.component.animation.EnterAnimation
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.fab.ServiceToggleFab
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.main.api.preview.RecordMacroRowPreviewParameterProvider
import com.joker.defthand.feature.main.api.preview.RecordPreviewData
import com.joker.defthand.feature.main.api.preview.RecordPreviewDataProvider
import com.joker.defthand.feature.main.api.model.RecordMacroRow
import com.joker.defthand.feature.record.impl.viewmodel.RecordViewModel
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.button.CardPillActionButton
import io.github.suqi8.coui.kmp.basic.Switch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 录制模式路由入口。
 *
 * 只负责宏服务启停、分类筛选与宏列表管理；启动服务后悬浮球与悬浮按键由录制悬浮窗维护。
 * 顶部栏与侧边抽屉由首页容器统一提供。
 *
 * @param topInset 首页共用顶栏高度
 * @param viewModel 录制模式 ViewModel
 * @author Joker.X
 */
@Composable
fun RecordRoute(
    topInset: Dp = 0.dp,
    viewModel: RecordViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val uiState by viewModel.uiState.collectAsState()
    // 宏服务总开关、分类筛选与宏条目。
    val serviceEnabled by viewModel.serviceEnabled.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    // 当前分类筛选后的可渲染宏条目。
    val macros by viewModel.listData.collectAsState()
    // 进入页面自动检查出的可更新宏：只有存在新版本时才展示更新入口。
    val updatableMacroIds by viewModel.updatableMacroIds.collectAsState()

    RecordScreen(
        topInset = topInset,
        uiState = uiState,
        serviceEnabled = serviceEnabled,
        macros = macros,
        updatableMacroIds = updatableMacroIds,
        onRetry = viewModel::retryRequest,
        onServiceFabClick = viewModel::onServiceFabClick,
        onRename = viewModel::renameMacro,
        onSetMacroEnabled = viewModel::setMacroEnabled,
        onDelete = viewModel::deleteMacro,
        onShare = viewModel::onShareMacro,
        onUpdate = viewModel::onUpdateMacro,
    )
}

/**
 * 录制模式骨架。
 *
 * 内容为分类筛选行与按筛选结果渲染的宏条目，不设区块标题；
 * 录制入口由录制悬浮窗承担，本页不提供新建录制动作，改名与删除确认对话框留在本层维护。
 *
 * @param topInset 首页共用顶栏高度
 * @param uiState 列表加载状态
 * @param serviceEnabled 宏服务总开关
 * @param macros 当前分类筛选后的可渲染宏条目
 * @param onRetry 加载失败重试回调
 * @param onServiceFabClick 宏服务启停回调
 * @param onRename 重命名宏回调
 * @param onSetMacroEnabled 启用状态回调
 * @param onDelete 删除宏回调
 * @param onShare 分享宏回调
 * @param onUpdate 检查宏更新回调，接收被点击的宏标识
 * @param updatableMacroIds 存在新版本、需要展示更新入口的宏标识
 * @author Joker.X
 */
@Composable
internal fun RecordScreen(
    topInset: Dp = 0.dp,
    uiState: BaseDbListUiState = BaseDbListUiState.Success,
    serviceEnabled: Boolean = false,
    macros: List<RecordMacroRow> = emptyList(),
    onServiceFabClick: () -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onSetMacroEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
    onShare: (String) -> Unit = {},
    onUpdate: (String) -> Unit = {},
    updatableMacroIds: Set<String> = emptySet(),
    onRetry: () -> Unit = {},
) {
    // 待改名的宏条目，非空时展示改名对话框。
    var renameTarget by remember { mutableStateOf<RecordMacroRow?>(null) }
    // 待删除的宏条目，非空时展示删除确认对话框。
    var deleteTarget by remember { mutableStateOf<RecordMacroRow?>(null) }

    AppScaffold(
        showBackIcon = false,
        contentShouldConsumePadding = true,
        // 子页面无顶部栏，不注册嵌套滚动：滚动联动与顶栏高度由首页容器的实测 topInset 提供。
        useLargeTopBar = false,
        nestedScrollInScaffold = false,
        // 右下角悬浮按钮负责宏服务启停。
        floatingActionButton = {
            ServiceToggleFab(
                running = serviceEnabled,
                startLabelResId = RecordRes.string.record_service_start,
                stopLabelResId = RecordRes.string.record_service_stop,
                onClick = onServiceFabClick,
            )
        },
    ) { paddingValues ->
        BaseDbListView(
            uiState = uiState,
            onRetry = onRetry,
            customEmpty = {
                EmptyData(
                    message = RecordRes.string.record_empty_macros_title,
                    subtitle = CoreRes.string.empty_mode_subtitle,
                    retryButtonText = RecordRes.string.empty_go_record_market,
                    onRetryClick = { MarketNavigator.toHome(tab = MarketMode.RECORD.value) },
                )
            },
        ) {
            RecordContent(
                // 顶栏与分类筛选行的高度已由 topInset 覆盖，此处不再叠加额外留白。
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + topInset,
                    bottom = paddingValues.calculateBottomPadding() + SpaceVerticalLarge,
                ),
                macros = macros,
                onRenameRequest = { renameTarget = it },
                onDeleteRequest = { deleteTarget = it },
                onSetMacroEnabled = onSetMacroEnabled,
                onShare = onShare,
                onUpdate = onUpdate,
                updatableMacroIds = updatableMacroIds,
            )
        }
    }

    renameTarget?.let { target ->
        RecordRenameDialog(
            macro = target,
            onConfirm = { name ->
                onRename(target.id, name)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { target ->
        AppConfirmDialog(
            show = true,
            title = stringResource(RecordRes.string.record_delete_title),
            summary = stringResource(RecordRes.string.record_delete_summary, target.name),
            confirmText = stringResource(RecordRes.string.record_action_delete),
            cancelText = stringResource(RecordRes.string.record_action_cancel),
            destructive = true,
            onDismissRequest = { deleteTarget = null },
            onConfirm = {
                onDelete(target.id)
                deleteTarget = null
            },
            onCancel = { deleteTarget = null },
            options = AppDialogOptions(largeScreen = false),
        )
    }
}

/**
 * 录制模式成功内容。
 *
 * @param contentPadding 页面 Scaffold 提供的内容边距
 * @param serviceEnabled 宏服务总开关
 * @param macros 当前分类筛选后的可渲染宏条目
 * @param onAddCategoryRequest 新建分类请求回调
 * @param onRenameCategoryRequest 重命名分类请求回调
 * @param onDeleteCategoryRequest 删除分类请求回调
 * @param onRenameRequest 改名请求回调
 * @param onDeleteRequest 删除请求回调
 * @param onSetMacroEnabled 启用状态回调
 * @param onShare 分享宏回调，接收宏标识
 * @param onUpdate 检查宏更新回调，接收被点击的宏标识
 * @param updatableMacroIds 存在新版本、需要展示更新入口的宏标识
 * @author Joker.X
 */
@Composable
private fun RecordContent(
    contentPadding: PaddingValues,
    macros: List<RecordMacroRow>,
    onRenameRequest: (RecordMacroRow) -> Unit,
    onDeleteRequest: (RecordMacroRow) -> Unit,
    onSetMacroEnabled: (String, Boolean) -> Unit,
    onShare: (String) -> Unit,
    onUpdate: (String) -> Unit,
    updatableMacroIds: Set<String> = emptySet(),
) {
    // 进入页面时整块内容淡入上浮，避免切换模式时硬切。
    EnterAnimation(modifier = Modifier.fillMaxSize()) {
        MiuixPageLazyColumn(
            contentPadding = contentPadding,
            // 底部安全区已由 contentPadding 承担，列表不再叠加安全区高度。
            bottomSafeArea = false,
        ) {
            items(items = macros, key = { it.id }) { macro ->
                RecordMacroCard(
                    macro = macro,
                    onEdit = { onRenameRequest(macro) },
                    onDelete = { onDeleteRequest(macro) },
                    onEnabledChange = { onSetMacroEnabled(macro.id, it) },
                    onShare = { onShare(macro.id) },
                    // 只有自动检查发现新版本时才提供更新入口。
                    onUpdate = if (macro.id in updatableMacroIds) {
                        { onUpdate(macro.id) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}





/**
 * 宏列表项。
 *
 * 布局与订阅管理卡片对齐：标题行左侧是宏名称、右侧是启用开关，
 * 标题下方依次是分类与「步数 · 时长 · 状态」摘要，
 * 底部操作行左侧为编辑与分享两个图标动作，右侧为更新胶囊与删除两个动作，
 * 符合「主操作靠右、次要操作靠左、破坏性操作在最右」的阅读顺序。
 * 分享入口打开方案分享弹层，更新入口按市场方案版本检查并覆盖本地步骤。
 *
 * @param macro 宏条目
 * @param onEdit 编辑（改名）回调
 * @param onDelete 删除回调
 * @param onEnabledChange 启用状态回调
 * @param onShare 分享回调
 * @param onUpdate 检查更新回调
 * @author Joker.X
 */
@Composable
private fun RecordMacroCard(
    macro: RecordMacroRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onShare: () -> Unit,
    onUpdate: (() -> Unit)? = null,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 标题行与操作行由 COUI 列表分组绘制分隔线，分隔线起点与标题内边距对齐。
        AppListGroup {
            item(key = "macro-info") {
                AppBasicComponent(
                    title = macro.name,
                    bottomAction = {
                        AppColumn {
                            // 无分类的全局宏不渲染分类行，与订阅卡片作者行缺省省略的口径一致。
                            macro.categoryName?.let { category ->
                                AppText(
                                    text = stringResource(RecordRes.string.record_macro_category, category),
                                    level = AppTextLevel.LABEL,
                                    color = AppColors.onSurfaceContainerVariant,
                                )
                                SpaceVerticalXSmall()
                            }
                            AppText(
                                text = stringResource(
                                    RecordRes.string.record_macro_meta,
                                    macro.stepCount,
                                    macro.durationSeconds,
                                    if (macro.enabled) {
                                        stringResource(RecordRes.string.record_macro_enabled)
                                    } else {
                                        stringResource(RecordRes.string.record_macro_disabled)
                                    },
                                ),
                                level = AppTextLevel.SECONDARY,
                                color = AppColors.onSurfaceContainerVariant,
                            )
                        }
                    },
                    endActions = {
                        Switch(checked = macro.enabled, onCheckedChange = onEnabledChange)
                    },
                )
            }
            item(key = "macro-actions") {
                AppRow(
                    padding = SpacePaddingLarge,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AppRow(
                        fillMaxWidth = false,
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                    ) {
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                            contentDescription = stringResource(RecordRes.string.record_action_edit),
                            onClick = onEdit,
                        )
                        // 分享入口打开方案分享弹层，提供分享到市场与导出文件两个动作。
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_share),
                            contentDescription = stringResource(RecordRes.string.record_action_share),
                            onClick = onShare,
                        )
                    }
                    AppRow(
                        fillMaxWidth = false,
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                    ) {
                        // 更新入口检查市场方案版本，确认后覆盖本地步骤。
                        onUpdate?.let { update ->
                            CardPillActionButton(
                                icon = painterResource(CoreRes.drawable.ic_tabler_cloud_upload),
                                text = stringResource(RecordRes.string.record_macro_update),
                                onClick = update,
                            )
                        }
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                            contentDescription = stringResource(RecordRes.string.record_action_delete),
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 宏改名对话框。
 *
 * 输入过程保留在对话框内部，确认时才提交改名，避免每次按键都写盘。
 *
 * @param macro 目标宏
 * @param onConfirm 确认改名回调
 * @param onDismiss 关闭回调
 * @author Joker.X
 */
@Composable
private fun RecordRenameDialog(
    macro: RecordMacroRow,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(macro.id) { mutableStateOf(macro.name) }
    // 输入框走统一输入对话框，面板材质与按钮顺序由 core/ui 封装。
    AppInputDialog(
        show = true,
        value = text,
        onValueChange = { text = it },
        onDismissRequest = onDismiss,
        title = stringResource(RecordRes.string.record_action_rename),
        label = stringResource(RecordRes.string.record_field_name),
        onConfirm = { value -> onConfirm(value.trim().ifBlank { macro.name }) },
        onCancel = onDismiss,
    )
}


/**
 * 录制模式浅色预览
 *
 * @param data 预览数据
 */
@ScreenPreview
@Composable
private fun RecordScreenPreview(
    // 注入有宏与无宏两组输入，避免预览渲染成空列表。
    @PreviewParameter(RecordPreviewDataProvider::class) data: RecordPreviewData,
) {
    AppTheme {
        RecordScreen(
            serviceEnabled = data.serviceEnabled,
            macros = data.macros,
        )
    }
}

/**
 * 录制模式深色预览
 *
 * @param data 预览数据
 */
@ScreenPreviewDark
@Composable
private fun RecordScreenPreviewDark(
    // 注入有宏与无宏两组输入，避免预览渲染成空列表。
    @PreviewParameter(RecordPreviewDataProvider::class) data: RecordPreviewData,
) {
    AppTheme(darkTheme = true) {
        RecordScreen(
            serviceEnabled = data.serviceEnabled,
            macros = data.macros,
        )
    }
}

/**
 * 宏列表项浅色 + 深色预览
 *
 * 预览参数覆盖「有分类/已启用」与「全局分类/未启用」两种形态，
 * 使卡片预览同时校验分类行的显隐分支与摘要中的状态文案。
 *
 * @param macro 宏条目样本
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordMacroCardPreview(
    @PreviewParameter(RecordMacroRowPreviewParameterProvider::class) macro: RecordMacroRow,
) {
    AppTheme {
        RecordMacroCard(
            macro = macro,
            onEdit = {},
            onDelete = {},
            onEnabledChange = {},
            onShare = {},
            onUpdate = {},
        )
    }
}