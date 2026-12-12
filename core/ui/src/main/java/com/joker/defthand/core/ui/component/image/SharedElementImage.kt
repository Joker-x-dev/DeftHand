package com.joker.defthand.core.ui.component.image

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.navigation.LocalSharedTransitionScope

/**
 * 图片共享元素修饰符。
 *
 * 缩略图与目标页面使用同一个共享元素键时，导航切换期间图片作为同一元素在两者之间过渡；
 * 作用域缺失（预览、非导航容器）或键为空时原样返回，图片按普通内容渲染。
 *
 * @param key 共享元素键，为空时不参与过渡
 * @param sharedTransitionScope 共享转换作用域，默认取导航宿主注入的作用域
 * @param animatedContentScope 动画内容作用域，由导航条目提供
 * @return 参与共享元素过渡的修饰符；条件不满足时为原修饰符
 * @author Joker.X
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElementImage(
    key: String?,
    sharedTransitionScope: SharedTransitionScope? = LocalSharedTransitionScope.current,
    animatedContentScope: AnimatedContentScope?,
): Modifier {
    if (key.isNullOrEmpty() || sharedTransitionScope == null || animatedContentScope == null) {
        return this
    }
    return with(sharedTransitionScope) {
        this@sharedElementImage.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedContentScope,
        )
    }
}
