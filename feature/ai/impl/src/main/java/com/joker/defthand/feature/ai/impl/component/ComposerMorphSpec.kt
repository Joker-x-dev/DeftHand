package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize

/**
 * 输入胶囊形态切换的统一时长。
 *
 * 卡片高度、圆角、左右留白、内边距、工具行高度、按钮位移与上下文 / 模型选择器的进出场
 * 全部读取同一份时长，形态切换处在同一条时间线上。
 *
 * @author Joker.X
 */
internal const val ComposerMorphMillis = 350

/** 尺寸类属性的形态切换规格。 */
internal val ComposerMorphDpSpec = tween<Dp>(durationMillis = ComposerMorphMillis)

/** 透明度属性的形态切换规格。 */
internal val ComposerMorphFloatSpec = tween<Float>(durationMillis = ComposerMorphMillis)

/** 宽度进出场的形态切换规格。 */
internal val ComposerMorphSizeSpec = tween<IntSize>(durationMillis = ComposerMorphMillis)
