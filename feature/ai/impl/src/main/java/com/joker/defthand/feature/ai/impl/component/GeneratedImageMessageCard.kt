package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.SizeChatImageMaxWidth
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.image.sharedElementImage
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import com.joker.defthand.feature.common.api.image.ImagePreview
import kotlinx.coroutines.delay

/**
 * 聊天流中的 AI 生图卡片。
 *
 * 使用统一的卡片、文本与按钮层级展示生成结果：进行中为紧凑状态卡，成功后为受限高度的媒体预览与操作区，
 * 失败时保留可读原因。生成任务本身的活动与持久化数据不由本组件改变。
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
            AiToolState.RUNNING, AiToolState.WAITING_APPROVAL -> GeneratingCard(activity.key, payload)
            AiToolState.SUCCEEDED -> {
                val images = payload?.images.orEmpty()
                if (images.isNotEmpty()) {
                    GeneratedImagesCard(
                        messageKey = activity.key,
                        payload = payload!!,
                        onSaveImages = onSaveImages,
                        onShareImage = onShareImage,
                        onEditImage = onEditImage,
                    )
                } else {
                    GeneratedImageNoticeCard(
                        isError = false,
                        title = activity.summary.ifBlank { stringResource(ImplRes.string.imagegen_card_completed) },
                        detail = payload?.prompt,
                    )
                }
            }

            AiToolState.FAILED, AiToolState.UNKNOWN -> {
                val detail = payload?.errorMessage ?: activity.summary.ifBlank { stringResource(ImplRes.string.imagegen_card_failed) }
                GeneratedImageNoticeCard(isError = true, title = stringResource(ImplRes.string.imagegen_card_failed), detail = detail)
            }
        }
    }
}

/**
 * 生图卡片统一样式：限宽、左对齐，沿用原生卡片圆角与容器色。
 *
 * @return 卡片修饰符
 */
private fun Modifier.generatedImageCard(): Modifier = widthIn(max = SizeChatImageMaxWidth).fillMaxWidth()

/**
 * 生图进行中的紧凑状态卡。
 *
 * 只显示动作、等待状态与提示词摘要，不用媒体占位撑高消息列表。
 *
 * @param messageKey 工具活动稳定键
 * @param payload 初始展示负载
 * @author Joker.X
 */
@Composable
private fun GeneratingCard(messageKey: String, payload: GeneratedImageActivityPayload?) {
    var elapsedSeconds by remember(messageKey) { mutableIntStateOf(0) }
    LaunchedEffect(messageKey) {
        while (true) {
            delay(1_000L)
            elapsedSeconds += 1
        }
    }
    val requestedCount = payload?.requestedCount ?: 1
    val editing = (payload?.referenceCount ?: 0) > 0
    val actionLabel = when {
        editing && requestedCount > 1 -> stringResource(ImplRes.string.imagegen_card_editing_multiple, requestedCount)
        editing -> stringResource(ImplRes.string.imagegen_card_editing)
        requestedCount > 1 -> stringResource(ImplRes.string.imagegen_card_generating_multiple, requestedCount)
        else -> stringResource(ImplRes.string.imagegen_card_generating)
    }
    val waitingLabel = if (elapsedSeconds > 0) {
        stringResource(ImplRes.string.imagegen_card_elapsed_seconds, elapsedSeconds)
    } else {
        stringResource(ImplRes.string.imagegen_card_please_wait)
    }
    AppCard(
        modifier = Modifier.generatedImageCard(),
        cornerRadius = RadiusLarge,
        insideMargin = PaddingValues(SpacePaddingMedium),
    ) {
        AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            CommonIcon(
                resId = AiRes.drawable.ic_tabler_photo,
                contentDescription = null,
                size = SizeIconPage,
                tint = AppColors.primary,
            )
            AppColumn(modifier = Modifier.weight(1f), fillMaxWidth = false) {
                AppText(text = actionLabel, level = AppTextLevel.SECONDARY, color = AppColors.onSurface)
                AppText(text = waitingLabel, level = AppTextLevel.CAPTION, color = AppColors.onSurfaceVariantSummary)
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
                modifier = Modifier.padding(top = SpaceVerticalSmall),
            )
        }
    }
}

/**
 * 生成成功后的图片与操作区域。
 *
 * 奇数张图片以首图领起，剩余图片成对排列。标题行可展开提示词和模型信息。
 *
 * @param messageKey 工具活动稳定键
 * @param payload 展示负载
 * @param onSaveImages 保存回调
 * @param onShareImage 分享回调
 * @param onEditImage 继续改图回调
 * @author Joker.X
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneratedImagesCard(
    messageKey: String,
    payload: GeneratedImageActivityPayload,
    onSaveImages: (List<String>) -> Unit,
    onShareImage: (String) -> Unit,
    onEditImage: ((String) -> Unit)?,
) {
    var promptExpanded by rememberSaveable(messageKey) { mutableStateOf(false) }
    val imagePaths = remember(payload.images) { payload.images.map { it.filePath } }
    val previewPrefix = "generated:$messageKey"
    AppCard(
        modifier = Modifier.generatedImageCard(),
        cornerRadius = RadiusLarge,
        insideMargin = PaddingValues(SpacePaddingMedium),
    ) {
        AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            CommonIcon(
                resId = AiRes.drawable.ic_tabler_photo,
                contentDescription = null,
                size = SizeIconCompact,
                tint = AppColors.primary,
            )
            AppText(
                text = stringResource(ImplRes.string.imagegen_card_completed),
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (payload.prompt.isNotBlank()) {
                AppRow(
                    modifier = Modifier.clickable { promptExpanded = !promptExpanded },
                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
                    fillMaxWidth = false,
                ) {
                    AppText(
                        text = stringResource(ImplRes.string.imagegen_card_prompt_label),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    CommonIcon(
                        resId = if (promptExpanded) CoreRes.drawable.ic_tabler_chevron_down else CoreRes.drawable.ic_tabler_chevron_right,
                        contentDescription = null,
                        size = SizeIconCompact,
                        tint = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        if (promptExpanded && payload.prompt.isNotBlank()) {
            AppColumn(
                modifier = Modifier.padding(top = SpaceVerticalXSmall),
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
        // 奇数张时首图占满一行，缩略图索引与大图浏览顺序保持一致。
        val leadingCount = payload.images.size % 2
        if (leadingCount == 1) {
            val image = payload.images.first()
            // 缺失尺寸按方图占位，极端比例使用留边限制卡片高度。
            val ratio = if (image.width > 0 && image.height > 0) image.width.toFloat() / image.height else 1f
            GeneratedImageTile(
                preview = ImagePreview(imagePaths, previewPrefix),
                modifier = Modifier.padding(top = SpaceVerticalSmall).fillMaxWidth(),
                previewRatio = ratio,
            )
        }
        for (start in leadingCount until imagePaths.size step 2) {
            AppRow(
                modifier = Modifier.padding(top = SpaceVerticalSmall),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                for (index in start..start + 1) {
                    GeneratedImageTile(
                        preview = ImagePreview(imagePaths, previewPrefix, index),
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = SpaceVerticalSmall),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            GeneratedImageActionChip(
                iconRes = CoreRes.drawable.ic_tabler_download,
                label = stringResource(
                    if (imagePaths.size > 1) ImplRes.string.imagegen_card_save_all else ImplRes.string.imagegen_card_action_save,
                ),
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
    }
}

/**
 * 生图结果与图库共享的紧凑操作入口。
 *
 * @param iconRes 图标资源
 * @param label 操作文字
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun GeneratedImageActionChip(iconRes: Int, label: String, onClick: () -> Unit) {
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

/**
 * 单张生成图片瓦片。
 *
 * 负责图片解码展示、缺失占位与大图预览点击；尺寸与布局由调用方约束。
 *
 * @param preview 图片地址与转场来源
 * @param modifier 修饰符
 * @param previewRatio 主图解码前的宽高比，缩略图为空并按容器裁切
 * @author Joker.X
 */
@Composable
internal fun GeneratedImageTile(
    preview: ImagePreview,
    modifier: Modifier = Modifier,
    previewRatio: Float? = null,
) {
    val filePath = preview.location
    val bitmap = rememberGeneratedImageBitmap(filePath, maxDimensionPx = 1200)
    val sourcePresent = isGeneratedImageSourcePresent(filePath)
    // 图片实际尺寸优先于生成请求中的期望比例，超长图保留完整内容。
    val tileModifier = if (previewRatio != null) {
        val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: previewRatio
        modifier.aspectRatio(ratio.coerceIn(0.6f, 2f))
    } else {
        modifier
    }
    AppBox(
        modifier = tileModifier
            .sharedElementImage(preview.key, RadiusLarge, preview.sourceKey)
            .clip(ShapeLarge)
            .background(AppColors.surfaceContainer)
            .clickable(enabled = bitmap != null, onClick = preview::open),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = stringResource(ImplRes.string.imagegen_generated_image_desc),
                contentScale = if (previewRatio == null) ContentScale.Crop else ContentScale.Fit,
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
 * 无图片结果或失败状态的原生提示卡片。
 *
 * @param isError 是否为失败状态
 * @param title 标题
 * @param detail 详情文案
 * @author Joker.X
 */
@Composable
private fun GeneratedImageNoticeCard(isError: Boolean, title: String, detail: String?) {
    AppCard(
        modifier = Modifier.generatedImageCard(),
        cornerRadius = RadiusLarge,
        insideMargin = PaddingValues(SpacePaddingMedium),
    ) {
        AppRow(
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.Top,
        ) {
            CommonIcon(
                resId = if (isError) AiRes.drawable.ic_tabler_exclamation_mark else AiRes.drawable.ic_tabler_photo,
                contentDescription = null,
                size = SizeIconAction,
                tint = if (isError) AppColors.error else AppColors.primary,
            )
            AppColumn(
                modifier = Modifier.weight(1f),
                fillMaxWidth = false,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
            ) {
                AppText(
                    text = title,
                    level = AppTextLevel.SECONDARY,
                    color = if (isError) AppColors.error else AppColors.onSurface,
                )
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
}

/**
 * 生图卡片浅色与深色预览。
 *
 * 覆盖运行中、单图成功、多图与失败四种状态，操作入口全部提供回调以校对完整层级。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun GeneratedImageMessageCardPreview() {
    AppTheme {
        GeneratedImageCardsPreviewColumn {
            GeneratedImageMessageCard(
                activity = previewImageActivity("running", AiToolState.RUNNING, previewImagePayload(count = 1)),
                onSaveImages = {},
                onShareImage = {},
                onEditImage = { _ -> },
            )
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "single",
                    state = AiToolState.SUCCEEDED,
                    payload = previewImagePayload(count = 1, ids = listOf("img_single")),
                ),
                onSaveImages = {},
                onShareImage = {},
                onEditImage = { _ -> },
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
        GeneratedImageCardsPreviewColumn {
            GeneratedImageMessageCard(
                activity = previewImageActivity(
                    key = "multi",
                    state = AiToolState.SUCCEEDED,
                    payload = previewImagePayload(count = 3, ids = listOf("img_a", "img_b", "img_c"), prompt = "雨夜里的霓虹咖啡店，窗边坐着一只橘猫，灯光温暖，电影感构图"),
                ),
                onSaveImages = {},
                onShareImage = {},
                onEditImage = { _ -> },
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

/** 生图卡片预览列：统一背景与留白，模拟消息气泡内边距。 */
@Composable
private fun GeneratedImageCardsPreviewColumn(content: @Composable () -> Unit) {
    AppColumn(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.background)
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceHorizontalMedium),
    ) {
        content()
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
    val widths = listOf(1024, 1600, 1024)
    val heights = listOf(1536, 1200, 1536)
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
