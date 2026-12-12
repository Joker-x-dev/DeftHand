package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import java.util.concurrent.CancellationException
import javax.inject.Provider
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.execute

/**
 * 子代理执行器测试。
 *
 * 覆盖嵌套运行的目录裁剪、结论回传、进度登记、失败隔离、递归禁止、并发上限与上下文缺失：
 * 子代理失败不得向上抛出，只有协程取消继续传播。
 *
 * @author Joker.X
 */
class SubagentExecutorTest {

    /** 工具需求注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 继承上下文持有者。 */
    private val holder = SubagentRunContextHolder()

    /** 活动登记表。 */
    private val activities = SubagentActivityRegistry()

    /** 并发闸门。 */
    private val gate = SubagentConcurrencyGate()

    /** 转交主执行层的工具名。 */
    private val delegated = mutableListOf<String>()

    /** 主执行层返回固定成功结果。 */
    private val baseExecutor = ToolExecutor { call ->
        delegated += call.name
        ToolResult(content = "{\"ok\":true}")
    }

    /** 构造待测执行器。 */
    private fun executor(
        stream: AgentRunStream,
        profiles: FakeSubagentProfileRepository = FakeSubagentProfileRepository(),
    ): SubagentExecutor = SubagentExecutor(
        runStream = stream,
        toolCatalog = DefaultAgentToolCatalog(
            registry = registry,
            sections = DefaultAgentToolCatalog.defaultSections(),
        ),
        profileCatalog = SubagentProfileCatalog(profiles),
        runContextHolder = holder,
        activities = activities,
        concurrencyGate = gate,
        baseToolExecutor = Provider { baseExecutor },
    )

    /** 发布继承上下文。 */
    private fun publishContext() {
        holder.publish(
            SubagentRunContext(
                config = ModelConfig(
                    baseUrl = "https://api.example.com",
                    apiKey = "key",
                    model = "test-model",
                    systemPrompt = "",
                ),
                capabilities = AgentToolCapabilities(rootAvailable = true),
                catalogOptions = AgentToolCatalogOptions(terminalTools = true),
            ),
        )
    }

    /** 构造成功事件流并回传嵌套运行输入。 */
    private fun successStream(captured: (AgentRunRequest) -> Unit): AgentRunStream =
        AgentRunStream { request ->
            captured(request)
            flow {
                emit(AgentEvent.RunStarted(0, 0, 4, false))
                emit(AgentEvent.RoundStarted(1, 2))
                emit(AgentEvent.ToolStarted(1, "call-1", "read_file", "{\"path\":\"a.txt\"}"))
                emit(AgentEvent.ToolFinished(1, "call-1", "read_file", "ok", 0, 0, success = true))
                emit(AgentEvent.AssistantBlockDelta(1, AgentEvent.AssistantBlockKind.TEXT, 0, 4, "结论"))
                request.onCompleted(ModelResponse.Text(content = "结论正文"))
                emit(AgentEvent.RunFinished(1, 4))
            }
        }

    /** 嵌套运行按档案裁剪工具并回传结论。 */
    @Test
    fun `嵌套运行裁剪工具并回传结论`() = runBlocking {
        publishContext()
        var request: AgentRunRequest? = null
        val result = executor(successStream { captured -> request = captured })
            .execute(profileName = "explore", task = "找出异常日志", description = "检索证据")

        assertTrue(result.successful)
        assertEquals("结论正文", result.output)
        assertEquals(1, result.toolCalls)
        assertEquals(SubagentStatus.COMPLETED, activities.snapshotOf(result.subagentId)?.status)

        val nested = assertNotNull(request)
        // 子代理自身不发布子代理工具，嵌套深度因此固定为 1 层。
        assertFalse(nested.catalogOptions.subagentTools)
        assertTrue(nested.catalogOptions.disabledTools.containsAll(SubagentToolNames.ALL))
        // 只读档案不发布写入工具。
        assertTrue(nested.catalogOptions.disabledTools.contains("write_file"))
        assertFalse(nested.catalogOptions.disabledTools.contains("read_file"))
        // 系统提示替换为子代理身份与档案角色指令。
        assertTrue(nested.config.systemPrompt.contains("子代理"))
        assertTrue(nested.config.systemPrompt.contains("explore"))
    }

    /** 子代理失败转换为结果而不抛出。 */
    @Test
    fun `子代理失败不污染主链路`() = runBlocking {
        publishContext()
        val stream = AgentRunStream { request ->
            flow {
                emit(AgentEvent.RoundStarted(1, 2))
                request.onCompleted(ModelResponse.Text(content = ""))
                emit(AgentEvent.RunFailed(1, "MODEL_FAILED", "服务商返回错误", retryable = false))
            }
        }
        val result = executor(stream)
            .execute(profileName = "explore", task = "找出异常日志", description = "检索证据")

        assertFalse(result.successful)
        assertEquals(SubagentStatus.FAILED, result.status)
        assertEquals(SubagentErrorCodes.RUN_FAILED, result.errorCode)
        assertTrue(result.errorMessage.contains("服务商返回错误"))
    }

    /** 嵌套运行内禁止再次发起子代理。 */
    @Test
    fun `子代理内禁止递归派发`() = runBlocking {
        publishContext()
        var recursion: ToolResult? = null
        val stream = AgentRunStream { request ->
            flow {
                emit(AgentEvent.RoundStarted(1, 2))
                recursion = request.toolExecutor.execute(
                    ToolCall(id = "call-1", name = SubagentToolNames.RUN, argumentsJson = "{}"),
                )
                request.onCompleted(ModelResponse.Text(content = "结论"))
                emit(AgentEvent.RunFinished(1, 2))
            }
        }
        executor(stream).execute("explore", "任务", "标签")

        val payload = assertNotNull(recursion)
        assertTrue(payload.content.contains(SubagentErrorCodes.RECURSION_DENIED))
        assertFalse(delegated.contains(SubagentToolNames.RUN))
    }

    /** 档案未授权的工具在子代理内被拒绝。 */
    @Test
    fun `未授权工具被拒绝`() = runBlocking {
        publishContext()
        var forbidden: ToolResult? = null
        val stream = AgentRunStream { request ->
            flow {
                emit(AgentEvent.RoundStarted(1, 2))
                forbidden = request.toolExecutor.execute(
                    ToolCall(id = "call-1", name = "tap", argumentsJson = "{}"),
                )
                request.onCompleted(ModelResponse.Text(content = "结论"))
                emit(AgentEvent.RunFinished(1, 2))
            }
        }
        executor(stream).execute("explore", "任务", "标签")

        assertTrue(assertNotNull(forbidden).content.contains(SubagentErrorCodes.TOOL_FORBIDDEN))
        assertFalse(delegated.contains("tap"))
    }

    /** 允许的工具转交主执行层。 */
    @Test
    fun `允许的工具转交主执行层`() = runBlocking {
        publishContext()
        var forwarded: ToolResult? = null
        val stream = AgentRunStream { request ->
            flow {
                emit(AgentEvent.RoundStarted(1, 2))
                forwarded = request.toolExecutor.execute(
                    ToolCall(id = "call-1", name = "read_file", argumentsJson = "{}"),
                )
                request.onCompleted(ModelResponse.Text(content = "结论"))
                emit(AgentEvent.RunFinished(1, 2))
            }
        }
        executor(stream).execute("explore", "任务", "标签")

        assertEquals("{\"ok\":true}", assertNotNull(forwarded).content)
        assertTrue(delegated.contains("read_file"))
    }

    /** 并发已满时确定失败并给出原因码。 */
    @Test
    fun `并发已满返回限制`() = runBlocking {
        publishContext()
        repeat(SubagentConcurrencyGate.MAX_CONCURRENT) { gate.tryAcquire() }
        val result = executor(successStream {})
            .execute(profileName = "explore", task = "任务", description = "标签")
        assertEquals(SubagentErrorCodes.CONCURRENCY_LIMIT, result.errorCode)
        assertEquals(SubagentStatus.FAILED, result.status)
    }

    /** 缺少继承上下文时给出明确失败。 */
    @Test
    fun `缺少继承上下文返回失败`() = runBlocking {
        holder.publish(null)
        val result = executor(successStream {})
            .execute(profileName = "explore", task = "任务", description = "标签")
        assertEquals(SubagentErrorCodes.CONTEXT_UNAVAILABLE, result.errorCode)
    }

    /** 档案不存在或已停用时给出明确失败。 */
    @Test
    fun `档案不可用返回失败`() = runBlocking {
        publishContext()
        val profiles = FakeSubagentProfileRepository(
            SubagentBuiltinProfiles.ALL.map { profile ->
                if (profile.name == "plan") profile.copy(enabled = false) else profile
            },
        )
        val result = executor(successStream {}, profiles)
            .execute(profileName = "plan", task = "任务", description = "标签")
        assertEquals(SubagentErrorCodes.PROFILE_UNAVAILABLE, result.errorCode)
    }

    /** 取消继续向上传播，不以失败结果吞掉。 */
    @Test
    fun `取消向上传播`() {
        publishContext()
        val stream = AgentRunStream {
            flow<AgentEvent> { throw CancellationException("父运行已取消") }
        }
        assertFailsWith<CancellationException> {
            runBlocking { executor(stream).execute("explore", "任务", "标签") }
        }
        // 取消路径同样归还并发名额。
        assertEquals(0, gate.activeCount.value)
    }

    /** 空任务描述被拒绝。 */
    @Test
    fun `空任务描述被拒绝`() = runBlocking {
        publishContext()
        val result = executor(successStream {}).execute("explore", "   ", "标签")
        assertEquals(SubagentErrorCodes.PROFILE_INVALID, result.errorCode)
    }
}
