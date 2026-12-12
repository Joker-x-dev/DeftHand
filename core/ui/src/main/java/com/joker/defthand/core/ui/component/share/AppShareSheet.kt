package com.joker.defthand.core.ui.component.share

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceEvenlyRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.share.AppShareTarget
import com.joker.defthand.core.ui.share.AppShareUtils

/**
 * 分享应用弹层。
 *
 * 使用应用自定义底部弹层承载分享入口，不直接唤起系统分享面板：
 * 弹层只展示渠道图标网格，渠道图标带依次浮现的入场动画，
 * 选择渠道后弹层先关闭再按渠道分发分享文案。
 *
 * @author Joker.X
 */
object AppShareSheet {

    /**
     * 展示分享应用弹层。
     *
     * @author Joker.X
     */
    fun show() {
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(R.string.share_app_title),
            options = AppSheetOptions(
                // 内容自带左右边距，弹层不再叠加外框留白。
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            content = { AppShareSheetContent() },
        )
    }
}

/** 每行展示的渠道数量。 */
private const val TARGETS_PER_ROW = 5

/** 图标入场动画时长，单位毫秒。 */
private const val ICON_ANIMATION_DURATION = 300

/** 相邻图标入场动画的间隔，单位毫秒。 */
private const val ICON_ANIMATION_DELAY_STEP = 60

/** 图标入场时的垂直偏移，单位 dp。 */
private const val ICON_ANIMATION_OFFSET_Y = 24

/**
 * 分享应用弹层内容。
 *
 * 分享文案由 [AppShareUtils.buildShareText] 在分发时构建，弹层只负责渠道选择。
 *
 * @author Joker.X
 */
@Composable
private fun AppShareSheetContent() {
    val context = LocalContext.current
    AppShareSheetScreen(
        onTargetClick = { target ->
            // 先关闭弹层再分发，从渠道应用返回时不再残留弹层。
            AppBottomSheetState.hide()
            shareToTarget(context, target)
        },
    )
}

/**
 * 分享应用弹层骨架。
 *
 * @param onTargetClick 渠道点击回调
 * @author Joker.X
 */
@Composable
internal fun AppShareSheetScreen(
    onTargetClick: (AppShareTarget) -> Unit = {},
) {
    // 图标入场动画触发状态，进入组合后开始依次浮现。
    var animationVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animationVisible = true }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalMedium)
            .padding(
                top = SpaceVerticalSmall,
                bottom = sheetBottomSpace() + SpaceVerticalMedium,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        // 渠道网格每行五个，按全局索引依次延迟浮现。
        AppShareTarget.entries.withIndex().chunked(TARGETS_PER_ROW).forEach { rowTargets ->
            SpaceEvenlyRow {
                rowTargets.forEach { (targetIndex, target) ->
                    val alpha by animateFloatAsState(
                        targetValue = if (animationVisible) 1f else 0f,
                        animationSpec = tween(
                            durationMillis = ICON_ANIMATION_DURATION,
                            delayMillis = targetIndex * ICON_ANIMATION_DELAY_STEP,
                        ),
                        label = "share_target_alpha_$targetIndex",
                    )
                    val offsetY by animateFloatAsState(
                        targetValue = if (animationVisible) 0f else ICON_ANIMATION_OFFSET_Y.toFloat(),
                        animationSpec = tween(
                            durationMillis = ICON_ANIMATION_DURATION,
                            delayMillis = targetIndex * ICON_ANIMATION_DELAY_STEP,
                        ),
                        label = "share_target_offset_$targetIndex",
                    )
                    AppShareTargetItem(
                        target = target,
                        onClick = { onTargetClick(target) },
                        modifier = Modifier.graphicsLayer {
                            this.alpha = alpha
                            this.translationY = offsetY
                        },
                    )
                }
            }
        }
    }
}

/**
 * 单个分享渠道入口。
 *
 * 圆形品牌色底承载白色单色图标，下方展示渠道名称；图标点击区域独立，避免误触相邻渠道。
 *
 * @param target 分享渠道
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun AppShareTargetItem(
    target: AppShareTarget,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(target.labelRes)
    Column(
        modifier = modifier.padding(
            horizontal = SpaceHorizontalSmall,
            vertical = SpaceVerticalSmall,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(target.brandColor)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(target.iconRes),
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp),
            )
        }
        AppText(
            text = label,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 按渠道分发分享动作。
 *
 * 定向渠道、短信、复制与系统面板的差异全部收敛在 [AppShareUtils.shareToTarget]，
 * 弹层只负责把选中的渠道透传下去。
 *
 * @param context 应用上下文
 * @param target 分享渠道
 * @author Joker.X
 */
private fun shareToTarget(context: Context, target: AppShareTarget) {
    AppShareUtils.shareToTarget(context, target)
}

/**
 * 分享应用弹层浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppShareSheetPreview() {
    AppTheme {
        AppShareSheetScreen()
    }
}
