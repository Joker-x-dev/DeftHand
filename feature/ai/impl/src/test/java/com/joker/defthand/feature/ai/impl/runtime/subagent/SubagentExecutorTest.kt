package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Provider
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 子智能体执行器测试。
 *
 * 覆盖只读沙箱、独立模型与继承上下文、续接与互斥校验、并发排队、步数上限、
 * 取消传播、单实例停止、进度事件、工具过滤与资源清理。
 */
class SubagentExecutorTest {

    private val repository = FakeSubagentSessionRepository()
    private val sessionStore = SubagentSessionStore(repository)
    private val pool = SubagentConcurrencyPool()
    private val holder = SubagentRunContextHolder()
    private val dataSource = FakeSubagentSettingsDataSource()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val settingsState: SubagentSettingsState = newSubagentSettingsState(scope, dataSource)
    private val requirementRegistry = DefaultAgentToolRequirementRegistry()
    private val parentControl = CoordinatedRunControl()
    private val delegated = CopyOnWriteArrayList<String>()
    private val baseExecutor = ToolExecutor { call ->
        delegated += call.name
        ToolResult(content = """{"ok":true,"tool":"${call.name}"}""")
    }
    private val capturedRequests = CopyOnWriteArrayList<AgentRunRequest>()
    private val progressEvents = CopyOnWriteArrayList<AgentEvent.SubagentProgress>()
    private var parentHistory: List<ConversationMessage> = emptyList()

    private var streamHandler: suspend (AgentRunRequest, FlowCollector<AgentEvent>) -> Unit = { request, emit ->
        completeWith(request, emit, "默认结论")
    }

    private val stream = AgentRunStream { request ->
        capturedRequests += request
        flow { streamHandler(request, this) }
    }

    private val primaryCapabilities = ModelReasoningCapabilities(
        supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
        canDisable = true,
    )

    private val primaryConfig = ModelConfig(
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
        deviceSensitiveReadTools = false,
        deviceSensitiveActionTools = false,
        thinkingEnabled = true,
        reasoningEffort = ReasoningEffort.MEDIUM,
        reasoningCapabilities = primaryCapabilities,
        autoCompactionEnabled = true,
        subagentTools = true,
    )

    private val secondaryConfig = primaryConfig.copy(
        providerId = "secondary",
        providerName = "快速供应商",
        baseUrl = "https://secondary.example",
        apiKey = "secondary-key",
        model = "secondary-model",
        modelDisplayName = "Secondary Model",
        systemPrompt = "secondary system prompt",
        terminalTools = false,
        browserTools = false,
        deviceDirectTools = false,
        deviceSensitiveReadTools = true,
        deviceSensitiveActionTools = true,
        subagentTools = false,
        reasoningEffort = ReasoningEffort.LOW,
    )

    private val extensions = AgentPromptExtensions.EMPTY
    private val catalogOptions = AgentToolCatalogOptions(
        terminalTools = true,
        browserTools = true,
        subagentTools = true,
    )

    private fun publishContext(parent: CoordinatedRunControl = parentControl): SubagentRunContext {
        val context = SubagentRunContext(
            parentRunId = "parent-run",
            parentControl = parent,
            sessionScopeKey = "scope-1",
            conversationId = "conv-1",
            sessionId = "parent-session",
            config = primaryConfig,
            capabilities = AgentToolCapabilities(rootAvailable = false, accessibilityAvailable = true),
            catalogOptions = catalogOptions,
            extensions = extensions,
            capabilitiesProvider = null,
            resolveConfig = { settings, forked ->
                SubagentModelConfigResolver.resolve(primaryConfig, settings, forked) { id ->
                    if (id == "secondary") secondaryConfig else null
                }
            },
            forkHistoryProvider = { parentHistory },
        )
        holder.publish(context)
        return context
    }

    private fun executor(): SubagentExecutor {
        publishContext()
        return SubagentExecutor(
            runStream = stream,
            sessionStore = sessionStore,
            concurrencyPool = pool,
            runContextHolder = holder,
            settingsState = settingsState,
            requirementRegistry = requirementRegistry,
            baseToolExecutor = Provider { baseExecutor },
        )
    }

    private fun args(
        prompt: String = "检查项目配置",
        description: String = "检查配置",
        name: String = "",
        readonly: Boolean = false,
        fork: Boolean = false,
        resume: String = "",
    ) = SubagentRunArguments(
        description = description,
        name = name,
        prompt = prompt,
        readonly = readonly,
        fork = fork,
        resume = resume,
    )

    private suspend fun SubagentExecutor.run(
        arguments: SubagentRunArguments,
        toolCallId: String = "call-1",
        round: Int = 1,
    ): AgentToolOutcome = execute(
        arguments = arguments,
        parentToolCallId = toolCallId,
        parentRound = round,
        onProgress = { event -> progressEvents += event },
    )

    private suspend fun completeWith(
        request: AgentRunRequest,
        emit: FlowCollector<AgentEvent>,
        content: String,
        transcriptWithoutPrompt: List<ConversationMessage> = emptyList(),
    ) {
        emit.emit(AgentEvent.RunStarted(0, 0, 3, request.config.terminalTools))
        emit.emit(AgentEvent.RoundStarted(1, 1))
        emit.emit(
            AgentEvent.AssistantBlockDelta(
                round = 1,
                kind = AgentEvent.AssistantBlockKind.TEXT,
                index = 0,
                deltaChars = content.length,
                delta = content,
            ),
        )
        val transcript = listOf(ConversationMessage(AgentMessageRoles.USER, request.prompt)) + transcriptWithoutPrompt +
            ConversationMessage(AgentMessageRoles.ASSISTANT, content)
        request.onTranscriptChanged?.invoke(transcript)
        emit.emit(AgentEvent.RoundFinished(1, "END_TURN"))
        emit.emit(AgentEvent.RunFinished(1, content.length))
        request.onCompleted(ModelResponse.Text(content = content, transcript = transcript))
    }

    private fun AgentToolOutcome.ok(): Boolean? = payload["ok"]?.jsonPrimitive?.booleanOrNull
    private fun AgentToolOutcome.code(): String? = payload["code"]?.jsonPrimitive?.contentOrNull
    private fun AgentToolOutcome.str(key: String): String? = payload[key]?.jsonPrimitive?.contentOrNull
    private fun AgentToolOutcome.flag(key: String): Boolean? = payload[key]?.jsonPrimitive?.booleanOrNull

    private suspend fun awaitCondition(message: String, condition: () -> Boolean) {
        withTimeout(5_000) {
            while (!condition()) yield()
        }
    }

    private fun AgentToolOutcome.terminalSnapshot(): SubagentActivitySnapshot =
        assertNotNull(SubagentActivitySnapshot.decode(command), "终态快照应为合法 JSON")

    @Test
    fun `只读沙箱在执行器入口拦截写入设备修改GUI表单与MCP并放行只读工具`() = runBlocking {
        val executor = executor()
        val results = mutableListOf<ToolResult>()
        streamHandler = { request, emit ->
            val blocked = listOf(
                "write_file" to """{"path":"a.txt","content":"x"}""",
                "edit_file" to """{"path":"a.txt"}""",
                "set_volume" to "{}",
                "set_setting" to "{}",
                "set_alarm" to "{}",
                "tap" to "{}",
                "type_text" to "{}",
                "get_clipboard" to "{}",
                "browser_use" to """{"action":"type","selector":"input","text":"x"}""",
                "browser_use" to """{"action":"click","selector":"button"}""",
                "mcp_files_create" to "{}",
            )
            blocked.forEachIndexed { index, (name, arguments) ->
                results += request.toolExecutor.executeSuspend(ToolCall("blocked-$index", name, arguments, 1))
            }
            results += request.toolExecutor.executeSuspend(ToolCall("allow-1", "read_file", """{"path":"a.txt"}""", 1))
            results += request.toolExecutor.executeSuspend(
                ToolCall("allow-2", "browser_use", """{"action":"get_readable"}""", 1),
            )
            completeWith(request, emit, "只读取证结论")
        }
        val outcome = executor.run(args(readonly = true))
        assertEquals(true, outcome.ok())
        assertEquals(listOf("read_file", "browser_use"), delegated.toList())
        val blockedResults = results.dropLast(2)
        blockedResults.forEach { result ->
            assertTrue(result.content.contains(SubagentErrorCodes.READONLY_LOCKED), result.content)
        }
        assertTrue(results[2].content.contains("设备状态"))
        assertTrue(results[3].content.contains("设备状态"))
        assertTrue(results[0].content.contains("写入或修改文件"))
        // 终态快照以实际生效的只读模式记录。
        val lastProgress = progressEvents.last()
        assertTrue(SubagentActivitySnapshot.decode(lastProgress.snapshotJson)!!.readonly)
    }

    @Test
    fun `非只读子任务允许基础写工具但禁止嵌套与主会话专权工具`() = runBlocking {
        val executor = executor()
        val results = mutableListOf<ToolResult>()
        streamHandler = { request, emit ->
            results += request.toolExecutor.executeSuspend(
                ToolCall("nested", "subagent", """{"description":"递归","prompt":"递归"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("legacy", "subagent_profile", "{}", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("memory", "memory_write", """{"content":"x"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("automation", "manage_automation", """{"op":"macro.list"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("image", "generate_image", """{"prompt":"画一只猫"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("schedule", "scheduled_tasks", """{"action":"list"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("schedule-memo", "scheduled_task_update_memo", """{"memo":"x"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("schedule-report", "scheduled_task_report", """{"content":"x"}""", 1),
            )
            results += request.toolExecutor.executeSuspend(
                ToolCall("write", "write_file", """{"path":"a.txt","content":"x"}""", 1),
            )
            completeWith(request, emit, "完成修改")
        }
        val outcome = executor.run(args())
        assertEquals(true, outcome.ok())
        // 可执行模式信封同样告知模型主会话专权边界，避免无效尝试。
        val envelope = capturedRequests.single().prompt
        assertTrue(envelope.contains("generate_image"))
        assertTrue(envelope.contains("scheduled_tasks"))
        assertTrue(envelope.contains("scheduled_task_update_memo"))
        assertTrue(envelope.contains("scheduled_task_report"))
        assertEquals(listOf("write_file"), delegated.toList())
        assertTrue(results[0].content.contains(SubagentErrorCodes.DEPTH_EXCEEDED))
        assertTrue(results[1].content.contains(SubagentErrorCodes.DEPTH_EXCEEDED))
        results.drop(2).take(6).forEach { result ->
            assertTrue(result.content.contains(SubagentErrorCodes.MAIN_AGENT_ONLY), result.content)
        }
        assertTrue(results[8].content.contains("true"))
        // 只读与嵌套子任务都未触发生图、调度或其它底层执行器；仅基础写工具进入执行层。
        assertEquals(1, delegated.size)
        // 嵌套调用没有创建第二个子运行。
        assertEquals(1, capturedRequests.size)
        // 主运行直接持有执行器时，生图调用不被子智能体护栏拦截，主会话门控保持独立生效。
        val parentResult = baseExecutor.executeSuspend(
            ToolCall("parent-image", "generate_image", """{"prompt":"画一只猫"}""", 1),
        )
        assertTrue(parentResult.content.contains("true"))
        assertEquals(listOf("write_file", "generate_image"), delegated.toList())
    }

    @Test
    fun `干净上下文任务不继承父历史并保持工具目录与提示扩展一致`() = runBlocking {
        val executor = executor()
        parentHistory = listOf(
            ConversationMessage(AgentMessageRoles.USER, "父问题"),
            ConversationMessage(AgentMessageRoles.ASSISTANT, "父回答"),
        )
        settingsState.update { settings -> settings.copy(maxSteps = 8) }
        val outcome = executor.run(args(prompt = "独立检索崩溃日志"), toolCallId = "call-7", round = 3)
        assertEquals(true, outcome.ok())
        val request = capturedRequests.single()
        assertTrue(request.history.isEmpty())
        assertTrue(request.prompt.startsWith("<subagent_context>"))
        assertTrue(request.prompt.contains("delegation_depth: 1/1"))
        assertTrue(request.prompt.contains("context_mode: fresh"))
        assertTrue(request.prompt.contains("access_mode: full"))
        assertTrue(request.prompt.endsWith("独立检索崩溃日志"))
        assertEquals(primaryConfig, request.config)
        assertEquals(primaryConfig.systemPrompt, request.config.systemPrompt)
        assertEquals(catalogOptions, request.catalogOptions)
        assertEquals(extensions, request.extensions)
        assertEquals(8, request.maxRounds)
        assertEquals("parent-session-agent-1", request.sessionId)
        assertEquals("call-7-agent-1", request.operationId)
        assertFalse(request.recordScreenshots)
        assertFalse(request.parallelToolCalls)
        assertEquals(null, request.approvalPolicy.approvalRequirement(ToolCall("x", "write_file", "{}", 1)))
        assertEquals("agent-1", outcome.str("subagent_id"))
        assertEquals("subagent", outcome.str("subagent_type"))
        assertEquals(false, outcome.flag("resumed"))
        assertEquals(false, outcome.flag("readonly"))
        assertEquals(false, outcome.flag("forked"))
        assertEquals("completed", outcome.str("stop_reason"))
        assertEquals(null, outcome.str("notice"))
        assertTrue(outcome.str("resume_hint")!!.contains("resume=\"agent-1\""))
        assertEquals("默认结论", outcome.str("summary"))
        // 进度事件携带正确的父轮次、父调用标识与子智能体身份。
        val events = progressEvents.toList()
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { event -> event.round == 3 && event.toolCallId == "call-7" })
        assertTrue(events.all { event -> event.subagentId == "agent-1" && event.subagentType == "subagent" })
        val terminal = events.last()
        val terminalSnapshot = assertNotNull(SubagentActivitySnapshot.decode(terminal.snapshotJson))
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, terminalSnapshot.status)
        assertEquals("parent-run", terminalSnapshot.parentRunId)
        assertEquals("call-7", terminalSnapshot.parentToolCallId)
        assertEquals("scope-1", terminalSnapshot.sessionScopeKey)
        // 空模型标识时展示模型标识而不是显示名空白。
        assertEquals("Primary Model", terminalSnapshot.model)
    }

    @Test
    fun `fork 继承父已完成历史并固定父模型与会话标识`() = runBlocking {
        val executor = executor()
        settingsState.update { settings -> settings.copy(modelId = "secondary", reasoningEffort = ReasoningEffort.OFF.wireValue) }
        parentHistory = listOf(
            ConversationMessage(AgentMessageRoles.USER, "父问题"),
            ConversationMessage(AgentMessageRoles.ASSISTANT, "父回答"),
        )
        val outcome = executor.run(args(prompt = "只看增量", fork = true, readonly = true))
        assertEquals(true, outcome.ok())
        val request = capturedRequests.single()
        assertEquals(parentHistory, request.history)
        assertEquals(primaryConfig, request.config)
        assertEquals("primary-model", request.config.model)
        assertEquals(ReasoningEffort.MEDIUM, request.config.reasoningEffort)
        assertEquals("parent-session", request.sessionId)
        assertTrue(request.prompt.contains("context_mode: fork (seeded with parent completed turns)"))
        assertTrue(request.prompt.contains("access_mode: readonly"))
        assertEquals("fork·ro", outcome.str("subagent_type"))
        assertEquals(true, outcome.flag("forked"))
        assertEquals(true, outcome.flag("readonly"))
        val row = assertNotNull(repository.findSession("scope-1", "agent-1"))
        assertTrue(row.forkedContext)
        assertTrue(row.readonlyMode)
        assertTrue(row.transcriptJson.contains("父回答"))
    }

    @Test
    fun `干净上下文路由独立模型且思考强度按能力收敛`() = runBlocking {
        val executor = executor()
        settingsState.update { settings -> settings.copy(modelId = "secondary", reasoningEffort = ReasoningEffort.MAX.wireValue) }
        val outcome = executor.run(args(name = "fast-worker"))
        assertEquals(true, outcome.ok())
        val request = capturedRequests.single()
        assertEquals("secondary-model", request.config.model)
        assertEquals("https://secondary.example", request.config.baseUrl)
        assertEquals("secondary system prompt", request.config.systemPrompt)
        assertEquals(ReasoningEffort.HIGH, request.config.reasoningEffort)
        assertTrue(request.config.thinkingEnabled)
        assertEquals("parent-session-fast-worker", request.sessionId)
        // 独立模型的能力与目录开关不能突破父运行冻结的权限。
        assertEquals(catalogOptions, request.catalogOptions)
        assertEquals(primaryConfig.terminalTools, request.config.terminalTools)
        assertEquals(primaryConfig.deviceSensitiveActionTools, request.config.deviceSensitiveActionTools)
        assertEquals("Secondary Model", outcome.str("model"))
        val row = assertNotNull(repository.findSession("scope-1", "fast-worker"))
        assertEquals("secondary-model", row.modelId)
        assertEquals("Secondary Model", row.modelDisplayName)
    }

    @Test
    fun `fork 与 resume 互斥且续接不能改名或续接不存在实例`() = runBlocking {
        val executor = executor()
        val forkAndResume = executor.run(args(resume = "agent-1", fork = true))
        assertEquals(false, forkAndResume.ok())
        assertEquals(SubagentErrorCodes.RESUME_WITH_FORK_UNAVAILABLE, forkAndResume.code())
        assertEquals(null, forkAndResume.command)

        val renamed = executor.run(args(resume = "agent-1", name = "other"))
        assertEquals(false, renamed.ok())
        assertEquals(SubagentErrorCodes.RESUME_WITH_RENAME_UNAVAILABLE, renamed.code())

        val missing = executor.run(args(resume = "ghost"))
        assertEquals(false, missing.ok())
        assertEquals(SubagentErrorCodes.SUBAGENT_NOT_FOUND, missing.code())

        assertTrue(capturedRequests.isEmpty())
        assertTrue(progressEvents.isEmpty())
    }

    @Test
    fun `resume 恢复已有上下文并持久化续接轮次且保持原只读或派生模式`() = runBlocking {
        val executor = executor()
        val first = executor.run(args(name = "reader", readonly = true), toolCallId = "call-1")
        assertEquals(true, first.ok())
        var saved = assertNotNull(repository.findSession("scope-1", "reader"))
        assertTrue(saved.transcriptJson.contains("检查项目配置"))
        assertTrue(saved.transcriptJson.contains("默认结论"))

        // 续接时即使不显式传 readonly，也不能放宽已有只读模式；指令不重复包装。
        streamHandler = { request, emit ->
            completeWith(request, emit, "第二轮结论")
        }
        val second = executor.run(
            args(prompt = "继续读取剩余配置", resume = "reader", readonly = false),
            toolCallId = "call-2",
        )
        assertEquals(true, second.ok())
        assertEquals(true, second.flag("resumed"))
        assertEquals(true, second.flag("readonly"))
        val request = capturedRequests[1]
        assertEquals(2, request.history.size)
        assertTrue(request.history.first().content.contains("检查项目配置"))
        assertEquals("继续读取剩余配置", request.prompt)
        saved = assertNotNull(repository.findSession("scope-1", "reader"))
        assertTrue(saved.transcriptJson.contains("检查项目配置"))
        assertTrue(saved.transcriptJson.contains("第二轮结论"))
        assertTrue(saved.transcriptJson.contains("继续读取剩余配置"))
        val full = assertNotNull(sessionStore.loadFullSnapshot("scope-1", "reader", "call-2"))
        assertEquals("第二轮结论", full.output)

        // 续接后的干净上下文任务仍按设置解析独立模型（fork=false）。
        settingsState.update { settings -> settings.copy(modelId = "secondary") }
        val third = executor.run(args(prompt = "第三轮", resume = "reader"), toolCallId = "call-3")
        assertEquals(true, third.ok())
        assertEquals("secondary-model", capturedRequests[2].config.model)
        assertEquals(4, capturedRequests[2].history.size)
    }

    @Test
    fun `同名运行中重复派发给出续接提示且续接运行中实例被拒绝`() = runBlocking {
        val executor = executor()
        val gate = CompletableDeferred<Unit>()
        val startedCount = AtomicInteger(0)
        streamHandler = { request, emit ->
            if (startedCount.incrementAndGet() == 1) gate.await()
            completeWith(request, emit, "后台结论")
        }
        val first = async { executor.run(args(name = "worker"), toolCallId = "call-1") }
        awaitCondition("首个任务进入运行") { startedCount.get() == 1 }
        val duplicate = executor.run(args(name = "worker"), toolCallId = "call-2")
        assertEquals(false, duplicate.ok())
        assertEquals(SubagentErrorCodes.DUPLICATE_SUBAGENT_NAME, duplicate.code())
        assertNotNull(duplicate.str("message"))
        assertTrue(duplicate.str("message")!!.contains("正在运行中"))
        assertTrue(duplicate.str("message")!!.contains("name"))

        val resumeWhileRunning = executor.run(args(resume = "worker", prompt = "续接"), toolCallId = "call-3")
        assertEquals(false, resumeWhileRunning.ok())
        assertEquals(SubagentErrorCodes.SUBAGENT_ALREADY_RUNNING, resumeWhileRunning.code())

        val auto = async { executor.run(args(), toolCallId = "call-4") }
        awaitCondition("自动命名任务进入运行") { startedCount.get() == 2 }
        gate.complete(Unit)
        val firstOutcome = withTimeout(5_000) { first.await() }
        val autoOutcome = withTimeout(5_000) { auto.await() }
        assertEquals("worker", firstOutcome.str("subagent_id"))
        assertEquals(true, firstOutcome.ok())
        assertEquals("agent-1", autoOutcome.str("subagent_id"))
        assertEquals(true, autoOutcome.ok())
        assertEquals(2, capturedRequests.size)
    }

    @Test
    fun `参数与名称校验在派发前拒绝且不创建子运行`() = runBlocking {
        val executor = executor()
        val blankPrompt = executor.run(args(prompt = "   "))
        assertEquals(SubagentErrorCodes.INVALID_ARGUMENTS, blankPrompt.code())
        val blankDescription = executor.run(args(description = "  "))
        assertEquals(SubagentErrorCodes.INVALID_ARGUMENTS, blankDescription.code())
        val longPrompt = executor.run(args(prompt = "x".repeat(24_001)))
        assertEquals(SubagentErrorCodes.INVALID_ARGUMENTS, longPrompt.code())
        val reserved = executor.run(args(name = "lead"))
        assertEquals(SubagentErrorCodes.INVALID_SUBAGENT_NAME, reserved.code())
        val invalid = executor.run(args(name = "Bad_Name"))
        assertEquals(SubagentErrorCodes.INVALID_SUBAGENT_NAME, invalid.code())
        val tooLong = executor.run(args(name = "a".repeat(33)))
        assertEquals(SubagentErrorCodes.INVALID_SUBAGENT_NAME, tooLong.code())
        assertTrue(capturedRequests.isEmpty())
        assertTrue(repository.rows.isEmpty())
        // 保留名前缀的合法名称仍可用。
        val valid = executor.run(args(name = "lead-analyzer"))
        assertEquals(true, valid.ok())
    }

    @Test
    fun `达到步数上限时输出阶段交接并标记 max steps 可续接`() = runBlocking {
        val executor = executor()
        settingsState.update { settings -> settings.copy(maxSteps = 8) }
        streamHandler = { request, emit ->
            assertEquals(8, request.maxRounds)
            emit.emit(AgentEvent.RoundStarted(8, 4))
            emit.emit(AgentEvent.ToolStarted(8, "t-1", "read_file", "read_file a.txt", null))
            emit.emit(
                AgentEvent.AssistantBlockDelta(
                    round = 8,
                    kind = AgentEvent.AssistantBlockKind.TEXT,
                    index = 0,
                    deltaChars = 6,
                    delta = "阶段结论完成",
                ),
            )
            emit.emit(
                AgentEvent.ToolFinished(
                    round = 8,
                    toolCallId = "t-1",
                    name = "read_file",
                    resultSummary = "ok",
                    imageCount = 0,
                    imageBytes = 0,
                    success = true,
                    sensitive = false,
                    command = null,
                    elapsedMs = 12L,
                ),
            )
            emit.emit(
                AgentEvent.RunFailed(
                    round = 8,
                    code = "ROUND_LIMIT_EXCEEDED",
                    message = "本次运行达到最大轮次 8",
                    retryable = false,
                ),
            )
        }
        val outcome = executor.run(args(name = "limited"))
        assertEquals(true, outcome.ok())
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, outcome.str("status"))
        assertEquals(SubagentActivitySnapshot.STOP_MAX_STEPS, outcome.str("stop_reason"))
        assertEquals("阶段结论完成", outcome.str("summary"))
        assertTrue(outcome.str("notice")!!.contains("max_steps"))
        assertTrue(outcome.str("resume_hint")!!.contains("limited"))
        val snapshot = outcome.terminalSnapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, snapshot.status)
        assertEquals(SubagentActivitySnapshot.STOP_MAX_STEPS, snapshot.stopReason)
        assertEquals("阶段结论完成", snapshot.output)
        assertTrue(snapshot.steps.any { step -> step.kind == "tool" && step.status == "success" })
        val row = assertNotNull(repository.findSession("scope-1", "limited"))
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, row.status)
        assertEquals("阶段结论完成", row.outputText)
    }

    @Test
    fun `运行失败返回结构化错误与续接指引并持久化失败状态`() = runBlocking {
        val executor = executor()
        streamHandler = { request, emit ->
            emit.emit(AgentEvent.RoundStarted(1, 1))
            emit.emit(
                AgentEvent.AssistantBlockDelta(
                    round = 1,
                    kind = AgentEvent.AssistantBlockKind.TEXT,
                    index = 0,
                    deltaChars = 4,
                    delta = "部分更新",
                ),
            )
            throw IllegalStateException("上游服务暂时不可用")
        }
        val outcome = executor.run(args(name = "failing"))
        assertEquals(false, outcome.ok())
        assertEquals(SubagentErrorCodes.RUN_FAILED, outcome.code())
        assertEquals(SubagentActivitySnapshot.STATUS_FAILED, outcome.str("status"))
        assertEquals(SubagentActivitySnapshot.STOP_PROVIDER_ERROR, outcome.str("stop_reason"))
        assertEquals("上游服务暂时不可用", outcome.str("message"))
        assertTrue(outcome.str("partial_output")!!.contains("部分输出") || outcome.str("partial_output")!!.contains("部分更新"))
        assertTrue(outcome.str("next_step")!!.contains("resume"))
        val row = assertNotNull(repository.findSession("scope-1", "failing"))
        assertEquals(SubagentActivitySnapshot.STATUS_FAILED, row.status)
        assertTrue(row.errorText!!.contains("上游服务暂时不可用"))
        // 失败后活跃句柄已释放，可立即续接。
        streamHandler = { request, emit -> completeWith(request, emit, "恢复成功") }
        val resumed = executor.run(args(resume = "failing", prompt = "继续"), toolCallId = "call-2")
        assertEquals(true, resumed.ok())
    }

    @Test
    fun `并发上限通过公平队列排队并支持运行中调大`() = runBlocking {
        val executor = executor()
        settingsState.update { settings -> settings.copy(maxConcurrent = 1) }
        val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
        val started = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val order = CopyOnWriteArrayList<String>()
        streamHandler = { request, emit ->
            val subagentId = request.sessionId.removePrefix("parent-session-")
            val index = if (subagentId == "agent-1") 0 else 1
            order += "start-$subagentId"
            active.incrementAndGet()
            maxActive.updateAndGet { current -> maxOf(current, active.get()) }
            started[index].complete(Unit)
            gates[index].await()
            active.decrementAndGet()
            order += "end-$subagentId"
            completeWith(request, emit, "结论-$subagentId")
        }
        val first = async { executor.run(args(name = "agent-1"), toolCallId = "call-1") }
        awaitCondition("第一个任务启动") { started[0].isCompleted }
        val second = async { executor.run(args(name = "agent-2"), toolCallId = "call-2") }
        awaitCondition("第二个任务进入排队") {
            progressEvents.any { event ->
                event.subagentId == "agent-2" &&
                    SubagentActivitySnapshot.decode(event.snapshotJson)?.status == SubagentActivitySnapshot.STATUS_QUEUED
            }
        }
        assertFalse(started[1].isCompleted)
        // 运行中调大并发上限，排队任务无需等待已运行任务结束即可获得名额。
        settingsState.update { settings -> settings.copy(maxConcurrent = 2) }
        withTimeout(3_000) { started[1].await() }
        assertEquals(2, active.get())
        gates[0].complete(Unit)
        gates[1].complete(Unit)
        val outcomes = listOf(first, second).awaitAll()
        assertTrue(outcomes.all { outcome -> outcome.ok() == true })
        assertEquals(2, maxActive.get())
        assertEquals(listOf("start-agent-1", "start-agent-2", "end-agent-1", "end-agent-2"), order.toList())
        awaitCondition("并发名额全部归还") { active.get() == 0 }
        // agent-2 的排队状态至少在进度事件中出现过一次。
        assertTrue(
            progressEvents.any { event ->
                event.subagentId == "agent-2" &&
                    SubagentActivitySnapshot.decode(event.snapshotJson)?.status == SubagentActivitySnapshot.STATUS_QUEUED
            },
        )
    }

    @Test
    fun `父运行取消传播到子运行且终态快照落库后释放活跃句柄`() = runBlocking {
        val executor = executor()
        val started = CompletableDeferred<Unit>()
        streamHandler = { _, emit ->
            emit.emit(AgentEvent.RoundStarted(1, 1))
            started.complete(Unit)
            delay(60_000)
        }
        val parent = CoordinatedRunControl()
        publishContext(parent)
        val run = async(Dispatchers.Default) {
            executor.execute(args(name = "cancelled-child"), "call-9", 2) { event -> progressEvents += event }
        }
        withTimeout(3_000) { started.await() }
        awaitCondition("运行进度已发布") {
            progressEvents.any { event -> event.subagentId == "cancelled-child" }
        }
        parent.cancel()
        assertFailsWith<CancellationException> { withTimeout(3_000) { run.await() } }
        val row = assertNotNull(repository.findSession("scope-1", "cancelled-child"))
        assertEquals(SubagentActivitySnapshot.STATUS_CANCELLED, row.status)
        assertEquals(SubagentActivitySnapshot.STOP_PARENT_CANCELLED, row.stopReason)
        val terminal = assertNotNull(SubagentActivitySnapshot.decode(progressEvents.last { event -> event.subagentId == "cancelled-child" }.snapshotJson))
        assertEquals(SubagentActivitySnapshot.STATUS_CANCELLED, terminal.status)
        // 父取消后活跃句柄已释放，可在新父运行下按同一标识续接；同名新任务仍被拒绝。
        val freshParent = CoordinatedRunControl()
        publishContext(freshParent)
        val duplicate = executor.run(args(name = "cancelled-child"), toolCallId = "call-10")
        assertEquals(SubagentErrorCodes.DUPLICATE_SUBAGENT_NAME, duplicate.code())
        streamHandler = { request, emit -> completeWith(request, emit, "重试成功") }
        val retried = executor.run(
            args(name = "cancelled-child", prompt = "继续任务", resume = "cancelled-child"),
            toolCallId = "call-11",
        )
        assertEquals(true, retried.ok())
        assertEquals(true, retried.flag("resumed"))
    }

    @Test
    fun `用户单独停止只结束目标实例并返回已停止结果`() = runBlocking {
        val executor = executor()
        settingsState.update { settings -> settings.copy(maxConcurrent = 2) }
        val started = mapOf("first" to CompletableDeferred<Unit>(), "second" to CompletableDeferred<Unit>())
        val gates = mapOf("first" to CompletableDeferred<Unit>(), "second" to CompletableDeferred<Unit>())
        streamHandler = { request, emit ->
            val subagentId = request.sessionId.removePrefix("parent-session-")
            val index = if (subagentId == "first") "first" else "second"
            started.getValue(index).complete(Unit)
            gates.getValue(index).await()
            completeWith(request, emit, "结论-$index")
        }
        val first = async { executor.run(args(name = "first"), toolCallId = "call-1") }
        val second = async { executor.run(args(name = "second"), toolCallId = "call-2") }
        withTimeout(3_000) {
            started.getValue("first").await()
            started.getValue("second").await()
        }
        // 用进度快照内的父运行与工具调用标识定位实例，验证面板停止路径。
        awaitCondition("两个实例均有进度快照") {
            progressEvents.any { event -> event.subagentId == "first" } &&
                progressEvents.any { event -> event.subagentId == "second" }
        }
        assertTrue(sessionStore.cancelSubagentByUser("parent-run", "call-1", "first"))
        val firstOutcome = withTimeout(3_000) { first.await() }
        assertEquals(false, firstOutcome.ok())
        assertEquals(SubagentErrorCodes.STOPPED_BY_USER, firstOutcome.code())
        assertEquals(SubagentActivitySnapshot.STATUS_CANCELLED, firstOutcome.str("status"))
        assertEquals(SubagentActivitySnapshot.STOP_USER_CANCELLED, firstOutcome.str("stop_reason"))
        assertTrue(firstOutcome.str("next_step")!!.contains("手动停止"))
        assertEquals(null, firstOutcome.str("resume_hint"))
        assertFalse(parentControl.isCancelled)
        assertTrue(second.isActive)
        gates.getValue("second").complete(Unit)
        val secondOutcome = withTimeout(3_000) { second.await() }
        assertEquals(true, secondOutcome.ok())
        val row = assertNotNull(repository.findSession("scope-1", "first"))
        assertEquals(SubagentActivitySnapshot.STATUS_CANCELLED, row.status)
        assertEquals(SubagentActivitySnapshot.STOP_USER_CANCELLED, row.stopReason)
    }

    @Test
    fun `模型解析异常返回配置错误并释放同名占用`() = runBlocking {
        val executor = executor()
        val context = publishContext()
        holder.publish(context.copy(resolveConfig = { _, _ -> error("模型配置缺失") }))
        val outcome = executor.run(args(name = "config-error"))
        assertEquals(false, outcome.ok())
        assertEquals(SubagentErrorCodes.SUBAGENT_CONFIG_ERROR, outcome.code())
        assertTrue(outcome.str("message")!!.contains("模型配置缺失"))
        // 解析失败没有占用活跃句柄，同名任务可再次派发。
        publishContext()
        streamHandler = { request, emit -> completeWith(request, emit, "第二次成功") }
        val retry = executor.run(args(name = "config-error"))
        assertEquals(true, retry.ok())
    }

    @Test
    fun `子运行没有父上下文时拒绝且不创建记录`() = runBlocking {
        holder.publish(null)
        val executor = SubagentExecutor(
            runStream = stream,
            sessionStore = sessionStore,
            concurrencyPool = pool,
            runContextHolder = holder,
            settingsState = settingsState,
            requirementRegistry = requirementRegistry,
            baseToolExecutor = Provider { baseExecutor },
        )
        val outcome = executor.run(args())
        assertEquals(false, outcome.ok())
        assertEquals(SubagentErrorCodes.SUBAGENT_CONFIG_ERROR, outcome.code())
        assertTrue(capturedRequests.isEmpty())
        assertTrue(repository.rows.isEmpty())
    }

    @Test
    fun `进度事件经节流且快照始终为可解码的合法 JSON`() = runBlocking {
        val executor = executor()
        streamHandler = { request, emit ->
            emit.emit(AgentEvent.RoundStarted(1, 1))
            repeat(600) { index ->
                emit.emit(
                    AgentEvent.AssistantBlockDelta(
                        round = 1,
                        kind = AgentEvent.AssistantBlockKind.THINKING,
                        index = 0,
                        deltaChars = 17,
                        delta = "思考片段$index" + "x".repeat(60),
                    ),
                )
            }
            emit.emit(
                AgentEvent.UsageReceived(
                    round = 1,
                    usage = com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage(
                        inputTokens = 120,
                        outputTokens = 30,
                        cachedTokens = 80,
                    ),
                ),
            )
            completeWith(request, emit, "最终汇报" + "长".repeat(10))
        }
        val outcome = executor.run(args(name = "chatty"))
        assertEquals(true, outcome.ok())
        val events = progressEvents.toList()
        assertTrue(events.isNotEmpty())
        val last = assertNotNull(SubagentActivitySnapshot.decode(events.last().snapshotJson))
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, last.status)
        assertEquals(120, last.usage?.inputTokens)
        assertEquals(80, last.usage?.cachedTokens)
        assertEquals(30, last.usage?.outputTokens)
        assertTrue(last.output.startsWith("最终汇报"))
        // 终态快照必须强制发布，即便节流窗口内刚发布过进度。
        assertEquals(events.last().snapshotJson, outcome.command)
        // 所有事件快照都不超过事件预算且能够被解码。
        events.forEach { event ->
            assertTrue(event.snapshotJson.length <= SubagentActivitySnapshot.WIRE_BUDGET_CHARS + 32)
            assertNotNull(SubagentActivitySnapshot.decode(event.snapshotJson))
        }
        scope.coroutineContext.cancelChildren()
    }
}
