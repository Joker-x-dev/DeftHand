package com.joker.defthand.core.ui.component.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import io.github.suqi8.coui.kmp.theme.LocalContentColor
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import io.github.suqi8.coui.kmp.basic.Text

/**
 * 文本的业务层级。
 *
 * 层级只表达内容在页面中的语义位置，不暴露字号、字重与行高；每级映射到 [AppTextStyles] 的一个令牌，
 * 页面不再自行组合 COUI 文字样式，避免同类文案在不同页面出现字号漂移。
 *
 * @author Joker.X
 */
enum class AppTextLevel {
    /** 页面级主标题，映射到 [AppTextStyles.title2]（COUI displayXS）。 */
    TITLE,

    /** 卡片与对话框主标题，映射到 [AppTextStyles.title3]（COUI headlineM）。 */
    SUBTITLE,

    /** 正文，映射到 [AppTextStyles.body1]（COUI bodyXL）。 */
    BODY,

    /** 次要正文与摘要，映射到 [AppTextStyles.body2]（COUI bodyM）。 */
    SECONDARY,

    /** 说明与运行状态，映射到 [AppTextStyles.footnote1]（COUI bodyS）。 */
    CAPTION,

    /** 标签与最小号说明，映射到 [AppTextStyles.footnote2]（COUI bodyXS）。 */
    LABEL;

    /**
     * 层级对应的文字样式令牌。
     *
     * @return 当前层级映射的 [TextStyle]
     * @author Joker.X
     */
    @Composable
    @ReadOnlyComposable
    fun textStyle(): TextStyle = when (this) {
        TITLE -> AppTextStyles.title2
        SUBTITLE -> AppTextStyles.title3
        BODY -> AppTextStyles.body1
        SECONDARY -> AppTextStyles.body2
        CAPTION -> AppTextStyles.footnote1
        LABEL -> AppTextStyles.footnote2
    }
}

/**
 * 应用统一文本。
 *
 * 文本颜色默认取 [AppColors.onSurface]，与 COUI 主题的主标签色一致；字号与字重由 [level] 决定，
 * 需要非常规样式时通过 [style] 显式覆盖，[style] 优先于 [level]。
 *
 * @param text 文本内容
 * @param modifier 修饰符
 * @param level 文本业务层级，默认 [AppTextLevel.BODY]
 * @param color 文字颜色，默认 [AppColors.onSurface]
 * @param style 显式文字样式，为空时使用 [level] 对应的令牌
 * @param fontWeight 字重覆盖，为空时沿用样式令牌
 * @param textAlign 文本对齐方式，为空时沿用样式令牌
 * @param maxLines 最大行数
 * @param overflow 溢出处理方式
 * @param softWrap 是否允许自动换行
 * @author Joker.X
 */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    level: AppTextLevel = AppTextLevel.BODY,
    color: Color = LocalContentColor.current,
    style: TextStyle? = null,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style ?: level.textStyle(),
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}

/**
 * 应用统一文本，承载带样式的富文本。
 *
 * 富文本内部的 [androidx.compose.ui.text.SpanStyle] 颜色优先于 [color]，段落样式仍由 [level] 或 [style] 决定。
 *
 * @param text 富文本内容
 * @param modifier 修饰符
 * @param level 文本业务层级，默认 [AppTextLevel.BODY]
 * @param color 文字颜色，默认 [AppColors.onSurface]
 * @param style 显式文字样式，为空时使用 [level] 对应的令牌
 * @param fontWeight 字重覆盖，为空时沿用样式令牌
 * @param textAlign 文本对齐方式，为空时沿用样式令牌
 * @param maxLines 最大行数
 * @param overflow 溢出处理方式
 * @param softWrap 是否允许自动换行
 * @author Joker.X
 */
@Composable
fun AppText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    level: AppTextLevel = AppTextLevel.BODY,
    color: Color = LocalContentColor.current,
    style: TextStyle? = null,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style ?: level.textStyle(),
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}

/**
 * 文本层级浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppTextPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            AppText(text = "标题：自动化规则", level = AppTextLevel.TITLE)
            AppText(text = "副标题：执行条件", level = AppTextLevel.SUBTITLE)
            AppText(text = "正文：点击图标进入规则编辑页", level = AppTextLevel.BODY)
            AppText(text = "次要正文：最近一次执行耗时 120ms", level = AppTextLevel.SECONDARY)
            AppText(text = "说明：仅在屏幕点亮时执行", level = AppTextLevel.CAPTION)
            AppText(text = "标签", level = AppTextLevel.LABEL)
            AppText(
                text = "主题色覆盖",
                level = AppTextLevel.BODY,
                color = AppColors.primary,
            )
        }
    }
}
