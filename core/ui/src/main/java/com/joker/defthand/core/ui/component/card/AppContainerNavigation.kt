package com.joker.defthand.core.ui.component.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.navigation.LocalContainerTransitions
import com.joker.defthand.core.navigation.appNavSource
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.LocalCardListPosition
import java.util.UUID

/**
 * 分离容器边界与点击区域，允许整卡展开且只由正文触发。
 * @property modifier 登记外层卡片或列表行的边界
 * @property onClick 仅绑定到发起导航的点击区域
 */
class AppContainerNavigation internal constructor(
    val modifier: Modifier,
    val onClick: () -> Unit,
)

/**
 * 复用当前组合位置的来源标识。动态列表应通过稳定业务键承载每一项。
 * @param onClick 同步发起单页导航的原始回调
 * @param radius 来源容器圆角
 * @return 来源修饰符和导航回调
 */
@Composable
fun rememberContainerNavigation(
    onClick: () -> Unit,
    radius: Dp = RadiusExtraLarge,
): AppContainerNavigation {
    val key = rememberSaveable { UUID.randomUUID().toString() }
    return rememberNavigationBinding(key, Modifier.appNavSource(key, radius, AppColors.surfaceContainer), onClick)
}

/**
 * 将转场来源与同步导航回调配对。
 * @param key 来源标识
 * @param source 记录来源边界的修饰符
 * @param onClick 原始点击回调
 * @return 导航绑定
 */
@Composable
private fun rememberNavigationBinding(key: String, source: Modifier, onClick: () -> Unit): AppContainerNavigation {
    val transitions = LocalContainerTransitions.current
    return remember(source, transitions, onClick) {
        AppContainerNavigation(source) {
            if (transitions == null) onClick() else transitions.dispatch(key, onClick)
        }
    }
}

/**
 * 仅在正文点击成立时启动首尾行内侧圆角动画，保留 COUI 的长按与滚动判定。
 * @param key 列表来源标识
 * @param onClick 正文点击回调
 * @return 带松手反馈的列表导航绑定
 */
@Composable
fun rememberListNavigation(key: String, onClick: () -> Unit): AppContainerNavigation {
    val position = LocalCardListPosition.current
    val radius = if (position == CardListPosition.Middle) 0.dp else LocalAppCardRadius.current
    val source = Modifier.appNavSource(key, radius, AppColors.surfaceContainer)
    if (position != CardListPosition.Head && position != CardListPosition.Tail) {
        return rememberNavigationBinding(key, source, onClick)
    }
    return rememberListPressCorners(key, source, position, radius, onClick)
}

/**
 * 仅为启用容器转场且可点击的行创建来源，静态行保持原有绘制路径。
 * @param enabled 是否启用展开
 * @param onClick 正文点击回调
 * @return 导航绑定，未启用时为空
 */
@Composable
internal fun containerNavigationOrNull(
    enabled: Boolean,
    onClick: (() -> Unit)?,
): AppContainerNavigation? {
    if (!enabled || onClick == null) return null
    val key = rememberSaveable { UUID.randomUUID().toString() }
    return rememberListNavigation(key, onClick)
}
