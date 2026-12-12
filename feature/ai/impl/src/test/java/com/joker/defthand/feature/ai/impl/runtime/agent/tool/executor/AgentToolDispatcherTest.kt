package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 工具执行聚合器测试。
 *
 * 覆盖未知工具、已登记但未接入、无障碍能力缺失、参数非对象、成功标记、敏感标记传递与
 * 执行异常收敛，确认未实现工具不会静默成功。
 *
 * @author Joker.X
 */
class AgentToolDispatcherTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 观察快照仓库。 */
    private val observations = AgentToolObservationStore()

    /** 点击执行器。 */
    private val tapHandler = TapToolHandler(AgentCoordinateResolver(gateway, observations), gateway)

    /** 需求注册表。 */
    private val registry = FakeAgentToolRequirementRegistry(
        mapOf(
            "tap" to LocalToolRequirement(RootRequirement.NONE, accessibility = true),
            "scroll" to LocalToolRequirement(RootRequirement.NONE, accessibility = true),
            "get_clipboard" to LocalToolRequirement(RootRequirement.NONE),
            "boom" to LocalToolRequirement(RootRequirement.NONE),
        ),
    )

    /** 工具调用。 */
    private fun call(name: String, argumentsJson: String = "{}"): ToolCall =
        ToolCall(id = "call-1", name = name, argumentsJson = argumentsJson)

    /** 未登记工具返回未知工具错误。 */
    @Test
    fun `未登记工具返回未知工具错误`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(call("nope"))
        assertEquals(AgentToolErrorCodes.UNKNOWN_TOOL, result.payload()["code"]?.jsonPrimitive?.content)
    }

    /** 已登记但未接入的工具返回未实现错误。 */
    @Test
    fun `已登记未接入返回未实现错误`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(call("scroll", "{\"direction\":\"down\"}"))
        assertEquals(
            AgentToolErrorCodes.TOOL_NOT_IMPLEMENTED,
            result.payload()["code"]?.jsonPrimitive?.content,
        )
    }

    /** 无障碍未连接时拒绝依赖无障碍的工具。 */
    @Test
    fun `无障碍未连接时拒绝执行`() = runBlocking {
        gateway.connected = false
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(call("tap", "{\"x\":10,\"y\":20,\"coordinate_space\":\"screen\"}"))
        assertEquals(
            AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
            result.payload()["code"]?.jsonPrimitive?.content,
        )
        assertEquals(0, gateway.taps.size)
    }

    /** 参数不是 JSON 对象时返回参数错误。 */
    @Test
    fun `参数非对象时返回参数错误`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(call("tap", "[]"))
        assertEquals(
            AgentToolErrorCodes.INVALID_ARGUMENTS,
            result.payload()["code"]?.jsonPrimitive?.content,
        )
    }

    /** 成功结果回填 ok 标记与载荷。 */
    @Test
    fun `成功结果回填 ok 标记`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(
            call("tap", "{\"x\":10,\"y\":20,\"coordinate_space\":\"screen\"}"),
        )
        val payload = result.payload()
        assertEquals("true", payload["ok"]?.jsonPrimitive?.content)
        assertEquals("10", payload["x"]?.jsonPrimitive?.content)
        assertFalse(result.sensitive)
    }

    /** 剪贴板读取结果标记为敏感。 */
    @Test
    fun `剪贴板结果标记敏感`() = runBlocking {
        gateway.clipboardRead = AgentClipboardRead.Text("secret")
        val dispatcher = AgentToolDispatcher(
            listOf(GetClipboardToolHandler(gateway)),
            registry,
            gateway,
        )
        val result = dispatcher.dispatch(call("get_clipboard", ""))
        assertTrue(result.sensitive)
        assertTrue(result.content.contains("secret"))
    }

    /** 外部注册工具的失败结果同样标记敏感。 */
    @Test
    fun `外部工具失败同样标记敏感`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        val result = dispatcher.dispatch(call("mcp_weather"))
        assertEquals(
            AgentToolErrorCodes.UNKNOWN_TOOL,
            result.payload()["code"]?.jsonPrimitive?.content,
        )
        assertTrue(result.sensitive)
    }

    /** 执行异常转换为结构化失败。 */
    @Test
    fun `执行异常转换为结构化失败`() = runBlocking {
        val dispatcher = AgentToolDispatcher(listOf(ThrowingHandler()), registry, gateway)
        val result = dispatcher.dispatch(call("boom"))
        assertEquals(
            AgentToolErrorCodes.TOOL_EXECUTION_FAILED,
            result.payload()["code"]?.jsonPrimitive?.content,
        )
    }

    /** 已接入工具名集合可枚举。 */
    @Test
    fun `已接入工具名可枚举`() {
        val dispatcher = AgentToolDispatcher(listOf(tapHandler), registry, gateway)
        assertEquals(setOf("tap"), dispatcher.supportedToolNames)
    }

    /**
     * 抛出异常的测试执行器。
     *
     * @author Joker.X
     */
    private class ThrowingHandler : AgentToolHandler<EmptyArguments>(
        name = "boom",
        argumentsSerializer = EmptyArguments.serializer(),
    ) {

        override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome =
            throw IllegalStateException("内部异常")
    }
}
