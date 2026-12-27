package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXXLarge
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.image.sharedElementImage
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.common.api.image.ImagePreview

/** 截图缩略图宽度。 */
private val ThumbnailWidth = SpaceHorizontalXXLarge * 3

/** 截图缩略图高度：与竖屏截图比例一致。 */
private val ThumbnailHeight = ThumbnailWidth * 1.75f

/** 折叠过渡毫秒数。 */
private const val FOLD_MILLIS = 220

/** 折叠过渡的高度动画规格。 */
private val FoldSizeSpec: FiniteAnimationSpec<IntSize> =
    tween(durationMillis = FOLD_MILLIS, easing = FastOutSlowInEasing)

/** 折叠过渡的透明度动画规格。 */
private val FoldFadeSpec: FiniteAnimationSpec<Float> = tween(durationMillis = FOLD_MILLIS)

/**
 * 步骤状态标签。
 *
 * 成功只显示「生效」；失败显示「出错 · 错误码」，错误码过长时只显示「出错」。
 *
 * @param success 是否成功，未知时按进行中展示
 * @param code 错误码
 * @author Joker.X
 */
@Composable
internal fun StepStatusChip(success: Boolean?, code: String?) {
    val container = when (success) {
        true -> AppColors.successContainer
        false -> AppColors.errorContainer
        null -> AppColors.surfaceContainerHigh
    }
    val content = when (success) {
        true -> AppColors.onSuccessContainer
        false -> AppColors.onErrorContainer
        null -> AppColors.onSurfaceVariantSummary
    }
    val label = when (success) {
        true -> stringResource(AiRes.string.ai_process_step_ok)
        false -> if (!code.isNullOrBlank() && code.length <= ERROR_CODE_MAX_CHARS) {
            stringResource(AiRes.string.ai_process_step_failed_code, code)
        } else {
            stringResource(AiRes.string.ai_process_step_failed)
        }
        null -> stringResource(AiRes.string.ai_process_step_running)
    }
    Box(
        modifier = Modifier
            .clip(ShapeSmall)
            .background(container)
            .padding(horizontal = SpaceHorizontalSmall, vertical = 2.dp),
    ) {
        AppText(text = label, level = AppTextLevel.LABEL, color = content)
    }
}

/**
 * 短的耗时标签。
 *
 * @param text 标签文本
 * @author Joker.X
 */
@Composable
internal fun MetaChip(text: String) {
    Box(
        modifier = Modifier
            .clip(ShapeSmall)
            .background(AppColors.surfaceContainerHigh)
            .padding(horizontal = SpaceHorizontalSmall, vertical = 2.dp),
    ) {
        AppText(text = text, level = AppTextLevel.LABEL, color = AppColors.onSurfaceVariantSummary)
    }
}

/**
 * 步骤截图小节。
 *
 * 默认收起为一行入口，展开后显示缩略图，点击缩略图查看原图。
 *
 * @param file 截图文件
 * @param onPreview 查看原图回调
 * @param modifier 外部修饰
 * @author Joker.X
 */
@Composable
internal fun StepScreenshotSection(
    file: java.io.File,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(file.absolutePath) { mutableStateOf(false) }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(ShapeSmall)
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(
                text = stringResource(AiRes.string.ai_process_step_screenshot),
                level = AppTextLevel.LABEL,
                color = AppColors.primary,
            )
            FoldChevron(expanded = expanded)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = FoldSizeSpec) + fadeIn(animationSpec = FoldFadeSpec),
            exit = shrinkVertically(animationSpec = FoldSizeSpec) + fadeOut(animationSpec = FoldFadeSpec),
        ) {
            Column {
                VXS()
                StepThumbnail(file = file, onClick = onPreview)
            }
        }
    }
}

/**
 * 步骤截图缩略图。
 *
 * 点击后查看原图；文件损坏或无权限时静默隐藏。
 *
 * @param file 截图文件
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun StepThumbnail(file: java.io.File, onClick: () -> Unit) {
    val bitmap = remember(file) {
        runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }
    if (bitmap == null) return
    Box(
        modifier = Modifier
            .width(ThumbnailWidth)
            .height(ThumbnailHeight)
            .sharedElementImage(stepImagePreview(file).key, RadiusSmall)
            .clip(ShapeSmall)
            .background(AppColors.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(AiRes.string.ai_process_step_screenshot),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 折叠指示箭头。
 *
 * @param expanded 是否展开
 * @author Joker.X
 */
@Composable
internal fun FoldChevron(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = FOLD_MILLIS, easing = FastOutSlowInEasing),
        label = "step-fold-chevron",
    )
    CommonIcon(
        painter = painterResource(CoreRes.drawable.ic_tabler_chevron_down),
        size = SizeIconInline,
        tint = AppColors.primary,
        modifier = Modifier.rotate(rotation),
    )
}

/** 错误码标签最多容纳的字符数。 */
private const val ERROR_CODE_MAX_CHARS = 18

/**
 * 步骤装饰组件浅色/深色预览。
 *
 * 覆盖成功、失败、进行中三种状态标签，以及元信息标签与折叠箭头。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ProcessStepChromePreview() {
    AppTheme {
        Column(modifier = Modifier.padding(SpaceHorizontalSmall)) {
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                StepStatusChip(success = true, code = null)
                StepStatusChip(success = false, code = "E_NO_NODE")
                StepStatusChip(success = null, code = null)
            }
            VXS()
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                MetaChip(text = "tap_element")
                MetaChip(text = "1.2 秒")
                MetaChip(text = "1,204 token")
            }
            VXS()
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                FoldChevron(expanded = false)
                FoldChevron(expanded = true)
            }
        }
    }
}

/**
 * 以截图文件标识同一执行步骤的预览来源。
 * @param file 步骤截图
 * @return 单张截图的预览绑定
 */
internal fun stepImagePreview(file: java.io.File): ImagePreview =
    ImagePreview(listOf(file.absolutePath), "step:${file.absolutePath}")
