package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.feature.rule.api.service.RuleGestureHost

/**
 * 规则手势宿主的实现注册。
 *
 * 应用启动时把无障碍手势派发与悬浮窗坐标上报注册到 [RuleGestureHost]，
 * 使动作模型无需依赖具体服务实现。
 *
 * @author Joker.X
 */
object RuleGestureHostBinder {

    /**
     * 注册手势与坐标上报实现。
     *
     * @author Joker.X
     */
    fun bind() {
        RuleGestureHost.dispatchGesture = { gesture ->
            RuleAccessibilityService.instance?.dispatchGesture(gesture, null, null) != null
        }
        RuleGestureHost.addNodePosition = { node -> TrackOverlayService.addNodePosition(node) }
        RuleGestureHost.addXyPosition = { x, y -> TrackOverlayService.addXyPosition(x, y) }
        RuleGestureHost.addSwipePosition = { sx, sy, ex, ey, duration ->
            TrackOverlayService.addSwipePosition(sx, sy, ex, ey, duration)
        }
    }
}
