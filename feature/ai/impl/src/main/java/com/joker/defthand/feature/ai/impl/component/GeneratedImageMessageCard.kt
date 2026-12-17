package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import kotlinx.coroutines.delay

/**
 * 聊天流中的 AI 生图卡片。
 *
 * 运行中展示按比例自适应的占位卡片与计时，成功后直接展示单图或多图结果并提供保存、分享、改图入口，
 * 失败时展示可读的失败原因。
 *
 * @param activity 生图工具活动
 * @param modifier 修饰符
 * @param onSaveImages 保存全部生成图片到系统相册的回调
 * @param onShareImage 分享首张生成图片的回调
 * @param onEditImage 将生成图片载入输入栏继续改图的回调，空时不展示入口
 * @author Joker.X
 */
@Composable
internal fun GeneratedImageMessageCard(
    activity: AiToolActivity,
    modifier: Modifier = Modifier,
    onSaveImages: (List<String>) -> Unit = {},
    onShareImage: (String) -> Unit = {},
    onEditImage: ((String) -> Unit)? = null,
) {
    val payload = remember(activity.command) { GeneratedImageActivityPayload.decode(activity.command) }
    AppBox(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = SpaceVerticalXSmall),
    ) {
        when (activity.state) {
            AiToolState.RUNNING, AiToolState.WAITING_APPROVAL -> GeneratingPlaceholderCard(activity.key, payload)
            AiToolState.SUCCEEDED -> {
                val images = payload?.images.orEmpty()
                if (images.isNotEmpty()) {
                    GeneratedImagesGalleryCard(
                        messageKey = activity.key,
                        payload = payload!!,
                        onSaveImages = onSaveImages,
                        onShareImage = onShareImage,
                        onEditImage = onEditImage,
                    )
                } else {
                    GeneratedImageStatusNotice(
                        isError = false,
                        title = activity.summary.ifBlank { stringResource(ImplRes.string.imagegen_card_completed) },
                        detail = payload?.prompt,
                    )
                }
            }

            AiToolState.FAILED, AiToolState.UNKNOWN -> {
                val detail = payload?.errorMessage ?: activity.summary.ifBlank { stringResource(ImplRes.string.imagegen_card_failed) }
                GeneratedImageStatusNotice(isError = true, title = stringResource(ImplRes.string.imagegen_card_failed), detail = detail)
            }
        }
    }
}

/**
 * 生图进行中的占位卡片。
 *
 * @param messageKey 工具活动稳定键
 * @param payload 初始展示负载
 * @author Joker.X
 */
@Composable
private fun GeneratingPlaceholderCard(messageKey: String, payload: GeneratedImageActivityPayload?) {
    var elapsedSeconds by remember(messageKey) { mutableIntStateOf(0) }
    LaunchedEffect(messageKey) {
        while (true) {
            delay(1_000L)
            elapsedSeconds += 1
        }
    }
    val ratio = remember(payload?.aspectRatio) { parseImageRatio(payload?.aspectRatio) }
    AppColumn(
        modifier = Modifier
            .widthIn(max = 280.dp)
            .fillMaxWidth()
            .clip(ShapeLarge)
            .background(AppColors.surfaceContainerHigh),
    ) {
        AppBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .background(AppColors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            AppColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                padding = SpaceVerticalMedium,
            ) {
                AppBox(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ShapeCircle)
                        .background(AppColors.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                    fillMaxWidth = false,
                ) {
                    CommonIcon(resId = AiRes.drawable.ic_tabler_photo, contentDescription = null, size = SizeIconPage, tint = AppColors.primary)
                }
                val requestedCount = payload?.requestedCount ?: 1
                val editing = (payload?.referenceCount ?: 0) > 0
                val actionLabel = when {
                    editing && requestedCount > 1 -> stringResource(ImplRes.string.imagegen_card_editing_multiple, requestedCount)
                    editing -> stringResource(ImplRes.string.imagegen_card_editing)
                    requestedCount > 1 -> stringResource(ImplRes.string.imagegen_card_generating_multiple, requestedCount)
                    else -> stringResource(ImplRes.string.imagegen_card_generating)
                }
                AppText(text = actionLabel, level = AppTextLevel.SECONDARY, color = AppColors.onSurface)
                AppText(
                    text = if (elapsedSeconds > 0) {
                        stringResource(ImplRes.string.imagegen_card_elapsed_seconds, elapsedSeconds)
                    } else {
                        stringResource(ImplRes.string.imagegen_card_please_wait)
                    },
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }
        }
        val promptPreview = payload?.prompt?.trim().orEmpty()
        if (promptPreview.isNotEmpty()) {
            AppText(
                text = promptPreview,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = SpaceHorizontalSmall, vertical = SpaceVerticalSmall),
            )
        }
    }
}

/**
 * 生成成功后的图片与操作区域。
 *
 * @param messageKey 工具活动稳定键
 * @param payload 展示负载
 * @param onSaveImages 保存回调
 * @param onShareImage 分享回调
 * @param onEditImage 继续改图回调
 * @author Joker.X
 */
@Composable
private fun GeneratedImagesGalleryCard(
    messageKey: String,
    payload: GeneratedImageActivityPayload,
    onSaveImages: (List<String>) -> Unit,
    onShareImage: (String) -> Unit,
    onEditImage: ((String) -> Unit)?,
) {
    var promptExpanded by rememberSaveable(messageKey) { mutableStateOf(false) }
    val imagePaths = remember(payload.images) { payload.images.map { it.filePath } }
    val openPreview: (Int) -> Unit = { index -> CommonNavigator.toImageViewer(images = imagePaths, initialIndex = index) }
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        if (payload.images.size == 1) {
            val item = payload.images.first()
            val ratio = if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.62f, 1.85f)
            } else {
                parseImageRatio(payload.aspectRatio)
            }
            GeneratedImageTile(
                filePath = item.filePath,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(ratio),
                onClick = { openPreview(0) },
            )
        } else {
            val rows = payload.images.chunked(2)
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val globalIndex = rowIdx * 2 + colIdx
                            GeneratedImageTile(
                                filePath = item.filePath,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                                onClick = { openPreview(globalIndex) },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        // 操作入口分两行排布：保存、分享、改图只占一行，提示词开关独立成行，窄屏也不挤压文字。
        AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            GeneratedImageActionChip(
                iconRes = CoreRes.drawable.ic_tabler_download,
                label = if (payload.images.size > 1) {
                    stringResource(ImplRes.string.imagegen_card_save_all)
                } else {
                    stringResource(ImplRes.string.imagegen_card_action_save)
                },
                onClick = { onSaveImages(imagePaths) },
            )
            GeneratedImageActionChip(
                iconRes = CoreRes.drawable.ic_tabler_share,
                label = stringResource(ImplRes.string.imagegen_card_action_share),
                onClick = { onShareImage(imagePaths.first()) },
            )
            if (onEditImage != null) {
                GeneratedImageActionChip(
                    iconRes = CoreRes.drawable.ic_tabler_pencil,
                    label = stringResource(ImplRes.string.imagegen_card_action_edit),
                    onClick = { onEditImage(imagePaths.first()) },
                )
            }
        }
        if (payload.prompt.isNotBlank()) {
            AppRow {
                GeneratedImageActionChip(
                    iconRes = if (promptExpanded) CoreRes.drawable.ic_tabler_chevron_down else CoreRes.drawable.ic_tabler_chevron_right,
                    label = stringResource(ImplRes.string.imagegen_card_prompt_label),
                    onClick = { promptExpanded = !promptExpanded },
                )
            }
        }
        if (promptExpanded) {
            AppColumn(
                modifier = Modifier
                    .clip(ShapeLarge)
                    .background(AppColors.surfaceContainerHigh)
                    .padding(horizontal = SpaceHorizontalSmall, vertical = SpaceVerticalSmall),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
            ) {
                if (payload.model.isNotBlank()) {
                    val size = payload.images.firstOrNull()?.takeIf { it.width > 0 && it.height > 0 }
                        ?.let { " · " + it.width + "×" + it.height }.orEmpty()
                    AppText(
                        text = payload.model + size,
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
                AppText(text = payload.prompt, level = AppTextLevel.CAPTION, color = AppColors.onSurface)
            }
        }
    }
}

/**
 * 单张生成图片瓦片。
 *
 * @param filePath 图片路径
 * @param modifier 修饰符
 * @param onClick 打开大图预览的回调
 * @author Joker.X
 */
@Composable
internal fun GeneratedImageTile(filePath: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bitmap = rememberGeneratedImageBitmap(filePath, maxDimensionPx = 1200)
    val sourcePresent = isGeneratedImageSourcePresent(filePath)
    AppBox(
        modifier = modifier
            .clip(ShapeLarge)
            .background(AppColors.surfaceContainer)
            .clickable(enabled = bitmap != null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = stringResource(ImplRes.string.imagegen_generated_image_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            !sourcePresent -> AppColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
                padding = SpaceVerticalSmall,
            ) {
                CommonIcon(resId = AiRes.drawable.ic_tabler_photo, contentDescription = null, size = SizeIconAction, tint = AppColors.onSurfaceVariantSummary)
                AppText(
                    text = stringResource(ImplRes.string.imagegen_card_image_missing),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }

            else -> Unit
        }
    }
}

/**
 * 生图卡片上的紧凑操作入口。
 *
 * @param iconRes 图标资源
 * @param label 操作文字
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun GeneratedImageActionChip(iconRes: Int, label: String, onClick: () -> Unit) {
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
        AppText(text = label, level = AppTextLevel.CAPTION, color = AppColors.onSurface, maxLines = 1)
    }
}

/**
 * 生图状态提示卡片。
 *
 * @param isError 是否为失败状态
 * @param title 标题
 * @param detail 详情文案
 * @author Joker.X
 */
@Composable
private fun GeneratedImageStatusNotice(isError: Boolean, title: String, detail: String?) {
    AppRow(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .clip(ShapeLarge)
            .background(if (isError) AppColors.error.copy(alpha = 0.10f) else AppColors.surfaceContainerHigh)
            .padding(horizontal = SpaceVerticalMedium, vertical = SpaceVerticalSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.Top,
    ) {
        CommonIcon(
            resId = if (isError) AiRes.drawable.ic_tabler_exclamation_mark else AiRes.drawable.ic_tabler_photo,
            contentDescription = null,
            size = SizeIconAction,
            tint = if (isError) AppColors.error else AppColors.primary,
        )
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
            AppText(text = title, level = AppTextLevel.SECONDARY, color = AppColors.onSurface)
            if (!detail.isNullOrBlank()) {
                AppText(
                    text = detail,
                    level = AppTextLevel.CAPTION,
                    color = if (isError) AppColors.error else AppColors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private fun parseImageRatio(ratio: String?): Float = when (ratio?.trim()) {
    "16:9" -> 16f / 9f
    "9:16" -> 9f / 16f
    "4:3" -> 4f / 3f
    "3:4" -> 3f / 4f
    "3:2" -> 3f / 2f
    "2:3" -> 2f / 3f
    else -> 1f
}

/**
 * 生图卡片浅色与深色预览。
 *
 * 覆盖运行中、单图成功、多图成功与失败四种状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun GeneratedImageMessageCardPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(SpaceVerticalMedium),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            GeneratedImageMessageCard(activity = previewImageActivity("running", AiToolState.RUNNING, previewImagePayload(count = 1)))
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "single",
                    state = AiToolState.SUCCEEDED,
                    payload = previewImagePayload(count = 1, ids = listOf("img_single")),
                ),
            )
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "failed",
                    state = AiToolState.FAILED,
                    payload = previewImagePayload(count = 1).copy(errorMessage = "OpenAI 生图请求失败（HTTP 401）：API Key 无效或未授权"),
                ),
            )
        }
    }
}

/**
 * 多图结果与长错误提示的生图卡片浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun GeneratedImageCardsMultiPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(SpaceVerticalMedium),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "multi",
                    state = AiToolState.SUCCEEDED,
                    payload = previewImagePayload(count = 2, ids = listOf("img_a", "img_b"), prompt = "雨夜里的霓虹咖啡店，窗边坐着一只橘猫，灯光温暖，电影感构图"),
                ),
            )
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "failed",
                    state = AiToolState.FAILED,
                    payload = previewImagePayload(count = 1).copy(errorMessage = "生图接口请求失败（HTTP 429）：请求过于频繁或额度已用尽，请稍后重试"),
                ),
            )
        }
    }
}

/** 构造预览用工具活动。 */
private fun previewImageActivity(
    key: String,
    state: AiToolState,
    payload: GeneratedImageActivityPayload,
): AiToolActivity = AiToolActivity(
    key = "preview-" + key,
    toolName = ImageGenToolCatalog.TOOL_NAME,
    summary = "已生成 2 张图片",
    state = state,
    command = payload.encode(),
)

/** 构造预览用生图负载，图片地址使用内嵌示例图。 */
private fun previewImagePayload(
    count: Int,
    ids: List<String> = emptyList(),
    prompt: String = "A cute minimal flat illustration of a happy orange cat wearing a blue scarf",
): GeneratedImageActivityPayload {
    val samples = listOf(PREVIEW_SCHEME + "blue-tall", PREVIEW_SCHEME + "violet", PREVIEW_SCHEME + "orange-tall")
    val widths = listOf(1600, 1024, 1600)
    val heights = listOf(1000, 1638, 1000)
    return GeneratedImageActivityPayload(
        prompt = prompt,
        aspectRatio = "16:9",
        resolution = "1K",
        model = "gpt-image-2.6-flare",
        backend = "openai_compatible",
        requestedCount = count,
        images = (0 until count).map { index ->
            GeneratedImageActivityPayload.GeneratedImageItem(
                id = ids.getOrElse(index) { "img_preview_" + index },
                filePath = samples[index % samples.size],
                width = widths[index % widths.size],
                height = heights[index % heights.size],
            )
        },
    )
}

private const val PreviewImageViolet = "undefined"
private const val PreviewImageOrange = "undefined"