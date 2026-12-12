package com.joker.defthand.core.ui.component.material

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import io.github.suqi8.coui.kmp.blur.MaterialBlurDefaults
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * COUI 浮层面板的材质背景。
 *
 * 直接调用 COUI `Overlay*` 组件时，把这三个值分别传给组件的
 * `backgroundModifier`、`backgroundColor` 与 `materialStroke` 参数即可获得 COUI 17 材质模糊；
 * 无模糊能力时三者退化为不透明底色。
 *
 * @property backgroundModifier 绘制在面板圆角裁切内、内容下方的背景修饰符
 * @property backgroundColor 面板底色；材质模糊生效时为透明
 * @property materialStroke 是否绘制 COUI 17 材质描边，同时驱动内部按钮的材质样式
 */
@Immutable
class AppPanelMaterial(
    val backgroundModifier: Modifier,
    val backgroundColor: Color,
    val materialStroke: Boolean,
)

/**
 * 解析对话框面板的材质背景。
 *
 * 供直接调用 COUI 浮层对话框的场景使用，与 [AppDialog][com.joker.defthand.core.ui.component.dialog.AppDialog]
 * 内部使用的解析逻辑一致：[LocalPopupMaterialBlur] 提供者可绘制时启用材质模糊，
 * 面板底色置透明并补齐材质描边；否则退回不透明底色。
 *
 * @param backgroundColor 无模糊能力时使用的面板底色
 * @return 面板材质背景配置
 */
@Composable
fun rememberDialogPanelMaterial(
    backgroundColor: Color = DialogDefaults.backgroundColor(),
): AppPanelMaterial = rememberPanelMaterial(
    backgroundColor = backgroundColor,
    style = { isDark -> MaterialBlurDefaults.dialog(isDark) },
)

/**
 * 解析面板材质背景。
 *
 * @param backgroundColor 无模糊能力时使用的面板底色
 * @param style 按明暗模式解析的材质模糊预设
 * @return 面板材质背景配置
 */
@Composable
internal fun rememberPanelMaterial(
    backgroundColor: Color,
    style: (isDark: Boolean) -> MaterialBlurStyle,
): AppPanelMaterial {
    val provider = LocalPopupMaterialBlur.current
    val isDark = COUITheme.colorScheme.isDark
    val blur: Modifier? = remember(provider, isDark) {
        provider?.materialBlur(style(isDark).toMaterialBlurSpec(), RectangleShape)
    }
    return remember(blur, backgroundColor) {
        if (blur != null) {
            AppPanelMaterial(
                backgroundModifier = blur,
                backgroundColor = Color.Transparent,
                materialStroke = true,
            )
        } else {
            AppPanelMaterial(
                backgroundModifier = Modifier,
                backgroundColor = backgroundColor,
                materialStroke = false,
            )
        }
    }
}
