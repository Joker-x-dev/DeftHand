package com.joker.defthand.core.ui.component.material

import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurSpec

/**
 * COUI 材质模糊参数桥接。
 *
 * coui-blur 使用 [MaterialBlurStyle] 绘制面板背景，coui-ui 的弹层组件通过
 * [io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur] 传递 [MaterialBlurSpec]，
 * 两个模块的参数类型不同且没有公共超类，此文件承担双向转换。
 */

/**
 * 将 coui-blur 的模糊样式转换为 coui-ui 的模糊参数。
 *
 * @return 与当前样式等价的 [MaterialBlurSpec]
 */
internal fun MaterialBlurStyle.toMaterialBlurSpec(): MaterialBlurSpec = MaterialBlurSpec(
    blurRadiusPx = blurRadiusPx,
    mixColor = mixColor,
    blendColor = blendColor,
    blendMode = when (blendMode) {
        MaterialBlendMode.Overlay -> MaterialBlurBlendMode.Overlay
        MaterialBlendMode.ColorDodge -> MaterialBlurBlendMode.ColorDodge
        MaterialBlendMode.GlowOverlay -> MaterialBlurBlendMode.GlowOverlay
        MaterialBlendMode.GlowColorDodge -> MaterialBlurBlendMode.GlowColorDodge
    },
)

/**
 * 将 coui-ui 的模糊参数转换为 coui-blur 的模糊样式。
 *
 * @return 与当前参数等价的 [MaterialBlurStyle]
 */
internal fun MaterialBlurSpec.toMaterialBlurStyle(): MaterialBlurStyle = MaterialBlurStyle(
    blurRadiusPx = blurRadiusPx,
    mixColor = mixColor,
    blendColor = blendColor,
    blendMode = when (blendMode) {
        MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
        MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
        MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
        MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
    },
)
