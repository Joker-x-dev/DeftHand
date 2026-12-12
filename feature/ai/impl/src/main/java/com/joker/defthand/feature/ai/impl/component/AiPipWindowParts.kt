package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiPipRes
import io.github.suqi8.coui.kmp.squircle.squircleClip

/**
 * 小窗内的叶子组件。
 *
 * 包含收起态应用图标、四角缩放手柄与胶囊控制条上的图标按钮；
 * 这些组件只负责自身绘制与手势，状态由窗口内容层持有。
 *
 * @author Joker.X
 */

/**
 * 收起态的应用图标。
 *
 * @param packageName 目标应用包名
 * @author Joker.X
 */
@Composable
internal fun AppIcon(packageName: String?) {
    val icon = remember(packageName) {
        packageName?.let { pkg ->
            runCatching {
                AppRuntimeContext.application.packageManager
                    .getApplicationIcon(pkg)
                    .toBitmap(96, 96)
            }.getOrNull()
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(43.dp)
                    // 平滑圆角裁剪：关闭平滑圆角时自动回退为圆弧圆角。
                    .squircleClip(cornerRadius = 12.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
                    .clip(CircleShape)
                    .background(AppColors.onSurfaceVariantSummary),
            )
        }
    }
}

/**
 * 控制条上的图标按钮。
 *
 * 触控区为 28dp 见方，圆角为整圆的半角，视觉上只呈现图标本身，
 * 让胶囊在有限宽度内排下四个操作。
 *
 * @param painter 图标
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun PanelIconButton(
    painter: Painter,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
            .clip(RoundedCornerShape(percent = 50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painter,
            contentDescription = contentDescription,
            size = SizeIconAction,
            tint = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 四角缩放手柄。
 *
 * 只保留触控区域，不绘制可见图形；拖动量按对角线方向换算成缩放增量，
 * 横纵位移取平均，斜向拖动与单轴拖动的手感一致。
 *
 * @param modifier 由调用方提供的定位修饰符
 * @param signX 横向方向系数，往放大方向为正
 * @param signY 纵向方向系数，往放大方向为正
 * @param onStart 拖动开始回调
 * @param onDrag 拖动回调，参数为换算前的像素位移
 * @param onEnd 拖动结束回调
 * @author Joker.X
 */
@Composable
internal fun ResizeHandle(
    modifier: Modifier,
    signX: Float,
    signY: Float,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .pointerInput(signX, signY) {
                detectDragGestures(
                    onDragStart = { onStart() },
                    onDragEnd = onEnd,
                    onDragCancel = onEnd,
                ) { change, dragAmount ->
                    change.consume()
                    onDrag((dragAmount.x * signX + dragAmount.y * signY) / 2f)
                }
            },
    )
}

/** 收起态应用图标浅色预览。 */
@ComponentPreview
@Composable
private fun AppIconPreview() {
    AppTheme { Box(Modifier.size(52.dp)) { AppIcon(packageName = null) } }
}

/** 收起态应用图标深色预览。 */
@ComponentPreviewDark
@Composable
private fun AppIconPreviewDark() {
    AppTheme(darkTheme = true) { Box(Modifier.size(52.dp)) { AppIcon(packageName = null) } }
}

/** 胶囊控制条按钮浅色预览。 */
@ComponentPreview
@Composable
private fun PanelIconButtonPreview() {
    AppTheme {
        Row(
            modifier = Modifier.background(AppColors.surfaceContainer),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_arrows_diagonal_minimize), "") {}
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_window_minimize), "") {}
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_refresh), "") {}
            PanelIconButton(painterResource(CoreRes.drawable.ic_tabler_x), "") {}
        }
    }
}

/** 胶囊控制条按钮深色预览。 */
@ComponentPreviewDark
@Composable
private fun PanelIconButtonPreviewDark() {
    AppTheme(darkTheme = true) {
        Row(
            modifier = Modifier.background(AppColors.surfaceContainer),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_arrows_diagonal_minimize), "") {}
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_window_minimize), "") {}
            PanelIconButton(painterResource(AiPipRes.drawable.ic_tabler_refresh), "") {}
            PanelIconButton(painterResource(CoreRes.drawable.ic_tabler_x), "") {}
        }
    }
}

/** 四角缩放手柄浅色预览。 */
@ComponentPreview
@Composable
private fun ResizeHandlePreview() {
    AppTheme {
        Box(Modifier.size(64.dp).background(AppColors.surfaceContainer)) {
            ResizeHandle(modifier = Modifier, signX = 1f, signY = 1f, onStart = {}, onDrag = {}, onEnd = {})
        }
    }
}

/** 四角缩放手柄深色预览。 */
@ComponentPreviewDark
@Composable
private fun ResizeHandlePreviewDark() {
    AppTheme(darkTheme = true) {
        Box(Modifier.size(64.dp).background(AppColors.surfaceContainer)) {
            ResizeHandle(modifier = Modifier, signX = 1f, signY = 1f, onStart = {}, onDrag = {}, onEnd = {})
        }
    }
}
