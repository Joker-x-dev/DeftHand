package com.joker.defthand.ui.floating

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.impl.component.AiPipWindowPreview
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.demo.impl.view.floating.PipDisplay
import kotlin.math.roundToInt

/** 画中画舞台仅管理本地位置与关闭状态，窗口外观和操作由 AI 小窗提供。 */
@Composable
internal fun BoxScope.PipSample() {
    var closed by rememberSaveable { mutableStateOf(false) }
    if (closed) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    var displacement by remember { mutableStateOf(Offset.Zero) }
    var limit by remember { mutableStateOf(Offset.Zero) }
    val drag = Modifier.pointerInput(Unit) {
        detectDragGestures { change, delta ->
            change.consume()
            val next = Offset(
                displacement.x.coerceIn(-limit.x, limit.x),
                displacement.y.coerceIn(-limit.y, limit.y),
            ) + delta
            displacement = Offset(next.x.coerceIn(-limit.x, limit.x), next.y.coerceIn(-limit.y, limit.y))
        }
    }
    Box(
        Modifier.fillMaxSize().layout { measurable, bounds ->
            val child = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
            val x = (bounds.maxWidth - child.width) / 2
            val y = (bounds.maxHeight - child.height) / 2
            limit = Offset(x.toFloat(), y.toFloat())
            layout(bounds.maxWidth, bounds.maxHeight) {
                child.place(
                    x + displacement.x.roundToInt().coerceIn(-x, x),
                    y + displacement.y.roundToInt().coerceIn(-y, y),
                )
            }
        },
    ) {
        AiPipWindowPreview(drag, onClose = { closed = true }) { PipDisplay() }
    }
}
