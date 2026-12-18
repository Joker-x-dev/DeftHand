package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.SizeChatImageMaxWidth
import com.joker.defthand.core.designsystem.theme.SizeChatImagePreviewHeight
import com.joker.defthand.core.designsystem.theme.SizeChatImageThumbnailHeight
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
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
 * 媒体统一限制在紧凑的预览高度内；操作区使用原生文本按钮，保存为主操作，分享与改图为次级操作，
 * 提示词作为补充信息折叠在卡片底部。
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
    val openPreview: (Int) -> Unit = { index -> CommonNavigator.toImageViewer(images = imagePaths, initialIndex = index) }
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
        }
        if (payload.images.size == 1) {
            GeneratedImageTile(
                filePath = payload.images.first().filePath,
                modifier = Modifier
                    .padding(top = SpaceVerticalSmall)
                    .fillMaxWidth()
                    .height(SizeChatImagePreviewHeight),
                onClick = { openPreview(0) },
            )
        } else {
            AppColumn(
                modifier = Modifier.padding(top = SpaceVerticalSmall),
                verticalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                payload.images.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                        rowItems.forEachIndexed { colIdx, item ->
                            GeneratedImageTile(
                                filePath = item.filePath,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(SizeChatImageThumbnailHeight),
                                onClick = { openPreview(rowIdx * 2 + colIdx) },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        // 保存为主操作，分享与改图为次级操作；窄屏或大字体时允许自动换行。
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SpaceVerticalSmall),
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AppTextButton(
                text = if (payload.images.size > 1) {
                    stringResource(ImplRes.string.imagegen_card_save_all)
                } else {
                    stringResource(ImplRes.string.imagegen_card_action_save)
                },
                onClick = { onSaveImages(imagePaths) },
                // 覆盖原生大按钮的最小宽度，保持卡片内操作紧凑并保留按钮默认高度与按压反馈。
                modifier = Modifier.widthIn(min = SpaceHorizontalLarge),
                tone = AppTextButtonTone.FILLED,
            )
            AppTextButton(
                text = stringResource(ImplRes.string.imagegen_card_action_share),
                onClick = { onShareImage(imagePaths.first()) },
                modifier = Modifier.widthIn(min = SpaceHorizontalLarge),
                tone = AppTextButtonTone.BORDERLESS,
            )
            if (onEditImage != null) {
                AppTextButton(
                    text = stringResource(ImplRes.string.imagegen_card_action_edit),
                    onClick = { onEditImage(imagePaths.first()) },
                    modifier = Modifier.widthIn(min = SpaceHorizontalLarge),
                    tone = AppTextButtonTone.BORDERLESS,
                )
            }
        }
        if (payload.prompt.isNotBlank()) {
            AppRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = SpaceVerticalXSmall)
                    .clickable { promptExpanded = !promptExpanded },
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                CommonIcon(
                    resId = if (promptExpanded) CoreRes.drawable.ic_tabler_chevron_down else CoreRes.drawable.ic_tabler_chevron_right,
                    contentDescription = null,
                    size = SizeIconCompact,
                    tint = AppColors.onSurfaceVariantSummary,
                )
                AppText(
                    text = stringResource(ImplRes.string.imagegen_card_prompt_label),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }
            if (promptExpanded) {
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
        }
    }
}

/**
 * 单张生成图片瓦片。
 *
 * 负责图片解码展示、缺失占位与大图预览点击；尺寸与布局由调用方约束。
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
