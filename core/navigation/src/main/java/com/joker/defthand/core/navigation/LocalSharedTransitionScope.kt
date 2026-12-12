package com.joker.defthand.core.navigation

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.compositionLocalOf

/**
 * 共享元素转场作用域。
 *
 * 导航宿主在 [androidx.compose.animation.SharedTransitionLayout] 内注入该值，
 * 深层页面无需逐层传参即可获取共享元素作用域。
 *
 * @author Joker.X
 */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
