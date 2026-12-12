package com.joker.defthand.core.ui.component.scaffold

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.ProgressiveBlur
import io.github.suqi8.coui.kmp.blur.TopAppBarGlowDefaults
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.progressiveTextureBlur
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 底部栏凝光层的布局标识。 */
private const val BottomBarGlowSlot = "bottomBarGlow"

/** 底部栏内容的布局标识。 */
private const val BottomBarContentSlot = "bottomBarContent"

/**
 * 底部栏凝光层。
 *
 * 与顶部栏凝光方向相反：模糊沿 [ProgressiveBlur.Bottom] 在底边最强并向上衰减到像素级锐利，
 * 底色渐变同样在底边最浓、在栏顶完全透明，栏底与上方滚动的页面内容之间因此形成对称的渐隐带。
 * 凝光向栏顶额外延伸 [extraHeight]，延伸段不参与栏高测量。
 *
 * 运行时 Shader 不可用或模糊被关闭时退回不透明底色，避免页面内容从栏下方穿透。
 *
 * @param backdrop 页面内容录制层，为空时不启用凝光
 * @param enabled 是否允许启用凝光，为 false 时退回不透明底色
 * @param baseColor 栏底色，同时作为渐变的着色来源
 * @param modifier 修饰符
 * @param blurRadiusPx 底边模糊半径，单位为原始像素，绘制前按显示密度换算
 * @param shape 凝光的裁剪形状
 * @param extraHeight 凝光向栏顶额外延伸的高度，默认取 [TopAppBarGlowDefaults.ExtraHeight]
 * @param tintStrength 底色渐变浓度倍数，1 为完整浓度；栏体较高时降低浓度才能让模糊透出来
 * @param content 底部栏内容
 */
@Composable
fun BottomBarGlow(
    backdrop: LayerBackdrop?,
    enabled: Boolean,
    baseColor: Color,
    modifier: Modifier = Modifier,
    blurRadiusPx: Float = TopAppBarGlowDefaults.BlurRadiusPx,
    shape: Shape = RectangleShape,
    extraHeight: Dp = TopAppBarGlowDefaults.ExtraHeight,
    tintStrength: Float = 1f,
    content: @Composable () -> Unit,
) {
    // 凝光同时受调用方开关与运行时 Shader 能力约束，任一不满足都退回不透明底色。
    val glowActive = enabled && backdrop != null && isRuntimeShaderSupported()
    if (!glowActive) {
        Box(
            modifier = modifier.background(baseColor),
        ) {
            content()
        }
        return
    }

    val density = LocalDensity.current
    val isDark = COUITheme.colorScheme.isDark
    // 30px 是 ColorOS 原始像素值，交给以 dp 为单位的修饰符前先换算成密度无关长度。
    val resolvedBlurRadius = (blurRadiusPx / density.density).coerceAtLeast(0f)
    val glowModifier = Modifier
        .progressiveTextureBlur(
            backdrop = backdrop,
            shape = shape,
            blurRadius = resolvedBlurRadius,
            gradient = ProgressiveBlur.Bottom,
        )
        .drawBehind {
            drawRect(
                brush = bottomBarGlowBrush(
                    baseColor = baseColor,
                    isDark = isDark,
                    strength = tintStrength,
                ),
            )
        }

    Layout(
        modifier = modifier,
        content = {
            Box(modifier = Modifier.layoutId(BottomBarGlowSlot).then(glowModifier))
            Box(modifier = Modifier.layoutId(BottomBarContentSlot)) { content() }
        },
    ) { measurables, constraints ->
        // 栏高由内容决定，凝光按同一宽度测量并向上多出一段渐隐带。
        val contentPlaceable = measurables.first { it.layoutId == BottomBarContentSlot }.measure(constraints)
        val extraHeightPx = extraHeight.roundToPx()
        val glowPlaceable = measurables.first { it.layoutId == BottomBarGlowSlot }.measure(
            Constraints.fixed(
                width = constraints.maxWidth,
                height = contentPlaceable.height + extraHeightPx,
            ),
        )
        layout(constraints.maxWidth, contentPlaceable.height) {
            // 凝光自栏顶向上延伸，渐隐带因此落在上方内容上而不影响栏高。
            glowPlaceable.place(0, -extraHeightPx)
            contentPlaceable.place(0, 0)
        }
    }
}

/**
 * 底部栏凝光底色渐变。
 *
 * 与顶部栏凝光的渐变镜像：顶部栏在栏顶最浓、向栏底透明，底部栏在栏底最浓、向栏顶透明。
 *
 * @param baseColor 渐变着色来源
 * @param isDark 是否深色主题
 * @return 自栏顶到栏底的垂直渐变
 */
private fun bottomBarGlowBrush(baseColor: Color, isDark: Boolean, strength: Float): Brush {
    // 浓度按倍数缩放，栏体较高时降低浓度让底层模糊透出，避免被着色层盖成实心。
    val scale = strength.coerceIn(0f, 1f)
    return if (isDark) {
        // 深色沿用顶部栏的两档位置与 0.4 的浓度上限。
        Brush.verticalGradient(
            0f to baseColor.copy(alpha = 0f),
            1f to baseColor.copy(alpha = 0.4f * scale),
        )
    } else {
        Brush.verticalGradient(
            0f to baseColor.copy(alpha = 0f),
            0.4f to baseColor.copy(alpha = 0.7f * scale),
            1f to baseColor.copy(alpha = 1f * scale),
        )
    }
}
