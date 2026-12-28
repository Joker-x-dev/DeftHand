package com.joker.defthand.core.ui.component.card

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.navigation.LocalContainerTransitions
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.squircle.squircleClip
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 分组首尾行的松手圆角过渡时长。 */
private const val PRESS_CORNER_MILLIS = 100

/** 首尾行松手后为内侧圆角预留的展示时间。 */
private const val NAVIGATION_DELAY_MILLIS = 50L

/**
 * 点击成立后单向收圆内侧两个角，按住期间保留 COUI 的原始轮廓。
 * @param sourceKey 列表来源标识
 * @param source 转场边界修饰符
 * @param position 首行或末行位置
 * @param radius 外层卡片圆角
 * @param onClick 正文点击回调
 * @return 松手动画修饰符与启动回调
 */
@Composable
internal fun rememberListPressCorners(
    sourceKey: String,
    source: Modifier,
    position: CardListPosition,
    radius: Dp,
    onClick: () -> Unit,
): AppContainerNavigation =
    key(sourceKey, position, radius) {
        val transitions = LocalContainerTransitions.current
        val scope = rememberCoroutineScope()
        var pending by remember { mutableStateOf(false) }
        var rounding by remember { mutableStateOf(false) }
        val inner by animateDpAsState(
            targetValue = if (rounding) radius else 0.dp,
            animationSpec = if (rounding) tween(PRESS_CORNER_MILLIS) else snap(),
            label = "listInnerCorner",
            // 按压底色淡出后直接解除遮罩，避免回放反向动画。
            finishedListener = { rounding = false },
        )
        val modifier = if (rounding && inner > 0.dp) {
            val top = if (position == CardListPosition.Tail) inner else 0.dp
            val bottom = if (position == CardListPosition.Head) inner else 0.dp
            Modifier.squircleClip(
                topStart = top,
                topEnd = top,
                bottomStart = bottom,
                bottomEnd = bottom,
                weight = COUIRoundCorner.UnspecifiedWeight,
            )
        } else {
            Modifier
        }
        AppContainerNavigation(source.then(modifier)) {
            if (!pending) {
                pending = true
                rounding = radius > 0.dp
                val navigate = transitions?.pendingDispatch(sourceKey, onClick) ?: onClick
                // 来源随实际跳转同步登记，等待期间不占用其他入口的转场。
                scope.launch {
                    try {
                        delay(NAVIGATION_DELAY_MILLIS)
                        navigate()
                    } finally {
                        pending = false
                    }
                }
            }
        }
    }
