package com.joker.defthand.core.ui.component.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TextButtonColors

/**
 * 文本按钮形态。
 *
 * @author Joker.X
 */
enum class AppTextButtonTone {
    /**
     * 无填充形态：不绘制底色，文字与图标取主题色，用于次级文本操作。
     */
    BORDERLESS,

    /**
     * 次级填充形态：底色取 COUI 17 次要按钮槽，用于与主按钮并列的文本操作。
     */
    FILLED,

    /**
     * 主色填充形态：底色取主题色、文字取反色，用于文本按钮承载的主操作。
     */
    PRIMARY,
}

/**
 * 应用统一文本按钮。
 *
 * 尺寸、胶囊圆角、按压缩放与材质层全部由 COUI [TextButton] 负责，按钮文案由 COUI 使用
 * [io.github.suqi8.coui.kmp.theme.COUITheme.textStyles] 的 buttonL 绘制并做字号缩放收敛；
 * 封装层不叠加底色、边框或外框。
 *
 * @param text 按钮文案
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否可用，默认可用
 * @param tone 按钮形态，默认 [AppTextButtonTone.BORDERLESS]
 * @param containerColor 底色覆盖，为空时使用形态默认底色
 * @param contentColor 文字色覆盖，为空时使用形态默认文字色
 * @author Joker.X
 */
@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: AppTextButtonTone = AppTextButtonTone.BORDERLESS,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = tone.colors().override(containerColor, contentColor),
    )
}

/**
 * 用显式颜色覆盖文本按钮的启用态配色。
 *
 * 只替换启用态底色与文字色，禁用态沿用形态自带配色，保证禁用观感一致。
 *
 * @param containerColor 底色覆盖，为空时保持形态默认值
 * @param contentColor 文字色覆盖，为空时保持形态默认值
 * @return 覆盖后的文本按钮配色
 * @author Joker.X
 */
private fun TextButtonColors.override(
    containerColor: Color?,
    contentColor: Color?,
): TextButtonColors = copy(
    color = containerColor ?: color,
    textColor = contentColor ?: textColor,
)

/**
 * 文本按钮形态对应的 COUI 配色。
 *
 * 无填充形态的文字色取 COUI 主题主色，禁用文字色取禁用色；填充形态取次级按钮槽。
 *
 * @return 当前形态的文本按钮配色
 * @author Joker.X
 */
@Composable
private fun AppTextButtonTone.colors(): TextButtonColors = when (this) {
    AppTextButtonTone.BORDERLESS -> ButtonDefaults.textButtonColorsBorderless()
    AppTextButtonTone.FILLED -> ButtonDefaults.textButtonColors()
    AppTextButtonTone.PRIMARY -> ButtonDefaults.textButtonColorsPrimary()
}

/**
 * 文本按钮浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppTextButtonPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppTextButton(text = "查看详情", onClick = {})
            AppTextButton(text = "查看更多", onClick = {}, tone = AppTextButtonTone.FILLED)
            AppTextButton(text = "立即登录", onClick = {}, tone = AppTextButtonTone.PRIMARY)
            AppTextButton(text = "查看详情", onClick = {}, enabled = false)
            AppTextButton(
                text = "查看更多",
                onClick = {},
                enabled = false,
                tone = AppTextButtonTone.FILLED,
            )
        }
    }
}
