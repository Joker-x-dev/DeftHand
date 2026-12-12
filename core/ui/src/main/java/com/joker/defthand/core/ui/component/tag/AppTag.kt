package com.joker.defthand.core.ui.component.tag

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.squircleShape
import io.github.suqi8.coui.kmp.basic.TagView
import io.github.suqi8.coui.kmp.basic.TagViewColors
import io.github.suqi8.coui.kmp.basic.TagViewDefaults

/**
 * 标签语义色调。
 *
 * 每种色调映射到一组项目语义容器色与容器内文字色，调用方按业务含义选择色调即可获得统一配色；
 * 需要单次定制时直接传 [AppTag] 的 `containerColor` / `contentColor`，显式颜色优先于色调。
 *
 * @author Joker.X
 */
enum class AppTagTone {
    /**
     * 中性色调：灰底容器，用于方案类型、来源等无强语义的短文本。
     */
    NEUTRAL,

    /**
     * 主色调：主题主色容器，用于需要强调的标签。
     */
    PRIMARY,

    /**
     * 成功色调：成功态容器，用于校验通过、执行成功等正向结果。
     */
    SUCCESS,

    /**
     * 警告色调：警告态容器，用于需要留意但不阻断流程的提示。
     */
    WARNING,

    /**
     * 危险色调：错误态容器，用于校验失败、执行异常等负向结果。
     */
    DANGER,
}

/**
 * 小圆角标签。
 *
 * 用于表达方案类型、执行结果、步骤序号等短文本语义。容器填充、裁剪、内边距与文字排版全部由
 * COUI [TagView] 绘制：形状取平滑圆角 [squircleShape]，配色取
 * [TagViewDefaults.tagViewColors]，文字大小、内边距与描边宽度沿用 [TagViewDefaults]，
 * 前置与后置图标槽位保持为空；封装层不叠加底色、padding 或额外裁剪。
 *
 * 参数优先级：显式 [containerColor] / [contentColor] 高于 [tone]，[tone] 高于 COUI 默认配色。
 *
 * @param text 标签文本，单行，超出可用宽度时末尾省略
 * @param containerColor 容器背景色，为 null 时取 [tone] 对应色
 * @param contentColor 标签文字颜色，为 null 时取 [tone] 对应色
 * @param modifier 修饰符
 * @param cornerRadius 标签圆角，默认跟随 COUI [TagViewDefaults.CornerRadius]
 * @param tone 标签语义色调，默认 [AppTagTone.NEUTRAL]
 * @author Joker.X
 */
@Composable
fun AppTag(
    text: String,
    containerColor: Color? = null,
    contentColor: Color? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppTagDefaults.CornerRadius,
    tone: AppTagTone = AppTagTone.NEUTRAL,
) {
    val toneColors = tone.colors()
    TagView(
        text = text,
        modifier = modifier,
        // 平滑圆角形状：关闭平滑圆角时回退为圆弧圆角。
        shape = squircleShape(radius = cornerRadius),
        colors = TagViewDefaults.tagViewColors(
            // 显式颜色优先，缺口由色调补足。
            containerColor = containerColor ?: toneColors.containerColor,
            contentColor = contentColor ?: toneColors.contentColor,
        ),
    )
}

/**
 * 小圆角标签默认值。
 *
 * @author Joker.X
 */
object AppTagDefaults {
    /** 标签默认圆角，与 COUI [TagViewDefaults.CornerRadius] 保持一致。 */
    val CornerRadius = TagViewDefaults.CornerRadius
}

/**
 * 标签色调对应的 COUI 标签配色。
 *
 * 容器色与文字色成对取自项目语义令牌，描边保持 [TagViewDefaults.tagViewColors] 的透明默认值。
 *
 * @return 当前色调的标签配色
 * @author Joker.X
 */
@Composable
private fun AppTagTone.colors(): TagViewColors {
    val containerColor = when (this) {
        AppTagTone.NEUTRAL -> AppColors.surfaceContainerHighest
        AppTagTone.PRIMARY -> AppColors.primaryContainer
        AppTagTone.SUCCESS -> AppColors.successContainer
        AppTagTone.WARNING -> AppColors.warningContainer
        AppTagTone.DANGER -> AppColors.errorContainer
    }
    val contentColor = when (this) {
        AppTagTone.NEUTRAL -> AppColors.onSurfaceContainer
        AppTagTone.PRIMARY -> AppColors.onPrimaryContainer
        AppTagTone.SUCCESS -> AppColors.onSuccessContainer
        AppTagTone.WARNING -> AppColors.onWarningContainer
        AppTagTone.DANGER -> AppColors.onErrorContainer
    }
    return TagViewDefaults.tagViewColors(
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

/**
 * 小圆角标签浅色 + 深色预览。
 *
 * 覆盖五种色调、显式颜色覆盖、长文本省略与自定义圆角。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppTagPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppTagToneRow(listOf(
                AppTagTone.NEUTRAL to "中性",
                AppTagTone.PRIMARY to "主色",
                AppTagTone.SUCCESS to "成功",
            ))
            AppTagToneRow(listOf(
                AppTagTone.WARNING to "警告",
                AppTagTone.DANGER to "危险",
            ))
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 显式颜色覆盖色调：容器取主题色、文字取反色。
                AppTag(
                    text = "显式颜色",
                    containerColor = AppColors.primary,
                    contentColor = AppColors.onPrimary,
                )
                AppTag(text = "圆角 8", cornerRadius = 8.dp)
            }
            // 宽度受限时长文本单行省略。
            Box(modifier = Modifier.width(96.dp)) {
                AppTag(text = "超长标签文本展示省略行为")
            }
        }
    }
}

/**
 * 预览用色调行。
 *
 * @param tones 色调与文案组合
 * @author Joker.X
 */
@Composable
private fun AppTagToneRow(tones: List<Pair<AppTagTone, String>>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tones.forEach { (tone, text) ->
            AppTag(text = text, tone = tone)
        }
    }
}
