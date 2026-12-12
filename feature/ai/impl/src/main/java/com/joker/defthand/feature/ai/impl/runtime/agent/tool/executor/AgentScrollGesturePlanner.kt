package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 滚动方向。
 *
 * 取值为内容浏览方向：down 显示下方内容，up 显示上方内容，left 显示左侧内容，right 显示右侧内容。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentScrollDirection {

    /** 显示上方内容。 */
    @SerialName("up")
    UP,

    /** 显示下方内容。 */
    @SerialName("down")
    DOWN,

    /** 显示左侧内容。 */
    @SerialName("left")
    LEFT,

    /** 显示右侧内容。 */
    @SerialName("right")
    RIGHT,
}

/**
 * 滚动幅度。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentScrollAmount {

    /** 约翻一屏。 */
    @SerialName("page")
    PAGE,

    /** 只露出少量新内容。 */
    @SerialName("small")
    SMALL,
}

/**
 * 滚动对应的滑动手势。
 *
 * @param from 手指起点
 * @param to 手指终点
 * @author Joker.X
 */
internal data class AgentScrollGesture(
    val from: AgentToolPoint,
    val to: AgentToolPoint,
)

/**
 * 滚动滑动手势规划器。
 *
 * 把内容浏览方向换算为手指移动方向：内容向下浏览时手指向上滑，内容向右浏览时手指向左滑。
 * 位移长度按容器尺寸与滚动幅度计算，起点与终点都收拢在容器内部，避免手势溢出目标区域。
 *
 * @author Joker.X
 */
internal object AgentScrollGesturePlanner {

    /** 翻页滚动的位移占容器比例。 */
    const val PAGE_RATIO: Float = 0.6f

    /** 小幅滚动的位移占容器比例。 */
    const val SMALL_RATIO: Float = 0.25f

    /**
     * 规划滚动手势。
     *
     * @param direction 内容浏览方向
     * @param amount 滚动幅度
     * @param container 滚动容器屏幕范围
     * @return 滑动手势
     * @author Joker.X
     */
    fun plan(
        direction: AgentScrollDirection,
        amount: AgentScrollAmount,
        container: AgentToolBounds,
    ): AgentScrollGesture {
        val ratio = when (amount) {
            AgentScrollAmount.PAGE -> PAGE_RATIO
            AgentScrollAmount.SMALL -> SMALL_RATIO
        }
        val distanceX = container.width * ratio / 2f
        val distanceY = container.height * ratio / 2f
        val center = AgentToolPoint(container.centerX, container.centerY)
        val from = when (direction) {
            AgentScrollDirection.DOWN -> AgentToolPoint(center.x, center.y + distanceY)
            AgentScrollDirection.UP -> AgentToolPoint(center.x, center.y - distanceY)
            AgentScrollDirection.LEFT -> AgentToolPoint(center.x - distanceX, center.y)
            AgentScrollDirection.RIGHT -> AgentToolPoint(center.x + distanceX, center.y)
        }
        val to = when (direction) {
            AgentScrollDirection.DOWN -> AgentToolPoint(center.x, center.y - distanceY)
            AgentScrollDirection.UP -> AgentToolPoint(center.x, center.y + distanceY)
            AgentScrollDirection.LEFT -> AgentToolPoint(center.x + distanceX, center.y)
            AgentScrollDirection.RIGHT -> AgentToolPoint(center.x - distanceX, center.y)
        }
        return AgentScrollGesture(
            from = container.clamp(from),
            to = container.clamp(to),
        )
    }
}
