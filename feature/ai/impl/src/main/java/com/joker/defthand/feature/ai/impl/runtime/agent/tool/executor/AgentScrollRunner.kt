package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.roundToInt
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 滚动执行器。
 *
 * 屏幕滚动与节点滚动共用同一套手势规划与移动判定：执行前后各取一次界面指纹，指纹变化说明
 * 内容已移动，未变化说明到达边界或界面不支持滚动。滚动容器由调用方提供，本类型只负责手势与判定。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class AgentScrollRunner(private val gateway: AgentToolActionGateway) {

    /**
     * 滚动整块屏幕。
     *
     * @param direction 内容浏览方向
     * @param amount 滚动幅度
     * @return 工具执行结果
     * @author Joker.X
     */
    suspend fun scrollScreen(
        direction: AgentScrollDirection,
        amount: AgentScrollAmount,
    ): AgentToolOutcome {
        val screen = gateway.screenSize()
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SCREEN_GEOMETRY_UNAVAILABLE,
                message = "读不到屏幕尺寸，滚动距离无法规划；确认无障碍服务已连接后重试。",
            )
        return scroll(direction, amount, AgentToolBounds.ofSize(screen))
    }

    /**
     * 在指定容器内滚动。
     *
     * @param direction 内容浏览方向
     * @param amount 滚动幅度
     * @param container 滚动容器屏幕范围
     * @return 工具执行结果
     * @author Joker.X
     */
    suspend fun scroll(
        direction: AgentScrollDirection,
        amount: AgentScrollAmount,
        container: AgentToolBounds,
    ): AgentToolOutcome {
        val before = gateway.currentSignature()
        val gesture = AgentScrollGesturePlanner.plan(direction, amount, container)
        if (!gateway.swipe(gesture.from, gesture.to, SWIPE_DURATION_MILLIS)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "滑动手势未派发成功，确认无障碍服务已连接。",
            )
        }
        gateway.pause(SETTLE_MILLIS)
        val after = gateway.currentSignature()
        val verified = before != null && after != null
        val moved = verified && before != after
        val display = gateway.screenSize()
        return AgentToolOutcome.success {
            display?.let { put("screen", it.traceSize()) }
            put("duration_ms", SWIPE_DURATION_MILLIS)
            put("direction", direction.name.lowercase())
            put("amount", amount.name.lowercase())
            put("moved", moved)
            put("at_boundary", !moved)
            put("verified", verified)
            put("from_x", gesture.from.x.roundToInt())
            put("from_y", gesture.from.y.roundToInt())
            put("to_x", gesture.to.x.roundToInt())
            put("to_y", gesture.to.y.roundToInt())
        }
    }

    /** 手势与等待参数。 */
    private companion object {

        /** 滚动滑动手势时长（毫秒）。 */
        const val SWIPE_DURATION_MILLIS = 400L

        /** 手势派发后等待界面稳定的时长（毫秒）。 */
        const val SETTLE_MILLIS = 250L
    }
}
