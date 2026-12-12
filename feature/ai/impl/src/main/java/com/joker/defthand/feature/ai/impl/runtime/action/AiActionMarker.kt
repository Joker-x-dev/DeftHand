package com.joker.defthand.feature.ai.impl.runtime.action

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * AI 动作轨迹标记。
 *
 * 记录一次动作在屏幕上的落点，供悬浮层绘制轨迹，让用户看清 AI 点了哪里。
 *
 * @param points 屏幕坐标下的轨迹点，单点表示点击，多点表示滑动路径
 * @param label 显示在起点圆点上的编号或说明
 * @param kind 动作类型说明，如「点击」「滑动」
 * @author Joker.X
 */
data class AiActionMarker(
    val points: List<Offset>,
    val label: String,
    val kind: String,
)

/**
 * AI 动作轨迹事件总线。
 *
 * 动作执行器/运行时在动作执行后发出标记，AI 悬浮层订阅并绘制；
 * 用共享流解耦「产生轨迹」与「绘制轨迹」两侧，避免 core 依赖 feature。
 *
 * @author Joker.X
 */
object AiActionMarkerBus {

    /** 动作轨迹事件流，缓冲若干条避免瞬时丢失。 */
    val markers = MutableSharedFlow<AiActionMarker>(extraBufferCapacity = 32)

    /**
     * 发出一个动作轨迹标记。
     *
     * @param marker 轨迹标记
     * @author Joker.X
     */
    fun emit(marker: AiActionMarker) {
        markers.tryEmit(marker)
    }
}