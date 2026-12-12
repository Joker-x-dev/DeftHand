package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentWebOnlyTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 只访问网页的工具判定测试。
 *
 * 判定依据是工具名集合：只有网页类工具不依赖设备界面，其余工具（包括无参与度无关的工具）
 * 一律按设备工具处理，避免误伤小窗行为。
 *
 * @author Joker.X
 */
class AgentWebOnlyToolsTest {

    @Test
    fun webToolsAreRecognized() {
        assertTrue(AgentWebOnlyTools.contains("browser_use"))
        assertTrue(AgentWebOnlyTools.contains("fetch_url"))
        assertTrue(AgentWebOnlyTools.contains("web_search"))
    }

    @Test
    fun deviceToolsAreNotWebOnly() {
        assertFalse(AgentWebOnlyTools.contains("tap"))
        assertFalse(AgentWebOnlyTools.contains("observe_screen"))
        assertFalse(AgentWebOnlyTools.contains("launch_app"))
        assertFalse(AgentWebOnlyTools.contains(""))
    }

    @Test
    fun toolSetContainsExactlyWebTools() {
        assertEquals(
            setOf("browser_use", "fetch_url", "web_search"),
            AgentWebOnlyTools.NAMES,
        )
    }
}
