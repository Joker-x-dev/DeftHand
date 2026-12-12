package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.image.rememberDataUrlImage
import com.joker.defthand.core.ui.component.image.sharedElementImage
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.common.api.image.imagePreviewSharedElementKey
import com.joker.defthand.feature.common.api.navigation.CommonNavigator

/**
 * 用户消息的图片区域。
 *
 * 图片独立于文字气泡右对齐排布：单图按原图比例自适应尺寸，多图采用紧凑圆角图组，
 * 超过两张时横向滚动；点击进入全屏预览。
 *
 * @param images 图片 data URL 列表
 * @param sharedElementKeyPrefix 共享元素键前缀，与查看页按下标生成同一组键
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun UserMessageImages(
    images: List<String>,
    sharedElementKeyPrefix: String? = null,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    if (images.size == 1) {
        val bitmap = rememberDataUrlImage(images[0]) ?: return
        val rawRatio = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val ratio = rawRatio.coerceIn(MinImageAspectRatio, MaxImageAspectRatio)
        val maxWidth = if (ratio > WideImageRatio) SingleWideImageWidth else SingleImageWidth
        val (width, height) = if (maxWidth / ratio <= SingleImageMaxHeight) {
            maxWidth to (maxWidth / ratio)
        } else {
            (SingleImageMaxHeight * ratio) to SingleImageMaxHeight
        }
        UserMessageImageCard(
            bitmap = bitmap,
            width = width,
            height = height,
            shape = ShapeLarge,
            images = images,
            index = 0,
            sharedElementKeyPrefix = sharedElementKeyPrefix,
            modifier = modifier,
        )
        return
    }
    val twoUp = images.size == 2
    val cardWidth = if (twoUp) MultiImageTwoUpWidth else MultiImageWidth
    val cardHeight = if (twoUp) MultiImageTwoUpHeight else MultiImageHeight
    val rowModifier = if (images.size > 2) {
        Modifier
            .widthIn(max = MultiImageRowMaxWidth)
            .horizontalScroll(rememberScrollState())
    } else {
        Modifier
    }
    Row(
        modifier = modifier.then(rowModifier),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        images.forEachIndexed { index, dataUrl ->
            val bitmap = rememberDataUrlImage(dataUrl) ?: return@forEachIndexed
            UserMessageImageCard(
                bitmap = bitmap,
                width = cardWidth,
                height = cardHeight,
                shape = ShapeMedium,
                images = images,
                index = index,
                sharedElementKeyPrefix = sharedElementKeyPrefix,
            )
        }
    }
}

/**
 * 单张用户图片卡片。
 *
 * @param bitmap 已解码位图
 * @param width 卡片宽度
 * @param height 卡片高度
 * @param shape 圆角形状
 * @param images 同一消息的图片列表，供全屏预览切换
 * @param index 当前图片下标
 * @param sharedElementKeyPrefix 共享元素键前缀，与查看页按下标生成同一组键
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun UserMessageImageCard(
    bitmap: ImageBitmap,
    width: Dp,
    height: Dp,
    shape: Shape,
    images: List<String>,
    index: Int,
    sharedElementKeyPrefix: String? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            // 与查看页使用同一份键，打开查看页时图片从缩略图位置展开。
            .sharedElementImage(
                key = sharedElementKeyPrefix?.let { prefix ->
                    imagePreviewSharedElementKey(prefix = prefix, index = index)
                },
                animatedContentScope = LocalNavAnimatedContentScope.current,
            )
            .clip(shape)
            .background(AppColors.surfaceContainer)
            .border(
                width = SpaceDivider,
                color = AppColors.outline.copy(alpha = 0.55f),
                shape = shape,
            )
            .clickable {
                // 公共图片查看页负责缩放、多图切换与下拉关闭。
                CommonNavigator.toImageViewer(
                    images = images,
                    initialIndex = index,
                    sharedElementKeyPrefix = sharedElementKeyPrefix,
                )
            },
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = stringResource(ImplRes.string.ai_chat_view_image),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 对话图片共享元素键前缀，按消息标识与图片下标区分。 */
internal const val AiChatImageSharedElementPrefix = "ai_chat_image_"

/** 单图长宽比下限，极窄长图不再继续拉长。 */
private const val MinImageAspectRatio = 0.54f

/** 单图长宽比上限，极宽图不再继续拉宽。 */
private const val MaxImageAspectRatio = 1.85f

/** 超过该比例视为横图，使用更宽的尺寸上限。 */
private const val WideImageRatio = 1.15f

/** 单张竖图宽度上限。 */
private val SingleImageWidth = 176.dp

/** 单张横图宽度上限。 */
private val SingleWideImageWidth = 204.dp

/** 单张图片高度上限。 */
private val SingleImageMaxHeight = 216.dp

/** 两张图片时单卡宽度。 */
private val MultiImageTwoUpWidth = 118.dp

/** 三张及以上图片时单卡宽度。 */
private val MultiImageWidth = 98.dp

/** 两张图片时单卡高度。 */
private val MultiImageTwoUpHeight = 148.dp

/** 三张及以上图片时单卡高度。 */
private val MultiImageHeight = 124.dp

/** 多图横向滚动区域的宽度上限。 */
private val MultiImageRowMaxWidth = 316.dp

/**
 * 用户图片区域的浅色与深色预览。
 *
 * 预览使用 1x1 纯色图片占位，只验证单图与双图排版，不发起真实图片读取。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun UserMessageImagesPreview() {
    AppTheme {
        Column(
            modifier = Modifier.padding(SpaceVerticalMedium),
            horizontalAlignment = Alignment.End,
        ) {
            UserMessageImages(images = listOf(PREVIEW_IMAGE))
            VS()
            UserMessageImages(images = listOf(PREVIEW_IMAGE, PREVIEW_IMAGE))
        }
    }
}

/** 预览用 1x1 图片 data URL。 */
private const val PREVIEW_IMAGE =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
