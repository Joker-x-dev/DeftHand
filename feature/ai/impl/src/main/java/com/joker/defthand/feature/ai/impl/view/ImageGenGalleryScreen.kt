package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.component.GeneratedImageTile
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.state.ImageGenGalleryUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ImageGenGalleryViewModel
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AI 生图图库页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ImageGenGalleryRoute(viewModel: ImageGenGalleryViewModel = hiltViewModel()) {
    // 页面阶段：读取中、有图、空库或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 生成图片记录。
    val records by viewModel.records.collectAsStateWithLifecycle()
    // 本地图片占用字节数。
    val totalBytes by viewModel.totalBytes.collectAsStateWithLifecycle()
    // 一次性操作提示。
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.takeIf { it.isNotBlank() }?.let { text ->
            AppSnackbar.show(text)
            viewModel.consumeMessage()
        }
    }
    ImageGenGalleryScreen(
        uiState = uiState,
        records = records,
        totalBytes = totalBytes,
        onRetry = viewModel::refresh,
        onDelete = viewModel::delete,
        onClearAll = viewModel::clearAll,
        onSave = viewModel::saveToGallery,
        onShare = viewModel::share,
    )
}

/**
 * AI 生图图库页骨架。
 *
 * @param uiState 页面阶段
 * @param records 生成图片记录
 * @param totalBytes 本地图片占用字节数
 * @param onRetry 重试读取回调
 * @param onDelete 删除单张回调
 * @param onClearAll 清空全部回调
 * @param onSave 保存到系统相册回调
 * @param onShare 分享回调
 * @author Joker.X
 */
@Composable
internal fun ImageGenGalleryScreen(
    uiState: ImageGenGalleryUiState = ImageGenGalleryUiState.Loading,
    records: List<GeneratedImageRecord> = emptyList(),
    totalBytes: Long = 0L,
    onRetry: () -> Unit = {},
    onDelete: (GeneratedImageRecord) -> Unit = {},
    onClearAll: () -> Unit = {},
    onSave: (GeneratedImageRecord) -> Unit = {},
    onShare: (GeneratedImageRecord) -> Unit = {},
) {
    val clearAllLabel = stringResource(ImplRes.string.imagegen_gallery_clear_all_desc)
    val clearTitle = stringResource(ImplRes.string.imagegen_gallery_clear_title)
    val clearMessage = stringResource(ImplRes.string.imagegen_gallery_clear_message, records.size, formatImageStorageSize(totalBytes))
    val deleteTitle = stringResource(ImplRes.string.imagegen_gallery_delete_title)
    val deleteMessage = stringResource(ImplRes.string.imagegen_gallery_delete_message)
    val confirmLabel = stringResource(ImplRes.string.imagegen_action_clear)
    val deleteLabel = stringResource(ImplRes.string.action_delete)
    AppScaffold(
        titleText = stringResource(ImplRes.string.image_gallery_title),
        onBackClick = { navigateBack() },
        topBarActions = {
            if (records.isNotEmpty()) {
                AppIconButton(
                    painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = clearAllLabel,
                    onClick = {
                        AppDialogState.confirm(
                            title = clearTitle,
                            summary = clearMessage,
                            confirmText = confirmLabel,
                            destructive = true,
                            onConfirm = onClearAll,
                        )
                    },
                )
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ImageGenGalleryUiState.Loading -> PageLoading()
            ImageGenGalleryUiState.Error -> EmptyError(onRetryClick = onRetry)
            ImageGenGalleryUiState.Empty -> ImageGenGalleryEmpty(modifier = Modifier.padding(paddingValues))
            ImageGenGalleryUiState.Success -> ImageGenGalleryContent(
                records = records,
                totalBytes = totalBytes,
                contentPadding = paddingValues,
                onDelete = { record ->
                    AppDialogState.confirm(
                        title = deleteTitle,
                        summary = deleteMessage,
                        confirmText = deleteLabel,
                        destructive = true,
                        onConfirm = { onDelete(record) },
                    )
                },
                onSave = onSave,
                onShare = onShare,
            )
        }
    }
}

/**
 * 空图库状态说明。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun ImageGenGalleryEmpty(modifier: Modifier = Modifier) {
    AppColumn(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CommonIcon(painter = painterResource(AiRes.drawable.ic_tabler_photo), contentDescription = null, size = 48.dp, tint = AppColors.onSurfaceVariantSummary, modifier = Modifier)
        SpaceVerticalSmall()
        AppText(
            text = stringResource(ImplRes.string.imagegen_gallery_empty_title),
            modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
            level = AppTextLevel.SUBTITLE,
            color = AppColors.onSurface,
            textAlign = TextAlign.Center,
        )
        SpaceVerticalXSmall()
        AppText(
            text = stringResource(ImplRes.string.imagegen_gallery_empty_summary),
            modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 有图状态的容量摘要与响应式网格。
 *
 * @param records 生成图片记录
 * @param totalBytes 本地图片总字节数
 * @param contentPadding 页面内边距
 * @param onDelete 删除回调
 * @param onSave 保存相册回调
 * @param onShare 分享回调
 * @author Joker.X
 */
@Composable
private fun ImageGenGalleryContent(
    records: List<GeneratedImageRecord>,
    totalBytes: Long,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    onDelete: (GeneratedImageRecord) -> Unit,
    onSave: (GeneratedImageRecord) -> Unit,
    onShare: (GeneratedImageRecord) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = (maxWidth / 172.dp).toInt().coerceIn(2, 4)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SpaceHorizontalLarge),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                AppText(
                    text = stringResource(ImplRes.string.imagegen_gallery_header_summary, records.size, formatImageStorageSize(totalBytes)),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = SpaceVerticalXSmall),
                )
            }
            itemsIndexed(records, key = { _, record -> record.id }) { index, record ->
                GalleryRecordCard(
                    record = record,
                    onClick = { CommonNavigator.toImageViewer(records.map { it.filePath }, index) },
                    onDelete = { onDelete(record) },
                    onSave = { onSave(record) },
                    onShare = { onShare(record) },
                )
            }
        }
    }
}

/**
 * 图库单张记录卡片，包含图片、提示词摘要、生成时间与保存、分享、删除入口。
 *
 * @author Joker.X
 */
@Composable
private fun GalleryRecordCard(
    record: GeneratedImageRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val dateLabel = remember(record.createdAt) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(record.createdAt))
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppBox {
            GeneratedImageTile(
                filePath = record.filePath,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                onClick = onClick,
            )
            AppBox(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(SpaceVerticalXSmall)
                    .size(32.dp)
                    .clip(ShapeCircle)
                    .background(AppColors.surfaceContainerHighest)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
                fillMaxWidth = false,
            ) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(ImplRes.string.imagegen_gallery_delete_image_desc),
                    size = SizeIconCompact,
                    tint = AppColors.error,
                )
            }
        }
        AppColumn(
            padding = SpaceVerticalSmall,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AppText(
                text = record.prompt.ifBlank { stringResource(ImplRes.string.imagegen_gallery_no_prompt) },
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AppText(
                text = listOfNotNull(
                    record.model.takeIf { it.isNotBlank() },
                    dateLabel,
                ).joinToString(" · "),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall)) {
                GalleryActionChip(
                    iconRes = CoreRes.drawable.ic_tabler_download,
                    label = stringResource(ImplRes.string.imagegen_gallery_action_save),
                    onClick = onSave,
                )
                GalleryActionChip(
                    iconRes = CoreRes.drawable.ic_tabler_share,
                    label = stringResource(ImplRes.string.imagegen_gallery_action_share),
                    onClick = onShare,
                )
            }
        }
    }
}

/**
 * 图库卡片上的紧凑操作入口。
 *
 * @param iconRes 图标资源
 * @param label 操作文字
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun GalleryActionChip(iconRes: Int, label: String, onClick: () -> Unit) {
    AppRow(
        modifier = Modifier
            .clip(ShapeCircle)
            .background(AppColors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = SpaceHorizontalSmall, vertical = SpaceVerticalXSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
        fillMaxWidth = false,
    ) {
        CommonIcon(resId = iconRes, contentDescription = null, size = SizeIconInline, tint = AppColors.onSurface)
        AppText(text = label, level = AppTextLevel.LABEL, color = AppColors.onSurface, maxLines = 1)
    }
}

/** 图库预览用记录。 */
private fun previewGalleryRecords(): List<GeneratedImageRecord> = listOf(
    GeneratedImageRecord(id = "img_preview_a", filePath = com.joker.defthand.feature.ai.impl.component.PREVIEW_SCHEME + "blue-tall", mimeType = "image/png", width = 1536, height = 1024, bytes = 1_840_000, prompt = "雨夜里的霓虹咖啡店，窗边坐着一只橘猫，灯光温暖，电影感构图", model = "gpt-image-2.6-flare", createdAt = 1_763_000_000_000),
    GeneratedImageRecord(id = "img_preview_b", filePath = com.joker.defthand.feature.ai.impl.component.PREVIEW_SCHEME + "violet", mimeType = "image/png", width = 1024, height = 1536, bytes = 1_240_000, prompt = "极简扁平风格的工作室图标，米白背景", model = "gemini-nano-banana-2.1", createdAt = 1_762_990_000_000),
    GeneratedImageRecord(id = "img_preview_c", filePath = com.joker.defthand.feature.ai.impl.component.PREVIEW_SCHEME + "orange-tall", mimeType = "image/png", width = 1024, height = 1024, bytes = 980_000, prompt = "山间的清晨薄雾与松林", model = "doubao-seedream-5-5-261028", createdAt = 1_762_980_000_000),
)

@ScreenPreview
@Composable
private fun ImageGenGalleryScreenPreview() {
    AppTheme {
        ImageGenGalleryScreen(
            uiState = ImageGenGalleryUiState.Success,
            records = previewGalleryRecords(),
            totalBytes = 4_060_000,
        )
    }
}

@ScreenPreviewDark
@Composable
private fun ImageGenGalleryScreenEmptyPreviewDark() {
    AppTheme(darkTheme = true) {
        ImageGenGalleryScreen(uiState = ImageGenGalleryUiState.Empty)
    }
}
@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFFF7F8FA, widthDp = 360, heightDp = 800)
@Composable
private fun ImageGenGalleryScreenLoadingPreview() {
    AppTheme { ImageGenGalleryScreen(uiState = ImageGenGalleryUiState.Loading) }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFFF7F8FA, widthDp = 360, heightDp = 640)
@Composable
private fun ImageGenGalleryScreenErrorPreview() {
    AppTheme { ImageGenGalleryScreen(uiState = ImageGenGalleryUiState.Error) }
}