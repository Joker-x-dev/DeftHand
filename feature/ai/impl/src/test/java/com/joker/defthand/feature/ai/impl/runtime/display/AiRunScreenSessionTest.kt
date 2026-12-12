package com.joker.defthand.feature.ai.impl.runtime.display

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentWebOnlyTools
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolObservationStore
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.ReleaseGuiToolHandler
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.runtime.screen.MainScreenSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 屏幕目标解析测试。
 *
 * 覆盖「只有真正的界面动作才建屏」这一条判定规则：纯网页轮次与 release_gui、observe_screen 这类
 * 准备收尾工具只读取当前目标，不创建虚拟屏、不启动小窗；点击、文本写入、应用启动等界面动作仍按
 * 小窗开关建屏，设备任务行为保持不变。
 *
 * @author Joker.X
 */
class AiRunScreenSessionTest {

    @Test
    fun webRoundNeverBuildsScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        // 纯网页轮次只执行 browser_use / fetch_url / web_search，全部走观察通道。
        repeat(3) {
            assertSame(MainScreenSource, session.observe())
            assertFalse(session.virtual)
        }

        assertEquals(0, display.acquireCalls)
        assertEquals(0, display.startPipCalls)
    }

    @Test
    fun webOnlyToolNamesStayOnMainScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        // 网页工具全程不申请界面动作的目标屏。
        AgentWebOnlyTools.NAMES.forEach { name ->
            assertTrue(name.isNotBlank())
            assertSame(MainScreenSource, session.observe())
        }

        assertEquals(0, display.acquireCalls)
        assertEquals(0, display.startPipCalls)
    }

    @Test
    fun releaseGuiAloneDoesNotBuildScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        // release_gui 是收尾工具：只清理观察快照，不申请目标屏。
        ReleaseGuiToolHandler(AgentToolObservationStore()).execute(JsonObject(emptyMap()))

        assertSame(MainScreenSource, session.observe())
        assertEquals(0, display.acquireCalls)
        assertEquals(0, display.startPipCalls)
    }

    @Test
    fun deviceActionBuildsVirtualScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        val target = session.awaitForAction()

        assertTrue(session.virtual)
        assertEquals(FakeAiDisplayGateway.TEST_DISPLAY_ID, target.displayId)
        assertEquals(1, display.acquireCalls)
        assertEquals(1, display.startPipCalls)
        assertEquals(true, display.operable)
    }

    @Test
    fun pipDisabledActionStaysOnMainScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = false, operable = false)

        assertSame(MainScreenSource, session.awaitForAction())
        assertEquals(0, display.acquireCalls)
        assertEquals(0, display.startPipCalls)
    }

    @Test
    fun observationAfterActionReusesVirtualScreen() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        session.awaitForAction()

        // 设备任务内的后续观察读取已建立的目标屏，不重复建屏。
        assertTrue(session.observe().isVirtual)
        assertEquals(1, display.acquireCalls)
    }

    @Test
    fun acquireFailureFallsBackToMainScreen() = runBlocking {
        val display = FakeAiDisplayGateway(acquireResult = false)
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)

        assertSame(MainScreenSource, session.awaitForAction())
        assertEquals(0, display.startPipCalls)
    }

    @Test
    fun releaseClosesPipAndResetsTarget() = runBlocking {
        val display = FakeAiDisplayGateway()
        val session = AiRunScreenSession(display)
        session.configure(pipEnabled = true, operable = true)
        session.awaitForAction()

        session.release()

        assertSame(MainScreenSource, session.observe())
        assertEquals(1, display.stopPipCalls)
        assertEquals(1, display.releaseCalls)
    }
}
