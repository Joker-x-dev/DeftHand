package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 观察截图编码尺寸换算测试。
 *
 * 覆盖未超限、按最长边降采样与非法尺寸三类情况，保证 screenshot 坐标空间使用与感知层一致的尺寸。
 *
 * @author Joker.X
 */
class AgentScreenshotGeometryTest {

    /** 未超限时保持原始尺寸。 */
    @Test
    fun `未超限保持原尺寸`() {
        assertEquals(AgentToolSize(1000, 800), AgentScreenshotGeometry.encodedSize(1000, 800))
    }

    /** 超出最长边时等比缩小。 */
    @Test
    fun `超出最长边等比缩小`() {
        assertEquals(AgentToolSize(486, 1080), AgentScreenshotGeometry.encodedSize(1080, 2400))
        assertEquals(AgentToolSize(1080, 486), AgentScreenshotGeometry.encodedSize(2400, 1080))
    }

    /** 非法尺寸返回空。 */
    @Test
    fun `非法尺寸返回空`() {
        assertNull(AgentScreenshotGeometry.encodedSize(0, 100))
        assertNull(AgentScreenshotGeometry.encodedSize(100, -1))
    }
}
