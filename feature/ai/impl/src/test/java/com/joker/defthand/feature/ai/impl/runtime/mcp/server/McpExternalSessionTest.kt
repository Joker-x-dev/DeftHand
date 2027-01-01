package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentSuspendingToolExecutor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentExecutionPolicy
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import kotlin.coroutines.coroutineContext
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.ScriptedAgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.TestRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.assistantText
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.assistantToolCalls
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.loopRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.loopTool
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.newAgentLoop
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolExclusiveGate
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolHandler
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolDispatcher
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolObservationStore
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentCoordinateResolver
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.EmptyArguments
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentToolActionGateway
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.TapToolHandler
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * 本地 MCP 外部会话的共享互斥与取消测试。
 *
 * 通过真实工具聚合器与内置主循环驱动受保护屏幕操作，验证外部调用与内置调用不会同时进入，
 * 以及关闭会话、更新令牌时在途调用取消且后续调用按约定被拒绝。
 *
 * @author Joker.X
 */
class McpExternalSessionTest {

    /** 外部调用只继承自身授权，调用中撤销后立即失效。 */
    @Test
    fun externalPrivilegeIsScopedToCall() {
        var allowed = true
        val executor = object : AgentSuspendingToolExecutor {
            /** 检查当前调用携带的权限上限。 */
            override suspend fun runTool(toolCall: ToolCall): ToolResult {
                val policy = requireNotNull(coroutineContext[AgentExecutionPolicy])
                assertFalse(policy.allows(PrivilegeSource.ROOT))
                val before = policy.allows(PrivilegeSource.SHELL)
                allowed = false
                assertFalse(policy.allows(PrivilegeSource.SHELL))
                return ToolResult(before.toString())
            }
        }
        McpExternalSession(executor).use { session ->
            val args = buildJsonObject { }
            assertEquals("true", session.execute("network_info", args) { source ->
                allowed && source == PrivilegeSource.SHELL
            }.content)
            allowed = true
            assertEquals("false", session.execute("network_info", args).content)
        }
    }


    /** 可重复等待的测试信号，打开后所有等待方立即恢复且保持打开。 */
    private class Signal {
        /** 打开状态。 */
        private val opened = MutableStateFlow(false)

        /** 等待信号打开。 */
        suspend fun await() {
            opened.first { it }
        }

        /** 打开信号，唤醒所有当前与后续等待方。 */
        fun open() {
            opened.value = true
        }
    }

    /** 构建包含真实点击处理器的工具聚合器。 */
    private fun tapDispatcher(
        gateway: FakeAgentToolActionGateway,
        gate: AgentToolExclusiveGate = AgentToolExclusiveGate(),
    ): AgentToolDispatcher {
        val observations = AgentToolObservationStore()
        val registry = FakeAgentToolRequirementRegistry(
            mapOf("tap" to LocalToolRequirement(RootRequirement.NONE, accessibility = true)),
        )
        return AgentToolDispatcher(
            handlers = listOf(TapToolHandler(AgentCoordinateResolver(gateway, observations), gateway)),
            registry = registry,
            gateway = gateway,
            exclusiveGate = gate,
        )
    }

    /** 构建只注册指定处理器的工具聚合器。 */
    private fun dispatcherFor(
        handler: AgentToolHandler<*>,
        gateway: FakeAgentToolActionGateway = FakeAgentToolActionGateway(),
    ): AgentToolDispatcher = AgentToolDispatcher(
        handlers = listOf(handler),
        registry = FakeAgentToolRequirementRegistry(
            mapOf(handler.name to LocalToolRequirement(RootRequirement.NONE)),
        ),
        gateway = gateway,
    )

    /** 点击参数。 */
    private fun tapArguments(): JsonObject = buildJsonObject {
        put("x", 10)
        put("y", 20)
        put("coordinate_space", "screen")
    }

    @Test
    fun `external call waits for built-in agent screen operation`() = runBlocking<Unit> {
        val gateway = FakeAgentToolActionGateway()
        val gate = AgentToolExclusiveGate()
        val dispatcher = tapDispatcher(gateway, gate)
        val inside = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val builtInEntered = Signal()
        val releaseBuiltIn = Signal()
        val hookCalls = AtomicInteger(0)
        gateway.onTap = {
            val active = inside.incrementAndGet()
            peak.updateAndGet { maxOf(it, active) }
            try {
                if (hookCalls.incrementAndGet() == 1) {
                    builtInEntered.open()
                    releaseBuiltIn.await()
                }
            } finally {
                inside.decrementAndGet()
            }
        }
        var rounds = 0
        val client = ScriptedAgentProviderClient { _, _ ->
            rounds += 1
            if (rounds == 1) {
                assistantToolCalls(ToolCall("call-a", "tap", tapArguments().toString()))
            } else {
                assistantText("完成")
            }
        }
        val loop = newAgentLoop(client, loopTool("tap"))
        val loopJob = launch(Dispatchers.Default) {
            loop.run(loopRequest(executor = dispatcher, control = TestRunControl())).collect { }
        }
        val session = McpExternalSession(executor = dispatcher)
        try {
            withTimeout(5_000) { builtInEntered.await() }
            val external = async(Dispatchers.Default) { session.execute("tap", tapArguments()) }
            // 内置调用仍在受保护段内时，外部调用保持等待且没有进入处理器
            delay(250)
            assertFalse(external.isCompleted)
            assertEquals(1, peak.get())
            assertEquals(1, hookCalls.get())
            releaseBuiltIn.open()
            external.await()
            withTimeout(5_000) { loopJob.join() }
            assertEquals(1, peak.get())
            assertEquals(2, gateway.taps.size)
            assertEquals(2, rounds)
        } finally {
            releaseBuiltIn.open()
            session.close()
            loopJob.cancel()
        }
    }

    @Test
    fun `parallel built-in tools and external call share one exclusive scope`() = runBlocking<Unit> {
        val gateway = FakeAgentToolActionGateway()
        val dispatcher = tapDispatcher(gateway, AgentToolExclusiveGate())
        val inside = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val release = Signal()
        val firstEntered = Signal()
        gateway.onTap = {
            peak.updateAndGet { maxOf(it, inside.incrementAndGet()) }
            firstEntered.open()
            try {
                release.await()
            } finally {
                inside.decrementAndGet()
            }
        }
        val session = McpExternalSession(executor = dispatcher)
        try {
            val builtInA = launch(Dispatchers.Default) { dispatcher.runTool(ToolCall("a", "tap", tapArguments().toString())) }
            val builtInB = launch(Dispatchers.Default) { dispatcher.runTool(ToolCall("b", "tap", tapArguments().toString())) }
            val external = async(Dispatchers.Default) { session.execute("tap", tapArguments()) }
            withTimeout(5_000) { firstEntered.await() }
            delay(250)
            assertEquals(1, peak.get())
            assertEquals(1, inside.get())
            assertFalse(external.isCompleted)
            release.open()
            external.await()
            builtInA.join()
            builtInB.join()
            assertEquals(1, peak.get())
            assertEquals(3, gateway.taps.size)
        } finally {
            release.open()
            session.close()
        }
    }

    @Test
    fun `closing session cancels in-flight tool and rejects next call`() = runBlocking<Unit> {
        val entered = Signal()
        val finalized = Signal()
        val handler = object : AgentToolHandler<EmptyArguments>("tap", EmptyArguments.serializer()) {
            val executions = AtomicInteger(0)
            override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
                executions.incrementAndGet()
                entered.open()
                try {
                    awaitCancellation()
                } finally {
                    finalized.open()
                }
            }
        }
        val session = McpExternalSession(executor = dispatcherFor(handler))
        val call = async(Dispatchers.Default) {
            runCatching { session.execute("tap", JsonObject(emptyMap())) }
        }
        withTimeout(5_000) { entered.await() }
        session.close()
        withTimeout(5_000) { finalized.await() }
        val result = withTimeout(5_000) { call.await() }
        assertIs<McpServerStoppedException>(result.exceptionOrNull())
        assertEquals(1, handler.executions.get())
        assertFailsWith<McpServerStoppedException> { session.execute("tap", JsonObject(emptyMap())) }
        assertEquals(1, handler.executions.get())
    }

    @Test
    fun `closing session cancels call waiting for shared gate without entering handler`() = runBlocking<Unit> {
        val builtInEntered = Signal()
        val releaseBuiltIn = Signal()
        val holder = object : AgentToolHandler<EmptyArguments>("tap", EmptyArguments.serializer()) {
            override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
                builtInEntered.open()
                releaseBuiltIn.await()
                return AgentToolOutcome.success { put("released", true) }
            }
        }
        val externalEntered = AtomicInteger(0)
        val waiter = object : AgentToolHandler<EmptyArguments>("wait", EmptyArguments.serializer()) {
            override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
                externalEntered.incrementAndGet()
                return AgentToolOutcome.success { put("entered", true) }
            }
        }
        val gateway = FakeAgentToolActionGateway()
        val dispatcher = AgentToolDispatcher(
            handlers = listOf(holder, waiter),
            registry = FakeAgentToolRequirementRegistry(
                mapOf(
                    "tap" to LocalToolRequirement(RootRequirement.NONE),
                    "wait" to LocalToolRequirement(RootRequirement.NONE),
                ),
            ),
            gateway = gateway,
        )
        val builtIn = launch(Dispatchers.Default) {
            dispatcher.runTool(ToolCall("built-in", "tap", "{}"))
        }
        val session = McpExternalSession(executor = dispatcher)
        try {
            withTimeout(5_000) { builtInEntered.await() }
            val external = async(Dispatchers.Default) {
                runCatching { session.execute("wait", JsonObject(emptyMap())) }
            }
            delay(250)
            assertFalse(external.isCompleted)
            session.close()
            val result = withTimeout(5_000) { external.await() }
            assertIs<McpServerStoppedException>(result.exceptionOrNull())
            releaseBuiltIn.open()
            builtIn.join()
            assertEquals(0, externalEntered.get())
        } finally {
            releaseBuiltIn.open()
            session.close()
            builtIn.cancel()
        }
    }

    @Test
    fun `token rotation cancels in-flight call and keeps session usable for fresh calls`() = runBlocking<Unit> {
        val started = Signal()
        val finalized = Signal()
        val handler = object : AgentToolHandler<EmptyArguments>("tap", EmptyArguments.serializer()) {
            val executions = AtomicInteger(0)
            override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
                if (executions.incrementAndGet() == 1) {
                    started.open()
                    try {
                        awaitCancellation()
                    } finally {
                        finalized.open()
                    }
                }
                return AgentToolOutcome.success { put("fresh", true) }
            }
        }
        val session = McpExternalSession(executor = dispatcherFor(handler))
        val oldCall = async(Dispatchers.Default) {
            runCatching { session.execute("tap", JsonObject(emptyMap())) }
        }
        try {
            withTimeout(5_000) { started.await() }
            session.cancelInFlight()
            withTimeout(5_000) { finalized.await() }
            assertIs<McpServerStoppedException>(withTimeout(5_000) { oldCall.await() }.exceptionOrNull())
            val fresh = session.execute("tap", JsonObject(emptyMap()))
            assertTrue(fresh.content.contains("\"fresh\":true"))
            assertEquals(2, handler.executions.get())
        } finally {
            session.close()
        }
        assertFailsWith<McpServerStoppedException> { session.execute("tap", JsonObject(emptyMap())) }
    }
}
