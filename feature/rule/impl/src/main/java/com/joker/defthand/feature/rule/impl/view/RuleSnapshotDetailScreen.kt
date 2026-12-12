package com.joker.defthand.feature.rule.impl.view

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.foundation.util.time.TimeUtils
import com.joker.defthand.feature.rule.impl.component.SubsPanelEmpty
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotDetailUiState
import com.joker.defthand.feature.rule.impl.preview.RuleSnapshotDetailUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSnapshotDetailViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照详情页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 快照详情 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSnapshotDetailRoute(
    navKey: RuleRoutes.RuleSnapshotDetail,
    viewModel: RuleSnapshotDetailViewModel = hiltViewModel<
        RuleSnapshotDetailViewModel,
        RuleSnapshotDetailViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 快照内容，已被删除时为空。
    val uiState by viewModel.uiState.collectAsState()

    RuleSnapshotDetailScreen(uiState = uiState)
}

/**
 * 快照详情页面骨架
 *
 * 展示采集时的应用与界面、节点数量、页面截图与节点树文本。
 *
 * @param uiState 页面状态
 * @author Joker.X
 */
@Composable
fun RuleSnapshotDetailScreen(
    uiState: RuleSnapshotDetailUiState = RuleSnapshotDetailUiState(),
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_snapshot_detail_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        val snapshot = uiState.snapshot
        if (snapshot == null) {
            MiuixPageLazyColumn(contentPadding = paddingValues) {
                item(key = "snapshot-missing") {
                    SubsPanelEmpty(messageResId = RuleRes.string.rule_snapshot_detail_missing)
                }
            }
            return@AppScaffold
        }
        RuleSnapshotDetailContent(contentPadding = paddingValues, snapshot = snapshot)
    }
}

/**
 * 快照详情页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param snapshot 快照数据
 * @author Joker.X
 */
@Composable
private fun RuleSnapshotDetailContent(
    contentPadding: PaddingValues,
    snapshot: RuleSnapshotRow,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "snapshot-meta") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item(key = "snapshot-app") {
                        AppBasicComponent(
                            title = snapshot.appName,
                            summary = snapshot.activityId ?: snapshot.appId,
                        )
                    }
                    item(key = "snapshot-captured") {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_snapshot_detail_captured),
                            summary = TimeUtils.formatDateTime(snapshot.ctime),
                        )
                    }
                    item(key = "snapshot-nodes") {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_snapshot_detail_nodes),
                            summary = snapshot.nodeCount.toString(),
                        )
                    }
                }
            }
        }
        item(key = "snapshot-image-title") {
            SectionHeading(titleResId = RuleRes.string.rule_snapshot_detail_image)
        }
        item(key = "snapshot-image") {
            RuleSnapshotImage(snapshot = snapshot)
        }
        item(key = "snapshot-tree-title") {
            SectionHeading(titleResId = RuleRes.string.rule_snapshot_detail_tree)
        }
        item(key = "snapshot-tree") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppText(
                    text = snapshot.content,
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
                    modifier = Modifier.padding(SpacePaddingMedium),
                )
            }
        }
    }
}

/**
 * 快照截图
 *
 * 截图文件缺失或解码失败时展示占位说明。
 *
 * @param snapshot 快照数据
 * @author Joker.X
 */
@Composable
private fun RuleSnapshotImage(snapshot: RuleSnapshotRow) {
    // 按路径缓存解码结果，避免重组时重复读取大图
    val bitmap = remember(snapshot.imagePath) {
        snapshot.imagePath?.let { path -> BitmapFactory.decodeFile(path) }
    }
    if (bitmap == null) {
        SubsPanelEmpty(messageResId = RuleRes.string.rule_snapshot_detail_image_missing)
        return
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppColumn(modifier = Modifier.padding(SpacePaddingMedium)) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(RuleRes.string.rule_snapshot_detail_image),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
            SpaceVerticalSmall()
        }
    }
}

/**
 * 快照详情页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSnapshotDetailPreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSnapshotDetailUiStatePreviewParameterProvider::class) uiState: RuleSnapshotDetailUiState,
) {
    AppTheme {
        RuleSnapshotDetailScreen(uiState = uiState)
    }
}

/**
 * 快照详情页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSnapshotDetailPreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSnapshotDetailUiStatePreviewParameterProvider::class) uiState: RuleSnapshotDetailUiState,
) {
    AppTheme(darkTheme = true) {
        RuleSnapshotDetailScreen(uiState = uiState)
    }
}
