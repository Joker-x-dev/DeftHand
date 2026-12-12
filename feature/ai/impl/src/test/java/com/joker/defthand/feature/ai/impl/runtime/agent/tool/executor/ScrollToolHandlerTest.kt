package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 滚动工具执行器测试。
 *
 * 以界面签名序列模拟滚动前后的内容变化：变化判定为已移动，未变化判定为到达边界，
 * 签名不可用时标记未校验。
 *
 * @author Joker.X
 */
class ScrollToolHandlerTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 待测屏幕滚动执行器。 */
    private val handler = ScrollToolHandler(AgentScrollRunner(gateway))

    /** 请求参数。 */
    private fun arguments(
        direction: String,
        amount: String? = null,
    ): kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("direction", direction)
        if (amount != null) put("amount", amount)
    }

    /** 内容变化时判定已移动。 */
    @Test
    fun `内容变化时判定已移动`() = runBlocking {
        gateway.signatures = mutableListOf("a", "b")
        val result = handler.execute(arguments("down"))
        assertEquals(null, result.codeOrNull())
        assertTrue(result.booleanOrFalse("moved"))
        assertFalse(result.booleanOrFalse("at_boundary"))
        assertTrue(result.booleanOrFalse("verified"))
        assertEquals(1, gateway.swipes.size)
    }

    /** 界面未变化时判定到达边界。 */
    @Test
    fun `界面未变化时判定到达边界`() = runBlocking {
        gateway.signatures = mutableListOf("a", "a")
        val result = handler.execute(arguments("down"))
        assertFalse(result.booleanOrFalse("moved"))
        assertTrue(result.booleanOrFalse("at_boundary"))
    }

    /** 界面签名不可用时标记未校验。 */
    @Test
    fun `签名不可用时标记未校验`() = runBlocking {
        gateway.signatures = mutableListOf(null, null)
        val result = handler.execute(arguments("up"))
        assertFalse(result.booleanOrFalse("moved"))
        assertFalse(result.booleanOrFalse("verified"))
    }

    /** 翻页与小幅滚动使用不同位移长度。 */
    @Test
    fun `幅度决定位移长度`() = runBlocking {
        gateway.signatures = mutableListOf("a", "a", "a", "a")
        handler.execute(arguments("down", "page"))
        handler.execute(arguments("down", "small"))
        val page = gateway.swipes[0]
        val small = gateway.swipes[1]
        assertEquals(1440f, page.first.y - page.second.y)
        assertEquals(600f, small.first.y - small.second.y)
    }

    /** 滑动手势失败时返回动作失败。 */
    @Test
    fun `滑动失败时返回动作失败`() = runBlocking {
        gateway.swipeResult = false
        val result = handler.execute(arguments("down"))
        assertEquals(AgentToolErrorCodes.ACTION_FAILED, result.codeOrNull())
    }

    /** 屏幕尺寸不可用时返回屏幕几何缺失。 */
    @Test
    fun `屏幕尺寸不可用时返回几何缺失`() = runBlocking {
        gateway.screen = null
        val result = handler.execute(arguments("down"))
        assertEquals(AgentToolErrorCodes.SCREEN_GEOMETRY_UNAVAILABLE, result.codeOrNull())
    }
}