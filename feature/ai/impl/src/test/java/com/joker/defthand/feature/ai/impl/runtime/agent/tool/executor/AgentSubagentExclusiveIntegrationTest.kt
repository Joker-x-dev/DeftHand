package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSessionRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSettingsDataSource
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentConcurrencyPool
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentExecutor
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContext
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunToolHandler
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore
import com.joker.defthand.feature.ai.impl.runtime.subagent.newSubagentSettingsState
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import javax.inject.Provider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.junit.Test

/**
 * 主循环工具分发与子智能体运行时的共享互斥集成测试。
 *
 * 使用同一真实 [AgentToolDispatcher] 与 [AgentToolExclusiveGate]，验证父调用派发入口释放闸门后，
 * 子任务内的设备工具仍可经过同一闸门执行，且父任务的其他并行调用不会重入死锁。
 */
class AgentSubagentExclusiveIntegrationTest {

    /** 构造真实分发器与子智能体工具。 */
    private fun fixture(): Fixture {
        val registry = FakeAgentToolRequirementRegistry(
            mapOf(
                "subagent" to LocalToolRequirement(RootRequirement.NONE),
                "tap" to LocalToolRequirement(RootRequirement.NONE, accessibility = true),
                "read_file" to LocalToolRequirement(RootRequirement.NONE),
            ),
        )
        val gateway = FakeAgentToolActionGateway()
        val observations = AgentToolObservationStore()
        val tapHandler = TapToolHandler(AgentCoordinateResolver(gateway, observations), gateway)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val settings: SubagentSettingsState = newSubagentSettingsState(scope, FakeSubagentSettingsDataSource())
        val holder = SubagentRunContextHolder()
        val config = ModelConfig(
            providerId = "primary",
            providerName = "主供应商",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            baseUrl = "https://primary.example",
            apiKey = "key",
            model = "primary-model",
            modelDisplayName = "Primary Model",
            contextWindow = 128_000,
            systemPrompt = "parent system prompt",
            terminalTools = true,
            browserTools = true,
            deviceDirectTools = true,
            subagentTools = true,
        )
        lateinit var dispatcher: AgentToolDispatcher
        val executor = SubagentExecutor(
            runStream = AgentRunStream { request ->
                flow {
                    // 子模型先发起受保护设备工具，再正常结束以供父任务收到成功结果。
                    val result = request.toolExecutor.executeSuspend(
                        ToolCall("child-tap", "tap", "{\"x\":10,\"y\":20,\"coordinate_space\":\"screen\"}", 1),
                    )
                    if (result.content.contains("\"ok\":true")) childToolSucceeded.complete(true)
                    val text = "子任务已完成"
                    val transcript = listOf(ConversationMessage(AgentMessageRoles.USER, request.prompt), ConversationMessage(AgentMessageRoles.ASSISTANT, text))
                    request.onTranscriptChanged?.invoke(transcript)
                    emit(AgentEvent.RunFinished(1, text.length))
                    request.onCompleted(ModelResponse.Text(content = text, transcript = transcript))
                }
            },
            sessionStore = SubagentSessionStore(FakeSubagentSessionRepository()),
            concurrencyPool = SubagentConcurrencyPool(),
            runContextHolder = holder,
            settingsState = settings,
            requirementRegistry = registry,
            baseToolExecutor = Provider { dispatcher },
        )
        val runHandler = SubagentRunToolHandler(executor)
        dispatcher = AgentToolDispatcher(listOf(runHandler, tapHandler), registry, gateway)
        val parentControl = CoordinatedRunControl()
        holder.publish(
            SubagentRunContext(
                parentRunId = "parent-run",
                parentControl = parentControl,
                sessionScopeKey = "scope-1",
                conversationId = "conv-1",
                sessionId = "parent-session",
                config = config,
                capabilities = AgentToolCapabilities(rootAvailable = false, accessibilityAvailable = true),
                catalogOptions = AgentToolCatalogOptions(terminalTools = true, browserTools = true, subagentTools = true),
                extensions = AgentPromptExtensions.EMPTY,
                capabilitiesProvider = null,
                resolveConfig = { _, _ -> config },
                forkHistoryProvider = { emptyList() },
            ),
        )
        return Fixture(dispatcher, gateway, runHandler)
    }

    /** 子模型执行受保护工具完成后返回是否成功的信号。 */
    private val childToolSucceeded = CompletableDeferred<Boolean>()

    /** 父主循环分派 subagent 后子任务内 tap 能取得同一共享闸门且完成。 */
    @Test
    fun `父调用 subagent 后子任务仍可执行共享互斥设备工具`() = runBlocking {
        val fixture = fixture()
        val result = withTimeout(10_000) {
            fixture.dispatcher.executeSuspend(
                ToolCall(
                    id = "parent-subagent",
                    name = "subagent",
                    argumentsJson = "{\"description\":\"检查设备\",\"prompt\":\"执行一次点击\"}",
                    round = 1,
                ),
            )
        }
        assertTrue(result.content.contains("\"ok\":true"), result.content)
        assertEquals(true, childToolSucceeded.isCompleted)
        assertEquals(listOf(AgentToolPoint(10f, 20f)), fixture.gateway.taps)
    }

    /** 测试装置。 */
    private data class Fixture(
        val dispatcher: AgentToolDispatcher,
        val gateway: FakeAgentToolActionGateway,
        val runHandler: SubagentRunToolHandler,
    )
}
