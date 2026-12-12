package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 滚动滑动手势规划测试。
 *
 * 验证方向语义：内容向下浏览时手指向上滑，内容向右浏览时手指向左滑；幅度差异只改变位移长度。
 *
 * @author Joker.X
 */
class AgentScrollGesturePlannerTest {

    /** 待测容器。 */
    private val container = AgentToolBounds(0, 0, 1000, 2000)

    /** 向下翻页时手指向上滑。 */
    @Test
    fun `向下翻页手指向上滑`() {
        val gesture = AgentScrollGesturePlanner.plan(
            AgentScrollDirection.DOWN,
            AgentScrollAmount.PAGE,
            container,
        )
        assertEquals(AgentToolPoint(500f, 1600f), gesture.from)
        assertEquals(AgentToolPoint(500f, 400f), gesture.to)
    }

    /** 向上翻页时手指向下滑。 */
    @Test
    fun `向上翻页手指向下滑`() {
        val gesture = AgentScrollGesturePlanner.plan(
            AgentScrollDirection.UP,
            AgentScrollAmount.PAGE,
            container,
        )
        assertEquals(AgentToolPoint(500f, 400f), gesture.from)
        assertEquals(AgentToolPoint(500f, 1600f), gesture.to)
    }

    /** 向左浏览时手指向右滑。 */
    @Test
    fun `向左浏览手指向右滑`() {
        val gesture = AgentScrollGesturePlanner.plan(
            AgentScrollDirection.LEFT,
            AgentScrollAmount.PAGE,
            container,
        )
        assertEquals(AgentToolPoint(200f, 1000f), gesture.from)
        assertEquals(AgentToolPoint(800f, 1000f), gesture.to)
    }

    /** 小幅滚动使用更短位移。 */
    @Test
    fun `小幅滚动使用短位移`() {
        val gesture = AgentScrollGesturePlanner.plan(
            AgentScrollDirection.DOWN,
            AgentScrollAmount.SMALL,
            container,
        )
        assertEquals(AgentToolPoint(500f, 1250f), gesture.from)
        assertEquals(AgentToolPoint(500f, 750f), gesture.to)
    }

    /** 手势端点收拢在容器内部。 */
    @Test
    fun `手势端点收拢在容器内`() {
        val narrow = AgentToolBounds(10, 20, 30, 40)
        val gesture = AgentScrollGesturePlanner.plan(
            AgentScrollDirection.DOWN,
            AgentScrollAmount.PAGE,
            narrow,
        )
        assertEquals(20f, gesture.from.x)
        assertEquals(36f, gesture.from.y)
        assertEquals(24f, gesture.to.y)
    }
}