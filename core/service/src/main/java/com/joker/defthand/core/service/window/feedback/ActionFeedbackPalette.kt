package com.joker.defthand.core.service.window.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.service.window.WindowPalette

/**
 * 操作反馈配色。
 *
 * 各模式共用同一套形状与节奏，只有配色不同：
 * 三个颜色相同时即为单色风格，不同时沿渐变过渡到次色。
 *
 * @param accent 主色，用于扩散环起点、中心点描边与滑动路径起点
 * @param accentMid 过渡色，用于光晕中段与渐变中段
 * @param accentAlt 次色，用于扩散环终点与滑动路径终点
 * @param onAccent 压在主色之上的内容色，用于中心点实心与编号徽标文字
 * @author Joker.X
 */
data class ActionFeedbackPalette(
    val accent: Color,
    val accentMid: Color,
    val accentAlt: Color,
    val onAccent: Color,
)

/**
 * 规则、录制以及后续连点器共用的单色配色。
 *
 * 取主题主色作为唯一颜色，视觉上克制、准确，不与目标应用自身的强调色冲突。
 *
 * @return 单色操作反馈配色
 * @author Joker.X
 */
@Composable
fun ruleFeedbackPalette(): ActionFeedbackPalette {
    val accent = AppColors.primary
    val onAccent = AppColors.onPrimary
    return remember(accent, onAccent) {
        ActionFeedbackPalette(accent, accent, accent, onAccent)
    }
}

/**
 * AI 专用的能量配色。
 *
 * 由主题主色过渡到紫与粉，与 AI 侧边缘炫光使用同一组颜色，
 * 让用户能一眼区分「AI 正在操作」与「规则/录制正在操作」。
 *
 * @return AI 操作反馈配色
 * @author Joker.X
 */
@Composable
fun aiFeedbackPalette(): ActionFeedbackPalette {
    val accent = AppColors.primary
    val onAccent = AppColors.onPrimary
    return remember(accent, onAccent) {
        ActionFeedbackPalette(
            accent = accent,
            accentMid = WindowPalette.glowViolet,
            accentAlt = WindowPalette.glowPink,
            onAccent = onAccent,
        )
    }
}
