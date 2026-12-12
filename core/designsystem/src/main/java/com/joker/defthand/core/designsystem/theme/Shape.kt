package com.joker.defthand.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner

/**
 * 圆角规范
 *
 * 圆弧令牌用于平滑圆角不可用的场景；常规卡片与面板、胶囊控件优先使用
 * [squircleShape] 或 COUI 的 squircle 修饰符，跟随全局平滑圆角开关。
 */

/**
 * 常规卡片与面板的超椭圆权重，对应 COUI `weight_16_1_normal`。
 */
val SquircleWeightNormal = COUIRoundCorner.Normal.Weight

/**
 * 胶囊控件的超椭圆权重，对应 COUI 全圆胶囊权重。
 */
val SquircleWeightCapsule = COUIRoundCorner.CapsuleWeight

/**
 * 生成跟随平滑圆角开关的圆角形状。
 *
 * 关闭平滑圆角或运行时不支持 Shader 时回退为圆弧圆角。
 * 供 `shadow`、`graphicsLayer` 等只接受 [Shape] 的场景使用；
 * 填充与裁剪优先使用 COUI 的 squircle 修饰符。
 *
 * @param radius 圆角半径
 * @param weight 超椭圆指数，常规卡片与面板取 [SquircleWeightNormal]，胶囊取 [SquircleWeightCapsule]
 * @return 当前设置下的圆角形状
 */
@Composable
fun squircleShape(radius: Dp, weight: Float = SquircleWeightNormal): Shape =
    if (isSquircleEnabled()) SquircleShape(radius, weight) else RoundedCornerShape(radius)

// 标准圆角数值定义

/**
 * 超小圆角数值：4dp
 */
val RadiusXSmall = 4.dp

/**
 * 小圆角数值：8dp
 */
val RadiusSmall = 8.dp

/**
 * 中圆角数值：12dp
 */
val RadiusMedium = 12.dp

/**
 * 大圆角数值：16dp
 */
val RadiusLarge = 16.dp

/**
 * 超大圆角数值：24dp
 */
val RadiusExtraLarge = 24.dp

/**
 * 超小圆角：4dp
 * 适用场景：极小的UI元素，如图标按钮
 */
val ShapeXSmall = RoundedCornerShape(RadiusXSmall)

/**
 * 小圆角：8dp
 * 适用场景：常规卡片、按钮等小型UI元素的圆角
 */
val ShapeSmall = RoundedCornerShape(RadiusSmall)

/**
 * 中圆角：12dp
 * 适用场景：中型容器、对话框等组件的圆角
 */
val ShapeMedium = RoundedCornerShape(RadiusMedium)

/**
 * 大圆角：16dp
 * 适用场景：分类列表等组件
 */
val ShapeLarge = RoundedCornerShape(RadiusLarge)

/**
 * 超大圆角：24dp
 * 适用场景：大型卡片、底部弹窗等较大UI元素的圆角
 */
val ShapeExtraLarge = RoundedCornerShape(RadiusExtraLarge)

/**
 * 圆形
 * 适用场景：头像、图标按钮等需要完全圆形的组件
 */
val ShapeCircle = RoundedCornerShape(percent = 50)
