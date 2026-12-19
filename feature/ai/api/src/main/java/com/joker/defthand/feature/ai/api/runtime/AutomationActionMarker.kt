package com.joker.defthand.feature.ai.api.runtime

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * 自动化动作轨迹标记。
 *
 * 记录一次动作在屏幕上的落点，供共享悬浮层绘制轨迹，让用户看清动作用到了哪里。
 *
 * @param points 目标屏坐标下的轨迹点，单点表示点击，多点表示滑动路径
 * @param label 显示在起点圆点上的编号或说明
 * @param kind 动作类型说明，如「点击」「滑动」
 * @param owner 产生该标记的所有者
 * @author Joker.X
 */
data class AutomationActionMarker(
    val points: List<Offset>,
    val label: String,
    val kind: String,
    val owner: AutomationOwner = AutomationOwner.AI,
)

/**
 * 自动化动作轨迹事件总线。
 *
 * 动作执行器在本地执行成功后发出标记，共享悬浮层订阅并绘制；
 * 用共享流解耦产生与绘制两侧，避免 Core 反向依赖 Feature。
 *
 * @author Joker.X
 */
object AutomationActionMarkerBus {

    /** 动作轨迹事件流，缓冲若干条避免瞬时丢失。 */
    val markers = MutableSharedFlow<AutomationActionMarker>(extraBufferCapacity = 32)

    /**
     * 发出一个动作轨迹标记。
     *
     * @param marker 轨迹标记
     */
    fun emit(marker: AutomationActionMarker) {
        markers.tryEmit(marker)
    }
}
