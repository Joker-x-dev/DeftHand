package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 坐标空间换算测试。
 *
 * 三种坐标空间分别验证：normalized 按 0 到 999 满量程映射屏幕两端，screen 保持真实像素并收拢越界值，
 * screenshot 按附图尺寸还原，缺少附图尺寸时返回结构化失败。
 *
 * @author Joker.X
 */
class AgentCoordinateMapperTest {

    /** 待测换算器，屏幕尺寸取 1080x2400。 */
    private val mapper = AgentCoordinateMapper(AgentToolSize(1080, 2400))

    /** screen 空间保持真实像素。 */
    @Test
    fun `screen 空间保持真实像素`() {
        val outcome = mapper.map(100, 200, AgentCoordinateSpace.SCREEN, null)
        assertEquals(AgentToolPoint(100f, 200f), (outcome as AgentCoordinateOutcome.Resolved).point)
    }

    /** screen 空间把越界坐标收拢到屏幕内。 */
    @Test
    fun `screen 空间收拢越界坐标`() {
        val outcome = mapper.map(-5, 99_999, AgentCoordinateSpace.SCREEN, null)
        assertEquals(
            AgentToolPoint(0f, 2399f),
            (outcome as AgentCoordinateOutcome.Resolved).point,
        )
    }

    /** normalized 空间按满量程映射屏幕两端。 */
    @Test
    fun `normalized 空间映射屏幕两端`() {
        val origin = mapper.map(0, 0, AgentCoordinateSpace.NORMALIZED, null)
        assertEquals(
            AgentToolPoint(0f, 0f),
            (origin as AgentCoordinateOutcome.Resolved).point,
        )
        val corner = mapper.map(999, 999, AgentCoordinateSpace.NORMALIZED, null)
        assertEquals(
            AgentToolPoint(1079f, 2399f),
            (corner as AgentCoordinateOutcome.Resolved).point,
        )
    }

    /** normalized 空间中点按比例四舍五入。 */
    @Test
    fun `normalized 空间中点按比例取整`() {
        val outcome = mapper.map(500, 500, AgentCoordinateSpace.NORMALIZED, null)
        assertEquals(
            AgentToolPoint(540f, 1201f),
            (outcome as AgentCoordinateOutcome.Resolved).point,
        )
    }

    /** normalized 空间的越界值按边界收拢。 */
    @Test
    fun `normalized 空间收拢越界值`() {
        val outcome = mapper.map(-10, 5000, AgentCoordinateSpace.NORMALIZED, null)
        assertEquals(
            AgentToolPoint(0f, 2399f),
            (outcome as AgentCoordinateOutcome.Resolved).point,
        )
    }

    /** screenshot 空间按附图尺寸还原屏幕像素。 */
    @Test
    fun `screenshot 空间按附图尺寸还原`() {
        val outcome = mapper.map(
            270,
            600,
            AgentCoordinateSpace.SCREENSHOT,
            AgentToolSize(540, 1200),
        )
        assertEquals(
            AgentToolPoint(540f, 1200f),
            (outcome as AgentCoordinateOutcome.Resolved).point,
        )
    }

    /** 缺少附图尺寸时返回截图几何缺失。 */
    @Test
    fun `screenshot 空间缺少附图尺寸时失败`() {
        val outcome = mapper.map(100, 100, AgentCoordinateSpace.SCREENSHOT, null)
        assertEquals(
            AgentToolErrorCodes.SCREENSHOT_GEOMETRY_UNAVAILABLE,
            assertIs<AgentCoordinateOutcome.Rejected>(outcome).code,
        )
    }

    /** 附图尺寸无效时同样返回截图几何缺失。 */
    @Test
    fun `screenshot 空间附图尺寸无效时失败`() {
        val outcome = mapper.map(
            100,
            100,
            AgentCoordinateSpace.SCREENSHOT,
            AgentToolSize(0, 0),
        )
        assertEquals(
            AgentToolErrorCodes.SCREENSHOT_GEOMETRY_UNAVAILABLE,
            assertIs<AgentCoordinateOutcome.Rejected>(outcome).code,
        )
    }
}
