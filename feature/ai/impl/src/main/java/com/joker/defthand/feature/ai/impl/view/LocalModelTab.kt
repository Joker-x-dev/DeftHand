package com.joker.defthand.feature.ai.impl.view

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.impl.component.ModelCard
import com.joker.defthand.feature.ai.impl.component.ModelCardAction
import com.joker.defthand.feature.ai.impl.component.formatModelSize
import com.joker.defthand.feature.ai.impl.component.modelStatusText
import com.joker.defthand.feature.ai.api.preview.LocalModelListPreviewState
import com.joker.defthand.feature.ai.api.preview.LocalModelListPreviewStateParameterProvider
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelImportSheetViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelTabViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelTuneSheetViewModel
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.Scaffold
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 本地模型标签页路由入口。
 *
 * 标签页自行托管本地模型、性能调节与导入的 ViewModel；右下角悬浮按钮提供新增入口。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel 本地标签页 ViewModel
 * @param tuneViewModel 性能调节弹层 ViewModel
 * @param importViewModel 本地导入弹层 ViewModel
 * @author Joker.X
 */
@Composable
fun LocalModelTabRoute(
    contentPadding: PaddingValues,
    viewModel: LocalModelTabViewModel = hiltViewModel(),
    tuneViewModel: LocalModelTuneSheetViewModel = hiltViewModel(),
    importViewModel: LocalModelImportSheetViewModel = hiltViewModel(),
) {
    // 已下载与导入的本地模型。
    val models by viewModel.listData.collectAsState()
    val downloaded = models.filter { !it.imported }
    val imported = models.filter { it.imported }
    // 列表缺省状态。
    val uiState by viewModel.uiState.collectAsState()
    // 系统文件选择器，用于导入本地模型文件；选定后打开导入配置弹层。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importViewModel.onOpenSheet(uri)
    }

    LocalModelTabScreen(
        contentPadding = contentPadding,
        uiState = uiState,
        downloaded = downloaded,
        imported = imported,
        onDelete = viewModel::onDelete,
        onTune = tuneViewModel::onOpenSheet,
        onOnline = { AiNavigator.toModelDownload() },
        onImportFile = { importLauncher.launch(arrayOf("*/*")) },
        onAddLink = viewModel::onAddLink,
    )
}

/**
 * 本地模型标签页界面
 *
 * 展示磁盘上的已下载与导入模型（离线可用、不分页）；每张卡片可展开，
 * 底部提供性能调节，右上角更多菜单提供删除；悬浮按钮提供在线下载、本地导入与链接添加。
 *
 * @param contentPadding 页面安全区边距
 * @param downloaded 已下载的本地模型
 * @param imported 导入的本地模型
 * @param onDelete 删除回调
 * @param onTune 性能调节回调
 * @param onOnline 在线下载回调
 * @param onImportFile 本地导入回调
 * @param onAddLink 通过链接添加回调
 * @author Joker.X
 */
@Composable
fun LocalModelTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    uiState: BaseDbListUiState = BaseDbListUiState.Success,
    downloaded: List<LocalModel> = emptyList(),
    imported: List<LocalModel> = emptyList(),
    onDelete: (LocalModel) -> Unit = {},
    onTune: (LocalModel) -> Unit = {},
    onOnline: () -> Unit = {},
    onImportFile: () -> Unit = {},
    onAddLink: (String) -> Unit = {},
) {
    // 悬浮菜单与链接添加对话框状态。
    var showMenu by remember { mutableStateOf(false) }
    var showLink by remember { mutableStateOf(false) }
    var linkUrl by remember { mutableStateOf("") }
    val totalBytes = downloaded.sumOf { it.sizeBytes }

    AppBox(fillMaxSize = true) {
        // 缺省页：本地无任何模型时提供「在线下载」入口。
        BaseDbListView(
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
            customEmpty = {
                EmptyData(
                    message = AiRes.string.ai_model_empty_local,
                    subtitle = null,
                    retryButtonText = AiRes.string.ai_model_online,
                    onRetryClick = onOnline,
                )
            },
        ) {
            MiuixPageLazyColumn(contentPadding = contentPadding, bottomSafeArea = false) {
            item {
                SectionHeading(
                    titleResId = AiRes.string.ai_model_downloaded,
                    topSpacing = 0.dp,
                    actionText = stringResource(
                        AiRes.string.ai_model_storage,
                        formatModelSize(totalBytes)
                    ),
                )
            }
            items(downloaded, key = { "down-${it.id}" }) { model ->
                ModelCard(
                    title = model.displayName,
                    statusText = modelStatusText(
                        model.sizeBytes,
                        model.supportVision,
                        model.supportThinking,
                        model.supportAgent,
                    ),
                    description = model.description,
                    leadingAction = ModelCardAction(
                        icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                        label = stringResource(AiRes.string.ai_local_delete),
                        onClick = { onDelete(model) },
                    ),
                    primaryAction = ModelCardAction(
                        icon = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
                        label = stringResource(AiRes.string.ai_model_tune),
                        onClick = { onTune(model) },
                    ),
                )
            }
            if (imported.isNotEmpty()) {
                item { SectionHeading(titleResId = AiRes.string.ai_model_imported) }
                items(imported, key = { "imp-${it.id}" }) { model ->
                    ModelCard(
                        title = model.displayName,
                        statusText = modelStatusText(
                        model.sizeBytes,
                        model.supportVision,
                        model.supportThinking,
                        model.supportAgent,
                    ),
                        // 导入模型没有说明文本。
                        description = "",
                        leadingAction = ModelCardAction(
                            icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                            label = stringResource(AiRes.string.ai_local_delete),
                            onClick = { onDelete(model) },
                        ),
                        primaryAction = ModelCardAction(
                            icon = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
                            label = stringResource(AiRes.string.ai_model_tune),
                            onClick = { onTune(model) },
                        ),
                    )
                }
            }
        }
        }
        // 右下角悬浮按钮：在线下载 / 本地导入 / 通过链接添加。
        AppBox(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                // 悬浮按钮与供应商页保持同一让位：底边叠加安全区，避免压在系统导航区上。
                .padding(
                    end = SpacePaddingLarge,
                    bottom = bottomSafeArea() + SpacePaddingLarge,
                ),
            fillMaxWidth = false,
        ) {
            val actions: List<Pair<String, () -> Unit>> = listOf(
                stringResource(AiRes.string.ai_model_online) to onOnline,
                stringResource(AiRes.string.ai_model_local_import) to onImportFile,
                stringResource(AiRes.string.ai_model_add_link) to { showLink = true },
            )
            FloatingActionButton(onClick = { showMenu = true }) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                    contentDescription = stringResource(AiRes.string.ai_model_add),
                    tint = AppColors.onPrimary,
                )
            }
            AppListPopup(
                show = showMenu,
                onDismissRequest = { showMenu = false },
                alignment = AppPopupAlignment.END,
                groups = listOf(
                    AppDropdownGroup(
                        items = actions.map { (label, action) ->
                            AppDropdownItem(
                                text = label,
                                onClick = {
                                    showMenu = false
                                    action()
                                },
                            )
                        },
                    ),
                ),
            )
        }
    }
    // 输入框走统一输入对话框，面板材质与按钮顺序由 core/ui 封装。
    AppInputDialog(
        show = showLink,
        value = linkUrl,
        onValueChange = { linkUrl = it },
        onDismissRequest = { showLink = false },
        title = stringResource(AiRes.string.ai_model_add_link),
        label = stringResource(AiRes.string.ai_model_url),
        onConfirm = { value ->
            onAddLink(value)
            linkUrl = ""
            showLink = false
        },
        onCancel = { showLink = false },
    )
}

/**
 * 本地模型标签页浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun LocalModelTabPreview(
    // 列表输入覆盖两段均有数据、仅有导入模型与空列表三种状态。
    @PreviewParameter(LocalModelListPreviewStateParameterProvider::class) preview: LocalModelListPreviewState,
) {
    AppTheme {
        Scaffold {
            LocalModelTabScreen(
                uiState = preview.uiState,
                downloaded = preview.downloaded,
                imported = preview.imported,
            )
        }
    }
}

/**
 * 本地模型标签页深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun LocalModelTabPreviewDark(
    // 列表输入覆盖两段均有数据、仅有导入模型与空列表三种状态。
    @PreviewParameter(LocalModelListPreviewStateParameterProvider::class) preview: LocalModelListPreviewState,
) {
    AppTheme(darkTheme = true) {
        Scaffold {
            LocalModelTabScreen(
                uiState = preview.uiState,
                downloaded = preview.downloaded,
                imported = preview.imported,
            )
        }
    }
}
