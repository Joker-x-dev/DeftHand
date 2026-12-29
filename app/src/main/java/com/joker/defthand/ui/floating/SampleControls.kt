package com.joker.defthand.ui.floating

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 示例舞台提示，避免占用悬浮窗的触摸区域。
 * @param text 提示文案
 * @param alignment 展示位置
 */
@Composable
internal fun BoxScope.Hint(text: String, alignment: Alignment = Alignment.TopCenter) {
    AppText(
        text,
        Modifier.align(alignment).padding(SpacePaddingLarge),
        level = AppTextLevel.SECONDARY,
        color = AppColors.onSurfaceSecondary,
        textAlign = TextAlign.Center,
    )
}

/**
 * 长按达到阈值后独占事件，提前拖动则继续交给舞台处理。
 * @param onHold 是否进入上滑取消区
 * @param onRelease 松手时是否取消
 * @return 长按区域修饰符
 */
@Composable
internal fun Modifier.sampleHold(onHold: (Boolean) -> Unit, onRelease: (Boolean) -> Unit): Modifier {
    val hold = rememberUpdatedState(onHold)
    val release = rememberUpdatedState(onRelease)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            val interrupted = withTimeoutOrNull(400L) {
                do {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                } while (change.pressed && (change.position - down.position).getDistance() < viewConfiguration.touchSlop)
                true
            }
            if (interrupted != null) return@awaitEachGesture
            hold.value(false)
            var cancel = true
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                    change.consume()
                    val above = down.position.y - change.position.y >= 64.dp.toPx()
                    if (!change.pressed) {
                        cancel = above || change.uptimeMillis - down.uptimeMillis < 900L
                        break
                    }
                    hold.value(above)
                }
            } finally {
                release.value(cancel)
            }
        }
    }
}
