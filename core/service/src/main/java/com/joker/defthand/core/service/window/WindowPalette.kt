package com.joker.defthand.core.service.window

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.designsystem.theme.AppColors

/**
 * 悬浮窗配色。
 *
 * 悬浮窗是覆盖在别的应用之上的独立深色玻璃面板，不跟随应用浅色/深色主题，
 * 因此按参考实现的固定深色取值；强调色统一读取应用主题主色，只换主题色不换观感。
 *
 * 规则、录制与后续模块的全部悬浮窗共用本配色，窗口之间不各自维护一套取值。
 *
 * @author Joker.X
 */
object WindowPalette {

    /** 面板背景色。 */
    val surface: Color = Color(0xFF161E27)

    /** 标题栏与左栏的更深背景色。 */
    val surfaceDeep: Color = Color(0xFF0D131A)

    /** 主文字色。 */
    val onSurface: Color = Color.White

    /** 次要文字色。 */
    val onSurfaceSecondary: Color = Color(0xFF9CA3AF)

    /** 边框色。 */
    val border: Color = Color(0x14FFFFFF)

    /** 卡片背景色。 */
    val card: Color = Color(0x1AFFFFFF)

    /** 开关关闭态背景色。 */
    val switchTrackOff: Color = Color(0xFF374151)

    /** 滑块未激活轨道色。 */
    val sliderTrackInactive: Color = Color(0x1AFFFFFF)

    /** 数字进步器按钮背景色。 */
    val stepperButton: Color = Color(0x0DFFFFFF)

    /** 悬浮窗遮罩色，用于压暗背后的应用内容。 */
    val scrim: Color = Color(0x3D000000)

    /** 危险操作色。 */
    val danger: Color = Color(0xFFEF4444)

    /** 成功/完成色，用于任务完成提示。 */
    val success: Color = Color(0xFF34D399)

    /** 炫光辅助色：紫。 */
    val glowViolet: Color = Color(0xFF8B5CF6)

    /** 炫光辅助色：粉。 */
    val glowPink: Color = Color(0xFFEC4899)

    /** 灵动岛（AI 顶部悬浮窗）背景：纯黑胶囊/卡片。 */
    val islandSurface: Color = Color(0xFF000000)
}

/**
 * 悬浮窗强调色。
 *
 * 直接取应用主题主色，实现「只改主题色」。
 *
 * @return 强调色
 * @author Joker.X
 */
@Composable
fun windowAccent(): Color = AppColors.primary

/**
 * 悬浮窗强调色上的内容色。
 *
 * @return 内容色
 * @author Joker.X
 */
@Composable
fun windowOnAccent(): Color = AppColors.onPrimary

/**
 * 灵动岛强调色。
 *
 * 跟随应用主题主色，保证灵动岛与页面配色一致。
 *
 * @return 强调色
 * @author Joker.X
 */
@Composable
fun windowIslandAccent(): Color = AppColors.primary

/**
 * 灵动岛强调容器色。
 *
 * 主题主色的浅色容器，用于 Logo 背景等。
 *
 * @return 强调容器色
 * @author Joker.X
 */
@Composable
fun windowIslandAccentContainer(): Color = AppColors.primaryContainer

/**
 * 灵动岛强调色上的内容色。
 *
 * @return 内容色
 * @author Joker.X
 */
@Composable
fun windowOnIslandAccent(): Color = AppColors.onPrimary
