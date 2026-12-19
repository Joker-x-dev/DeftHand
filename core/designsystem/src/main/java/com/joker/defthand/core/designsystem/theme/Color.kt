package com.joker.defthand.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * COUI 颜色令牌访问入口
 */
object AppColors {
    /**
     * 主色，用于应用中的主要操作和强调内容。
     */
    val primary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.primary

    /**
     * 主色上的文本。
     */
    val onPrimary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.onPrimary

    /**
     * 主色变体，映射到 COUI 主色槽。
     */
    val primaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.primary

    /**
     * 主色变体上的文本，映射到 COUI 彩色填充上的文本槽。
     */
    val onPrimaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelOnColor

    /**
     * 错误色，用于错误反馈和危险状态。
     */
    val error: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.error

    /**
     * 错误色上的文本。
     */
    val onError: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.onError

    /**
     * 错误容器，映射到 COUI 禁用错误色槽。
     */
    val errorContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.errorDisabled

    /**
     * 错误容器上的文本，映射到 COUI 错误文本底色槽。
     */
    val onErrorContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.errorTextBg

    /**
     * 禁用主色，映射到 COUI 禁用色槽。
     */
    val disabledPrimary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 禁用主色上的文本，映射到 COUI 禁用色槽。
     */
    val disabledOnPrimary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 按钮禁用主色，映射到 COUI 禁用色槽。
     */
    val disabledPrimaryButton: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 按钮禁用主色上的文本，映射到 COUI 禁用主按钮文本槽。
     */
    val disabledOnPrimaryButton: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disabledOnPrimaryButton

    /**
     * 滑块禁用主色，映射到 COUI 禁用色槽。
     */
    val disabledPrimarySlider: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 主色容器，映射到 COUI 主题容器槽。
     */
    val primaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.containerTheme

    /**
     * 主色容器上的文本，映射到 COUI 彩色填充上的文本槽。
     */
    val onPrimaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelOnColor

    /**
     * 次要色，COUI 中为主题色透明着色（原 Miuix 灰色槽更名为 materialSecondary）。
     */
    val secondary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondary

    /**
     * 次要色上的文本，映射到 COUI 彩色填充上的文本槽。
     */
    val onSecondary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelOnColor

    /**
     * 次要色变体，COUI 保留同名槽。
     */
    val secondaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondaryVariant

    /**
     * 次要色变体上的文本，映射到 COUI 次级标签槽。
     */
    val onSecondaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelSecondary

    /**
     * 禁用次要色，映射到 COUI 禁用色槽。
     */
    val disabledSecondary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 禁用次要色上的文本，映射到 COUI 禁用色槽。
     */
    val disabledOnSecondary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 禁用次要色变体，COUI 保留同名槽。
     */
    val disabledSecondaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disabledSecondaryVariant

    /**
     * 禁用次要色变体上的文本，映射到 COUI 禁用色槽。
     */
    val disabledOnSecondaryVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disable

    /**
     * 次要色容器，COUI 保留同名槽。
     */
    val secondaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondaryContainer

    /**
     * 次要色容器上的文本，映射到 COUI 主标签槽。
     *
     * 次要色容器是浅色填充，文字取主标签色；彩色填充上的白字由 onPrimary 等槽承担。
     */
    val onSecondaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelPrimary

    /**
     * 次要色容器变体，映射到 COUI 次要色槽。
     */
    val secondaryContainerVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondary

    /**
     * 次要色容器变体上的文本，映射到 COUI 三级标签槽。
     */
    val onSecondaryContainerVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelTertiary

    /**
     * 三级色容器，映射到 COUI 次要色槽。
     */
    val tertiaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondary

    /**
     * 三级色容器上的文本，映射到 COUI 主题文本槽。
     */
    val onTertiaryContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.primaryText

    /**
     * 三级色容器变体，映射到 COUI 次要色槽。
     */
    val tertiaryContainerVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.secondary

    /**
     * 应用背景，映射到 COUI 提升背景槽。
     */
    val background: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.backgroundElevated

    /**
     * 背景上的文本，映射到 COUI 主标签槽。
     */
    val onBackground: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelPrimary

    /**
     * 背景上的次级文本，映射到 COUI 次级标签槽。
     */
    val onBackgroundVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelSecondary

    /**
     * 表面背景，映射到 COUI 卡片背景槽。
     */
    val surface: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.backgroundWithCard

    /**
     * 表面上的文本，映射到 COUI 主标签槽。
     */
    val onSurface: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelPrimary

    /**
     * 表面变体，映射到 COUI 卡片槽。
     */
    val surfaceVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.card

    /**
     * 表面上的次要文本，映射到 COUI 次级标签槽。
     */
    val onSurfaceSecondary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelSecondary

    /**
     * 表面变体上的摘要文本，映射到 COUI 次级标签变体槽。
     */
    val onSurfaceVariantSummary: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelSecondaryVariant

    /**
     * 表面变体上的操作文本，映射到 COUI 三级标签槽。
     */
    val onSurfaceVariantActions: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelTertiary

    /**
     * 禁用状态下的表面文本，映射到 COUI 禁用中性色槽。
     */
    val disabledOnSurface: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.disabledNeutral

    /**
     * 表面容器，映射到 COUI 卡片背景槽。
     */
    val surfaceContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.cardBackground

    /**
     * 表面容器上的文本，映射到 COUI 主标签槽。
     */
    val onSurfaceContainer: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelPrimary

    /**
     * 表面容器上的次级文本，映射到 COUI 次级标签变体槽。
     */
    val onSurfaceContainerVariant: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelSecondaryVariant

    /**
     * 高对比表面容器，映射到 COUI 按压卡片槽。
     */
    val surfaceContainerHigh: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.cardPressed

    /**
     * 高对比表面容器上的文本，映射到 COUI 三级标签槽。
     */
    val onSurfaceContainerHigh: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelTertiary

    /**
     * 最高对比表面容器，COUI 保留同名槽。
     */
    val surfaceContainerHighest: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.surfaceContainerHighest

    /**
     * 最高对比表面容器上的文本，映射到 COUI 主标签槽。
     */
    val onSurfaceContainerHighest: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelPrimary

    /**
     * 轮廓和边框。
     */
    val outline: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.outline

    /**
     * 分隔线，映射到 COUI 分隔线槽。
     */
    val dividerLine: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.divider

    /**
     * 窗口遮罩，映射到 COUI 遮罩槽。
     */
    val windowDimming: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.mask

    /**
     * 滑块关键点，映射到 COUI 彩色填充上的文本槽。
     */
    val sliderKeyPoint: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelOnColor

    /**
     * 滑块关键点前景，映射到 COUI 彩色填充上的文本槽。
     */
    val sliderKeyPointForeground: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.labelOnColor

    /**
     * 滑块背景。
     */
    val sliderBackground: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.sliderBackground

    /**
     * 成功状态色，并入 COUI 官方 success 槽。
     */
    val success: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.success

    /**
     * 成功状态容器，用于执行结果和触发结果的成功标签。
     */
    val successContainer: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF22402F) else Color(0xFFE2F6EB)

    /**
     * 成功状态容器上的文本。
     */
    val onSuccessContainer: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF7DE0AB) else Color(0xFF197245)

    /**
     * 警告状态容器，用于需要用户留意但不阻断流程的标签。
     */
    val warningContainer: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF3D3320) else Color(0xFFFFF5DF)

    /**
     * 警告状态容器上的文本。
     */
    val onWarningContainer: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFFF6D89B) else Color(0xFF84601F)

    /**
     * 规则能力标识色，用于录制、规则和 AI 三种创建方式的能力区分。
     */
    val ruleAccent: Color = Color(0xFF36AD75)

    /**
     * AI 能力标识色，用于录制、规则和 AI 三种创建方式的能力区分。
     */
    val aiAccent: Color = Color(0xFFDD971E)

    /**
     * 能力标识色上的内容。
     */
    val onAccent: Color = Color.White

    /** 主视觉渐变起始色（紫），映射到 COUI 紫色槽。 */
    val gradientViolet: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.violet

    /** 主视觉渐变结束色（青），映射到 COUI 青色槽。 */
    val gradientCyan: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.cyan

    /**
     * 媒体遮罩上的内容色，用于全屏图片预览等深色遮罩层的图标与文字。
     */
    val onMediaOverlay: Color = Color.White

    /**
     * 原 Miuix 灰色次要色（#E5E5E5 / #757575），COUI 中 secondary 已改为主题色透明着色，
     * 灰色用途统一使用本令牌。
     */
    val materialSecondary: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF757575) else Color(0xFFE5E5E5)

    /**
     * 灰色次要色上的文本。
     */
    val onMaterialSecondary: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFFEDEDED) else Color(0xFF1A1A1A)

    /**
     * 对话底部极光的蓝色光团，用于空态与欢迎区的氛围背景。
     *
     * 深色下取低明度蓝，避免光团压过正文；浅色下取高明度蓝，保持轻盈。
     */
    val auroraBlue: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF2E4B8F) else Color(0xFFB7CCFF)

    /**
     * 对话底部极光的粉色光团，用于空态与欢迎区的氛围背景。
     */
    val auroraPink: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF5E3A66) else Color(0xFFFFC4D8)

    /**
     * 对话底部极光的橙黄色光团，用于空态与欢迎区的氛围背景。
     */
    val auroraPeach: Color @Composable @ReadOnlyComposable
        get() = if (isInDarkTheme()) Color(0xFF6E5636) else Color(0xFFFFE0B8)

    /**
     * 文本输入错误色，映射到 COUI 错误文本底色槽。
     */
    val textFieldError: Color @Composable @ReadOnlyComposable get() = COUITheme.colorScheme.errorTextBg
}
