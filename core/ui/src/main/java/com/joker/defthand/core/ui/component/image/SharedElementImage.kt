package com.joker.defthand.core.ui.component.image

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.navigation.appNavSharedElement
import com.joker.defthand.core.navigation.appNavSource

/** 图片全屏预览与深色转场共用的底色。 */
val ImageViewerBackground = Color.Black

/**
 * 缩略图登记来源容器，查看页仅登记同名图片。
 * @param key 图片稳定标识，缺失时禁用共享动画
 * @param sourceRadius 缩略图圆角，空值表示查看页
 * @param sourceKey 容器回落标识，翻页后与图片自身标识分离
 * @param sourceColor 缩略图展开时露出的容器底色
 * @return 图片转场修饰符
 */
@Composable
fun Modifier.sharedElementImage(
    key: String?,
    sourceRadius: Dp? = null,
    sourceKey: String? = key,
    sourceColor: Color = AppColors.surfaceContainer,
): Modifier {
    if (key.isNullOrBlank()) return this
    val container = if (sourceRadius == null || sourceKey == null) this else appNavSource(sourceKey, sourceRadius, sourceColor)
    return container.appNavSharedElement(key, RoundedCornerShape(sourceRadius ?: 0.dp))
}
