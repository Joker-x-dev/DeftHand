package com.joker.defthand.core.ui.component.image

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.navigation.appNavSharedElement
import com.joker.defthand.core.navigation.appNavSource

/**
 * 缩略图登记来源容器，查看页仅登记同名图片。
 * @param key 图片稳定标识，缺失时禁用共享动画
 * @param sourceRadius 缩略图圆角，空值表示查看页
 * @return 图片转场修饰符
 */
@Composable
fun Modifier.sharedElementImage(key: String?, sourceRadius: Dp? = null): Modifier {
    if (key.isNullOrBlank()) return this
    val container = if (sourceRadius == null) this else appNavSource(key, sourceRadius, AppColors.surfaceContainer)
    return container.appNavSharedElement(key, RoundedCornerShape(sourceRadius ?: 0.dp))
}
