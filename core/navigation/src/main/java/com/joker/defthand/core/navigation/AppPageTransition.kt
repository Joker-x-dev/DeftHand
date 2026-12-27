package com.joker.defthand.core.navigation

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiPageTransition
import ui.feice.mochi.navigation.mochiNavSharedElement
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.navigation3.MochiNav3Metadata

/**
 * 页面转场预设，进入、返回和预测手势由同一宿主协调。
 * @param preset 麻薯页面动画
 */
@Serializable
enum class AppPageTransition(
    /** 路由对应的动画预设。 */
    private val preset: MochiPageTransition,
) {
    /** 纵向共享轴。 */
    DesktopVertical(MochiPageTransition.DesktopVertical),
    /** 卡片抬升。 */
    CardLift(MochiPageTransition.MochiCardLift),
    /** 卡片缩放。 */
    Zoom(MochiPageTransition.IosZoom),
    /** 容器变换。 */
    ContainerTransform(MochiPageTransition.MaterialContainerTransform),
    /** 景深侧推。 */
    DepthPush(MochiPageTransition.MochiDepthPush),
    /** 底部上推。 */
    BottomPush(MochiPageTransition.MochiBottomPush),
    /** 柔焦交叉。 */
    BlurFade(MochiPageTransition.MochiBlurFade),
    /** 横向侧推。 */
    Push(MochiPageTransition.IosPush),
    /** 底部模态面板。 */
    Modal(MochiPageTransition.IosModal),
    /** 全屏覆盖。 */
    Cover(MochiPageTransition.IosCover),
    /** 水平共享轴。 */
    SharedAxisX(MochiPageTransition.MaterialSharedAxisX),
    /** 垂直共享轴。 */
    SharedAxisY(MochiPageTransition.MaterialSharedAxisY),
    /** 纵深共享轴。 */
    SharedAxisZ(MochiPageTransition.MaterialSharedAxisZ),
    /** 淡入穿透。 */
    FadeThrough(MochiPageTransition.MaterialFadeThrough),
    /** 淡入淡出。 */
    Fade(MochiPageTransition.MaterialFade);

    /**
     * 构建 Navigation 3 条目元数据。
     * @param source 来源容器的稳定标识，无来源时使用常规转场
     * @return 可直接传给 entry 的元数据
     */
    fun metadata(source: String? = null): Map<String, Any> {
        val transition = MochiNav3Metadata.transition(preset)
        return if (source.isNullOrBlank()) transition else transition + MochiNav3Metadata.source(source)
    }
}

/**
 * 登记页面展开和返回的来源容器。
 * @param key 与目标条目来源一致的标识
 * @param radius 来源圆角
 * @param color 来源底色
 * @return 可参与容器变形的修饰符
 */
fun Modifier.appNavSource(key: String, radius: Dp, color: Color): Modifier =
    mochiNavSource(key, radius, color)

/**
 * 在容器内配对跨页元素。
 * @param key 两端一致的元素标识
 * @param shape 当前元素轮廓
 * @param scale 元素缩放方式
 * @return 由导航宿主协调绘制的修饰符
 */
fun Modifier.appNavSharedElement(
    key: String,
    shape: CornerBasedShape,
    scale: ContentScale = ContentScale.Crop,
): Modifier = mochiNavSharedElement(key, shape, scale)

/**
 * 在演示页组合期间调节导航时长，退出时恢复原倍率。
 * @param enabled 是否开启三倍慢放
 */
@Composable
fun AppNavigationSlowMotion(enabled: Boolean) {
    val navigator = MochiNavigator.current ?: return
    DisposableEffect(navigator, enabled) {
        val original = navigator.durationScale
        if (enabled) navigator.durationScale = original * 3f
        onDispose { navigator.durationScale = original }
    }
}

/**
 * 等待页面反馈结束，并校验点击时的页面仍在栈顶。
 * @param durationMillis 反馈等待时长
 * @return 等待结束时栈顶仍为原页面且无转场时返回 true
 */
@Composable
fun rememberPageActionGuard(durationMillis: Long): suspend () -> Boolean {
    val navigator = MochiNavigator.current
    return remember(navigator, durationMillis) {
        suspend {
            val route = navigator?.backStack?.lastOrNull()
            if (route == null || navigator.isTransitioning) {
                false
            } else {
                delay(durationMillis)
                !navigator.isTransitioning && navigator.backStack.lastOrNull() == route
            }
        }
    }
}
