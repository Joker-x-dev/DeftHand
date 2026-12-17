package com.joker.defthand.core.ui.component.material

import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurSpec

/**
 * COUI 材质模糊参数桥接。
 *
 * coui-ui 的弹层模糊提供者传递 [MaterialBlurSpec]，coui-blur 的渲染入口接收 [MaterialBlurStyle]；
 * 两个模块的参数类型不同且没有公共超类，此文件承担转换。
 */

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
