package com.joker.defthand.core.ui.component.floating

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import io.github.suqi8.coui.kmp.basic.ButtonMaterial
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TextButtonColors

/**
 * 将半透明卡片叠在主题页面底色上，避免悬浮窗下方的内容影响对比度。
 * @return 不透明的悬浮窗底色
 */
@Composable
fun floatingSurfaceColor(): Color =
    AppColors.surfaceContainer.compositeOver(AppColors.surface.copy(alpha = 1f))

/** 悬浮窗操作的视觉层级。 */
enum class FloatingButtonTone {
    /** 推进流程的主要操作。 */
    Primary,
    /** 返回、取消等辅助操作。 */
    Secondary,
    /** 删除或停止。 */
    Danger,
}

/**
 * 按相对亮度校正颜色，保留原主题色相，保证实色按钮文字与底色的对比度。
 * @param color 待校正的主题色
 * @param against 保持不变的另一种颜色
 * @return 达到 4.5:1 对比度的颜色
 */
internal fun readableFloatingColor(color: Color, against: Color): Color {
    val background = against.luminance() + 0.05f
    val ratio = (color.luminance() + 0.05f) / background
    if (ratio >= 4.5f || ratio <= 1f / 4.5f) return color
    val end = if (background * background > 0.0525f) Color.Black else Color.White
    var lower = 0f
    var upper = 1f
    repeat(8) {
        val fraction = (lower + upper) / 2
        val candidate = (lerp(color, end, fraction).luminance() + 0.05f) / background
        if (candidate >= 4.5f || candidate <= 1f / 4.5f) upper = fraction else lower = fraction
    }
    return lerp(color, end, upper)
}

/**
 * 悬浮窗实色按钮。相同的触控高度和内边距适用于横排双按钮和整行操作。
 * @param text 操作文案
 * @param onClick 点击事件
 * @param modifier 布局修饰符
 * @param enabled 当前能否执行
 * @param tone 操作层级
 */
@Composable
fun AppFloatingButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: FloatingButtonTone = FloatingButtonTone.Primary,
) {
    val surface = floatingSurfaceColor()
    val ink = AppColors.onSurface.copy(alpha = 1f)
    val primary = AppColors.primary.copy(alpha = 1f)
    val onPrimary = AppColors.onPrimary.copy(alpha = 1f)
    val danger = AppColors.error.copy(alpha = 1f)
    val colors = remember(surface, ink, primary, onPrimary, danger, tone) {
        val secondary = lerp(surface, ink, 0.13f)
        val disabled = lerp(surface, ink, 0.08f)
        val fill = when (tone) {
            FloatingButtonTone.Primary -> readableFloatingColor(primary, onPrimary)
            FloatingButtonTone.Secondary -> secondary
            FloatingButtonTone.Danger -> lerp(surface, danger, 0.14f)
        }
        TextButtonColors(
            color = fill,
            textColor = when (tone) {
                FloatingButtonTone.Primary -> onPrimary
                FloatingButtonTone.Secondary -> readableFloatingColor(ink, fill)
                FloatingButtonTone.Danger -> readableFloatingColor(danger, fill)
            },
            disabledColor = disabled,
            disabledTextColor = readableFloatingColor(lerp(surface, ink, 0.5f), disabled),
        )
    }
    TextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = colors,
        textStyle = AppTextStyles.subtitle,
        minWidth = SizeIconButton,
        minHeight = SizeIconButton,
        insideMargin = PaddingValues(horizontal = SpaceHorizontalMedium),
        material = ButtonMaterial.None,
        materialBackdrop = false,
    )
}
