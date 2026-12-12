package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 等待文本工具执行器测试。
 *
 * 使用假时钟推进等待时长：命中目标文本时返回节点编号，超时返回等待超时，
 * 通道不可用与正则语法非法分别返回对应原因码。
 *
 * @author Joker.X
 */
class WaitForTextToolHandlerTest {

    /** 假时钟。 */
    private var clock: Long = 0L

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway().apply {
        onPause = { duration -> clock += duration }
    }

    /** 待测执行器。 */
    private val handler = WaitForTextToolHandler(gateway, now = { clock })

    /** 请求参数。 */
    private fun arguments(
        text: String,
        timeoutMs: Int = 500,
        match: String? = null,
    ): kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("text", text)
        put("timeout_ms", timeoutMs)
        if (match != null) put("match", match)
    }

    /** 文本命中时返回节点编号。 */
    @Test
    fun `命中文本时返回节点编号`() = runBlocking {
        gateway.nodes = listOf(
            AgentToolNode(index = 3, text = "登录成功", bounds = AgentToolBounds(0, 0, 10, 10)),
        )
        val result = handler.execute(arguments("登录"))
        assertEquals(null, result.codeOrNull())
        assertEquals(3, result.intOrNull("index"))
    }

    /** 内容描述命中时返回节点编号。 */
    @Test
    fun `内容描述命中时返回节点编号`() = runBlocking {
        gateway.nodes = listOf(
            AgentToolNode(index = 5, desc = "返回按钮", bounds = AgentToolBounds(0, 0, 10, 10)),
        )
        val result = handler.execute(arguments("返回"))
        assertEquals(5, result.intOrNull("index"))
    }

    /** 超时返回等待超时。 */
    @Test
    fun `超时返回等待超时`() = runBlocking {
        gateway.nodes = emptyList()
        val result = handler.execute(arguments("登录", timeoutMs = 500))
        assertEquals(AgentToolErrorCodes.WAIT_TIMEOUT, result.codeOrNull())
        assertTrue(gateway.pauses.isNotEmpty())
    }

    /** 正则语法非法时返回参数错误。 */
    @Test
    fun `正则语法非法时返回参数错误`() = runBlocking {
        val result = handler.execute(arguments("(", match = "regex"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 通道不可用时返回无障碍不可用。 */
    @Test
    fun `通道不可用时返回无障碍不可用`() = runBlocking {
        gateway.nodes = null
        val result = handler.execute(arguments("登录"))
        assertEquals(AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE, result.codeOrNull())
    }

    /** 空白文本按参数错误处理。 */
    @Test
    fun `空白文本返回参数错误`() = runBlocking {
        val result = handler.execute(arguments("   "))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }
}
