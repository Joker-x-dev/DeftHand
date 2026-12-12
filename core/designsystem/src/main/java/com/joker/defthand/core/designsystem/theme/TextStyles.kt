package com.joker.defthand.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * COUI 文字样式访问入口
 */
object AppTextStyles {
    /**
     * 主文本样式，映射到 COUI bodyXL。
     */
    val main: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyXL

    /**
     * 段落样式，映射到 COUI bodyL。
     */
    val paragraph: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyL

    /**
     * 一级正文样式，与 main 同义，映射到 COUI bodyXL。
     */
    val body1: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyXL

    /**
     * 二级正文样式，映射到 COUI bodyM。
     */
    val body2: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyM

    /**
     * 按钮文本样式，映射到 COUI buttonL。
     */
    val button: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.buttonL

    /**
     * 一级脚注样式，映射到 COUI bodyS。
     */
    val footnote1: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyS

    /**
     * 二级脚注样式，映射到 COUI bodyXS。
     */
    val footnote2: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.bodyXS

    /**
     * 一级标题样式，映射到 COUI displayS。
     */
    val title1: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.displayS

    /**
     * 二级标题样式，映射到 COUI displayXS。
     */
    val title2: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.displayXS

    /**
     * 三级标题样式，映射到 COUI headlineM。
     */
    val title3: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.headlineM

    /**
     * 四级标题样式，映射到 COUI headlineS。
     */
    val title4: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.headlineS

    /**
     * 一级标题栏样式，映射到 COUI headlineXS。
     */
    val headline1: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.headlineXS

    /**
     * 二级标题栏样式，映射到 COUI headlineXS。
     */
    val headline2: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.headlineXS

    /**
     * 副标题样式，映射到 COUI buttonM。
     */
    val subtitle: TextStyle @Composable @ReadOnlyComposable get() = COUITheme.textStyles.buttonM
}
