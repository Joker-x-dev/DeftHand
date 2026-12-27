package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.foundation.util.time.TimeUtils
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSnapshotViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照审查页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSnapshotRoute(
    viewModel: RuleSnapshotViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 历史快照，按时间倒序。
    val rows by viewModel.listData.collectAsState()
    // 采集是否进行中，用于禁用采集入口。
    val capturing by viewModel.capturing.collectAsState()

    RuleSnapshotScreen(
        listState = listState,
        rows = rows,
        capturing = capturing,
        onRetry = viewModel::retryRequest,
        onCapture = viewModel::onCapture,
        onOpenSnapshot = viewModel::onOpenSnapshot,
        onDelete = viewModel::onDelete,
        onClearAll = viewModel::onClearAll,
    )
}

/**
 * 快照审查页面骨架
 *
 * 顶部栏提供采集与清空入口，列表展示历史快照，点击进入详情查看节点树与截图。
 *
 * @param listState 列表加载状态
 * @param rows 历史快照列表
 * @param capturing 采集是否进行中
 * @param onRetry 重试回调
 * @param onCapture 采集当前页面回调
 * @param onOpenSnapshot 快照详情入口回调
 * @param onDelete 删除单条快照回调
 * @param onClearAll 清空全部快照回调
 * @author Joker.X
 */
@Composable
fun RuleSnapshotScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    rows: List<RuleSnapshotRow> = emptyList(),
    capturing: Boolean = false,
    onRetry: () -> Unit = {},
    onCapture: () -> Unit = {},
    onOpenSnapshot: (Long) -> Unit = {},
    onDelete: (Long) -> Unit = {},
    onClearAll: () -> Unit = {},
) {
    // 弹窗文案需要在组合期解析，onClick 内不能调用 stringResource
    val captureConfirmText = stringResource(
        RuleRes.string.rule_snapshot_capture_confirm_text,
        RuleSnapshotViewModel.CAPTURE_DELAY_SECONDS,
    )
    val captureStartText = stringResource(RuleRes.string.rule_snapshot_capture_start)
    val clearText = stringResource(RuleRes.string.rule_snapshot_clear)

    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_settings_snapshot),
        onBackClick = { navigateBack() },
        topBarActions = {
            AppIconButton(
                enabled = !capturing,
                onClick = {
                    // 采集需要时间让用户切到目标应用，先确认再延时采集
                    AppDialogState.confirm(
                        title = AppDialogState.resolveString(RuleRes.string.rule_snapshot_capture),
                        summary = captureConfirmText,
                        confirmText = captureStartText,
                        onConfirm = onCapture,
                    )
                },
            ) {
                CommonIcon(
                    painter = painterResource(RuleRes.drawable.ic_tabler_circle_plus),
                    contentDescription = stringResource(RuleRes.string.rule_snapshot_capture),
                )
            }
            // 无数据时清空入口无意义，直接隐藏
            if (rows.isNotEmpty()) {
                AppIconButton(
                    onClick = {
                        AppDialogState.confirm(
                            title = AppDialogState.resolveString(
                                RuleRes.string.rule_snapshot_clear_confirm_title
                            ),
                            summary = AppDialogState.resolveString(
                                RuleRes.string.rule_snapshot_clear_confirm_text
                            ),
                            confirmText = clearText,
                            onConfirm = onClearAll,
                        )
                    },
                ) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = stringResource(RuleRes.string.rule_snapshot_clear),
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理，成功分支交给内容层。
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
        ) {
            RuleSnapshotContent(
                contentPadding = paddingValues,
                rows = rows,
                onOpenSnapshot = onOpenSnapshot,
                onDelete = onDelete,
            )
        }
    }
}

/**
 * 快照审查页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param rows 历史快照列表
 * @param onOpenSnapshot 快照详情入口回调
 * @param onDelete 删除单条快照回调
 * @author Joker.X
 */
@Composable
private fun RuleSnapshotContent(
    contentPadding: PaddingValues,
    rows: List<RuleSnapshotRow>,
    onOpenSnapshot: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 每个快照作为独立列表项，保留 LazyColumn 回收效果
        items(rows, key = { it.id }) { row ->
            // 删除是常驻操作，直接放在行尾，滑动菜单不参与快照列表。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RuleSnapshotItem(
                    row = row,
                    onClick = { onOpenSnapshot(row.id) },
                    onDelete = { onDelete(row.id) },
                )
            }
        }
    }
}

/**
 * 快照条目
 *
 * 主标题为应用名，副标题为界面、时间与节点数量，右侧提供删除操作。
 *
 * @param row 快照数据
 * @param onClick 详情入口回调
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
private fun RuleSnapshotItem(
    row: RuleSnapshotRow,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    AppBasicComponent(
        title = row.appName,
        summary = buildString {
            row.activityId?.substringAfterLast('.')?.let { append(it).append(" · ") }
            append(TimeUtils.formatDateTime(row.ctime)).append(" · ")
            append(stringResource(RuleRes.string.rule_snapshot_item_summary, row.nodeCount))
        },
        containerTransform = true,
        onClick = onClick,
        endActions = {
            AppTextButton(
                text = stringResource(RuleRes.string.rule_snapshot_delete),
                onClick = onDelete,
                tone = AppTextButtonTone.FILLED,
            )
        },
    )
}

/**
 * 快照审查页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSnapshotPreview() {
    AppTheme {
        RuleSnapshotScreen(
            rows = listOf(
                RuleSnapshotRow(
                    id = 1,
                    ctime = System.currentTimeMillis(),
                    appId = "com.tencent.mm",
                    appName = "微信",
                    activityId = "com.tencent.mm.ui.LauncherUI",
                    nodeCount = 128,
                    content = "FrameLayout\n  LinearLayout",
                    imagePath = null,
                ),
            ),
        )
    }
}

/**
 * 快照审查页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSnapshotPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleSnapshotScreen(listState = BaseDbListUiState.Empty)
    }
}
