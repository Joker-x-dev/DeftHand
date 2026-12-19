package com.joker.defthand.feature.ai.impl.runtime.action

import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarker
import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarkerBus
import com.joker.defthand.feature.ai.api.runtime.AutomationOwner
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * AI 动作轨迹标记的兼容别名。
 *
 * 轨迹结构已提升到共享契约，默认归属普通 AI 所有者。
 *
 * @author Joker.X
 */
typealias AiActionMarker = AutomationActionMarker

/**
 * AI 动作轨迹事件总线兼容入口。
 *
 * 转发到共享动作轨迹总线，并默认以普通 AI 所有者发出标记。
 *
 * @author Joker.X
 */
object AiActionMarkerBus {

    /** 动作轨迹事件流，直接复用共享总线。 */
    val markers: MutableSharedFlow<AutomationActionMarker> = AutomationActionMarkerBus.markers

    /**
     * 发出一个普通 AI 动作轨迹标记。
     *
     * @param marker 轨迹标记
     * @author Joker.X
     */
    fun emit(marker: AiActionMarker) {
        AutomationActionMarkerBus.emit(marker.copy(owner = if (marker.owner == AutomationOwner.AI) AutomationOwner.AI else marker.owner))
    }
}
