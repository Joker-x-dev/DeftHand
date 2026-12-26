package com.joker.defthand.feature.ai.impl.view

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.network.BaseNetWorkListView
import com.joker.defthand.core.ui.component.refresh.RefreshLayout
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.feature.ai.api.model.LocalModelStatus
import com.joker.defthand.feature.ai.api.preview.AiModelPreviewParameterProvider
import com.joker.defthand.feature.ai.impl.component.ModelCard
import com.joker.defthand.feature.ai.impl.component.ModelCardAction
import com.joker.defthand.feature.ai.impl.component.modelStatusText
import com.joker.defthand.feature.ai.impl.viewmodel.ModelDownloadViewModel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 模型在线下载页路由入口。
 *
 * @param viewModel 模型在线下载页 ViewModel
 * @author Joker.X
 */
@Composable
fun ModelDownloadRoute(
    viewModel: ModelDownloadViewModel = hiltViewModel(),
) {
    // 分页首屏状态。
    val uiState by viewModel.uiState.collectAsState()
    // 当前已加载的模型列表。
    val catalog by viewModel.listData.collectAsState()
    // 各模型下载与安装状态。
    val statuses by viewModel.statuses.collectAsState()
    // 下拉刷新状态。
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    // 加载更多状态。
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    // 是否还有更多数据。
    val hasMoreData by viewModel.hasMoreData.collectAsState()

    ModelDownloadScreen(
        uiState = uiState,
        catalog = catalog,
        statuses = statuses,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onDownload = viewModel::onDownload,
    )
}

/**
 * 模型在线下载页骨架。
 *
 * 顶部为标题与返回按钮，成功内容为后端模型库分页列表。
 *
 * @param uiState 分页首屏状态
 * @param catalog 模型列表
 * @param statuses 各模型下载与安装状态
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onDownload 下载回调
 * @author Joker.X
 */
@Composable
fun ModelDownloadScreen(
    uiState: BaseNetWorkListUiState = BaseNetWorkListUiState.Loading,
    catalog: List<AiModel> = emptyList(),
    statuses: Map<String, LocalModelStatus> = emptyMap(),
    isRefreshing: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMoreData: Boolean = false,
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onDownload: (AiModel) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiRes.string.ai_model_online),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        ModelDownloadContent(
            contentPadding = paddingValues,
            uiState = uiState,
            catalog = catalog,
            statuses = statuses,
            isRefreshing = isRefreshing,
            isLoadingMore = isLoadingMore,
            hasMoreData = hasMoreData,
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
            onDownload = onDownload,
        )
    }
}

/**
 * 模型在线下载页内容。
 *
 * 下拉刷新与加载更多由页面级刷新布局统一处理。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 分页首屏状态
 * @param catalog 模型列表
 * @param statuses 各模型下载与安装状态
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onDownload 下载回调
 * @author Joker.X
 */
@Composable
private fun ModelDownloadContent(
    contentPadding: PaddingValues,
    uiState: BaseNetWorkListUiState,
    catalog: List<AiModel>,
    statuses: Map<String, LocalModelStatus>,
    isRefreshing: Boolean,
    isLoadingMore: Boolean,
    hasMoreData: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onDownload: (AiModel) -> Unit,
) {
    BaseNetWorkListView(
        uiState = uiState,
        onRetry = onRefresh,
    ) {
        RefreshLayout(
            list = catalog,
            isRefreshing = isRefreshing,
            isLoadingMore = isLoadingMore,
            hasMoreData = hasMoreData,
            contentPadding = contentPadding,
            // 水平间距由列表容器统一提供，与顶部标题同为 12dp；
            // 首项自带一条分组间距，顶部不再叠加，底部保留同等留白。
            pagePadding = PaddingValues(bottom = SpaceVerticalMedium),
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
        ) {
            items(catalog, key = { model -> model.id }) { model ->
                val status = statuses[model.name]
                val installed = status?.installed == true
                // 下载进度：非空表示正在下载。
                val downloadingProgress = status?.takeIf { it.downloading }?.progress
                ModelCard(
                    modifier = Modifier.animateItem(),
                    title = model.name,
                    statusText = if (installed) {
                        stringResource(AiRes.string.ai_local_installed) + " · " +
                            modelStatusText(model.sizeInBytes.toLongOrNull() ?: 0L, model.llmSupportImage)
                    } else if (downloadingProgress != null) {
                        // 下载中显示百分比，否则显示体积与能力信息。
                        stringResource(AiRes.string.ai_local_downloading, (downloadingProgress * 100).toInt())
                    } else {
                        modelStatusText(model.sizeInBytes.toLongOrNull() ?: 0L, model.llmSupportImage)
                    },
                    description = model.description.orEmpty(),
                    // 下载中展示进度条。
                    progress = downloadingProgress,
                    // 下载作为卡片主操作：安装完成或下载中保持可见但禁用。
                    primaryAction = ModelCardAction(
                        icon = painterResource(CoreRes.drawable.ic_tabler_download),
                        label = stringResource(
                            if (installed) AiRes.string.ai_local_installed else AiRes.string.ai_local_download
                        ),
                        onClick = { onDownload(model) },
                    ),
                    primaryEnabled = !installed && downloadingProgress == null,
                )
            }
        }
    }
}

/**
 * 模型在线下载页浅色预览。
 *
 * @param catalog 预览用模型列表
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ModelDownloadPreview(
    // 覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(AiModelPreviewParameterProvider::class) catalog: List<AiModel>,
) {
    AppTheme {
        ModelDownloadScreen(
            uiState = BaseNetWorkListUiState.Success,
            catalog = catalog,
            hasMoreData = false,
        )
    }
}

/**
 * 模型在线下载页深色预览。
 *
 * @param catalog 预览用模型列表
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ModelDownloadPreviewDark(
    // 覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(AiModelPreviewParameterProvider::class) catalog: List<AiModel>,
) {
    AppTheme(darkTheme = true) {
        ModelDownloadScreen(
            uiState = BaseNetWorkListUiState.Success,
            catalog = catalog,
            hasMoreData = false,
        )
    }
}
