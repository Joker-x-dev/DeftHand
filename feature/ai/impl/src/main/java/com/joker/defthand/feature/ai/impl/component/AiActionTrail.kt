package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarker
import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarkerBus
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import com.joker.defthand.core.service.window.feedback.ActionFeedbackKind
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMark
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMarkView
import com.joker.defthand.core.service.window.feedback.aiFeedbackPalette
import java.util.concurrent.atomic.AtomicLong

/** 携带唯一标识的轨迹标记，用于列表差分与逐项动画。 */
private data class TrailMark(val id: Long, val marker: AutomationActionMarker)

/**
 * AI 动作轨迹。
 *
 * 订阅动作轨迹事件，用统一的操作反馈组件把 AI 每次点击、滑动与输入画在屏幕上层，
 * 让用户看清 AI 操作了哪里；只绘制、不接收触摸。
 *
 * 配色使用 [aiFeedbackPalette]，与规则、录制侧的单色反馈区分开；
 * 不显示步骤序号，编号只属于录制模式。
 *
 * @author Joker.X
 */
@Composable
fun AiActionTrail(transform: ((Offset) -> Offset)? = null) {
    val marks = remember { mutableStateListOf<TrailMark>() }
    val autoId = remember { AtomicLong(0L) }
    val palette = aiFeedbackPalette()
    // 全屏窗口在屏幕上的原点，用于把屏幕坐标换算为窗口内坐标。
    var origin by remember { mutableStateOf(Offset.Zero) }
    val hostView = LocalView.current
    LaunchedEffect(Unit) {
        val location = IntArray(2)
        runCatching { hostView.getLocationOnScreen(location) }
        origin = Offset(location[0].toFloat(), location[1].toFloat())
    }
    // 坐标换算函数每次重组都是新实例，只更新引用而不重建订阅，
    // 否则小窗逐帧重组会把事件流反复退订，落点标记随之丢失。
    val currentTransform by rememberUpdatedState(transform)
    val isMapped = transform != null
    LaunchedEffect(Unit) {
        AutomationActionMarkerBus.markers.collect { marker ->
            // 只绘制当前活跃所有者的标记，避免普通 AI 与语音会话互相消费。
            if (marker.owner != AutomationOverlayGateway.owner.value) return@collect
            AppLogger.d("动作标记接收", "kind=", marker.kind, "points=", marker.points)
            // 小窗内先按「目标屏坐标 → 卡片坐标」换算，全屏层沿用屏幕原点偏移。
            val mapped = currentTransform?.let { it.toMappedMarker(marker) } ?: marker
            marks.add(TrailMark(autoId.incrementAndGet(), mapped))
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        marks.toList().forEach { mark ->
            key(mark.id) {
                ActionFeedbackMarkView(
                    mark = mark.marker.toFeedbackMark(),
                    palette = palette,
                    origin = if (isMapped) Offset.Zero else origin,
                    onFinished = { marks.removeAll { it.id == mark.id } },
                )
            }
        }
    }
}

/**
 * 把 AI 动作轨迹标记转换为统一的操作反馈。
 *
 * @return 操作反馈
 * @author Joker.X
 */
private fun ((Offset) -> Offset).toMappedMarker(marker: AutomationActionMarker): AutomationActionMarker =
    marker.copy(points = marker.points.map { this(it) })

private fun AutomationActionMarker.toFeedbackMark(): ActionFeedbackMark = ActionFeedbackMark(
    kind = kind.toFeedbackKind(),
    points = points,
    // AI 不显示编号：动作类型由反馈形状本身表达。
    label = null,
)

/**
 * 把动作类型说明转换为其对应的反馈类型。
 *
 * 未知类型按单击处理，避免新增动作时完全没有反馈。
 *
 * @return 操作反馈类型
 * @author Joker.X
 */
private fun String.toFeedbackKind(): ActionFeedbackKind = when (this) {
    "滑动" -> ActionFeedbackKind.SWIPE
    "输入" -> ActionFeedbackKind.INPUT
    "连点" -> ActionFeedbackKind.BURST
    else -> ActionFeedbackKind.CLICK
}
