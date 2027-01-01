package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.api.database.AiConversationDataSource
import com.joker.defthand.feature.ai.api.database.AiLocalModelConfigDataSource
import com.joker.defthand.feature.ai.api.database.AiLocalModelDataSource
import com.joker.defthand.feature.ai.api.database.AiMessageDataSource
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSource
import com.joker.defthand.feature.ai.api.database.AiStepDataSource
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettings
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiAgentDefaultsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiPipStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiTaskVerifyStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogStoreDataSource
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.repository.AiAgentDefaultsRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationTitleSettingsRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationWriteLock
import com.joker.defthand.feature.ai.api.repository.AiSkillSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillSettingsState
import com.joker.defthand.feature.ai.api.datastore.AiSkillSettings
import com.joker.defthand.feature.ai.api.repository.AiPipStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.AiSettingsStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiTaskVerifyStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCoordinator
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import com.joker.defthand.feature.ai.impl.runtime.display.FakeAiDisplayGateway
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.LoopToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.OkHttpMcpOAuthHttp
import com.joker.defthand.feature.ai.impl.runtime.mcp.registration.McpToolRegistrar
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpServerManager
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolDispatcher
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import com.joker.defthand.feature.ai.impl.runtime.chat.AiConversationTitleGenerator
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiConversationTitleSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiImageGenSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import java.io.File
import com.joker.defthand.feature.ai.api.repository.AiImageRepository
import com.joker.defthand.feature.ai.impl.coordinator.AiChatSessionCoordinator
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSessionRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import okhttp3.OkHttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.coordinator.AiAgentChatController
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.browser.history
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillCatalog
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry

/**
 * 多轮对话上下文接线测试。
 *
 * 覆盖两条链路：消息仓库经落库器还原出的历史只包含用户输入与助手正文；连续两次运行中，
 * 第二次运行的请求携带第一次运行的全部消息。运行事件流用固定事件序列替换主循环，
 * 不访问网络，也不依赖真实数据库。
 *
 * @author Joker.X
 */
class AiAgentChatHistoryTest {

    /** 会话数据源。 */
    private val conversationDataSource = FakeConversationDataSource()

    /** 消息数据源。 */
    private val messageDataSource = FakeMessageDataSource()

    /** 会话写入串行锁。 */
    private val writeLock = AiConversationWriteLock()

    /** 被测会话元信息仓库。 */
    private val repository = AiConversationRepository(
        conversationDataSource = conversationDataSource,
        messageDataSource = messageDataSource,
        imageStore = FakeImageDataSource(),
        writeLock = writeLock,
    )

    /** 被测消息与转录仓库。 */
    private val messageRepository = AiConversationMessageRepository(
        messageDataSource = messageDataSource,
        conversationDataSource = conversationDataSource,
        aiStepDataSource = FakeStepDataSource(),
        imageStore = FakeImageDataSource(),
        writeLock = writeLock,
    )

    /** 运行事件流捕获到的请求，按启动顺序排列。 */
    private val capturedRequests = mutableListOf<AgentRunRequest>()

    /** 固定事件序列的运行事件流。 */
    private val stream = AgentRunStream { request ->
        capturedRequests += request
        flow {
            emit(AgentEvent.RunStarted(initialImages = 0, initialImageBytes = 0, toolCount = 0, terminalTools = false))
            emit(AgentEvent.RoundStarted(round = 1, messageCount = request.history.size + 1))
            emit(
                AgentEvent.AssistantBlockDelta(
                    round = 1,
                    kind = AgentEvent.AssistantBlockKind.TEXT,
                    index = 0,
                    deltaChars = ASSISTANT_REPLY.length,
                    delta = ASSISTANT_REPLY,
                ),
            )
            emit(AgentEvent.RoundFinished(round = 1))
            emit(AgentEvent.RunFinished(round = 1, contentChars = ASSISTANT_REPLY.length))
            request.onCompleted(ModelResponse.Text(content = ASSISTANT_REPLY))
        }
    }

    /** 被测运行协调器。 */
    private val coordinator = AgentRunCoordinator(stream)

    /** 测试用协程作用域。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 端侧模型个性化设置仓库，测试中无覆盖值。 */
    private val localModelConfigStore = LocalModelConfigStoreRepository(
        aiLocalModelConfigDataSource = FakeLocalModelConfigDataSource(),
        scope = scope,
    )

    /** 端侧模型仓库，测试中无已下载模型。 */
    private val localModelRepository = LocalModelRepository(
        scope = scope,
        localModelDataSource = FakeLocalModelDataSource(),
        localModelConfigStoreRepository = localModelConfigStore,
        externalOkHttpClient = OkHttpClient(),
    )

    /** AI 设置状态。 */
    private val settingsState = AiSettingsState(
        aiSettingsStoreRepository = AiSettingsStoreRepository(FakeSettingsDataSource()),
        aiTaskVerifyStoreRepository = AiTaskVerifyStoreRepository(FakeTaskVerifyDataSource()),
        aiPipStoreRepository = AiPipStoreRepository(FakePipDataSource()),
        applicationScope = scope,
    )

    /** AI 全局默认值状态。 */
    private val agentDefaultsState = AiAgentDefaultsState(
        aiAgentDefaultsRepository = AiAgentDefaultsRepository(FakeAgentDefaultsDataSource()),
        applicationScope = scope,
    )

    /** 生图设置状态，默认关闭生图工具。 */
    private val imageGenSettingsState = AiImageGenSettingsState(
        repository = com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository(
            HistoryImageGenSettingsStore(),
            HistoryImageGenCredentialsStore(),
            FakeProviderConfigRepository(),
        ),
        applicationScope = scope,
    )

    /** 可模拟写入失败与重载的工具设置存储。 */
    private val catalogStore = FakeToolCatalogStoreDataSource()

    /** 工具偏好损坏时保留普通聊天，读取恢复后下一轮重新启用目录。 */
    @Test
    fun chatSurvivesToolPreferenceReadFailure() = runBlocking {
        val id = repository.createConversation()
        catalogStore.readFailure = true
        assertTrue(startWhenAccepted(FIRST_PROMPT, id, emptyList()))
        awaitFinishedRun()
        assertFalse(capturedRequests.last().toolsAllowed)
        assertTrue(capturedRequests.last().runDynamicTools.isEmpty())
        catalogStore.readFailure = false
        assertTrue(startWhenAccepted(SECOND_PROMPT, id, emptyList()))
        awaitFinishedRun()
        assertTrue(capturedRequests.last().toolsAllowed)
    }

    /** 工具目录状态，使用默认设置且不调用工具执行器。 */
    private val aiToolCatalogState = AiToolCatalogState(
        aiToolCatalogSettingsRepository = AiToolCatalogSettingsRepository(catalogStore),
        requirementRegistry = DefaultAgentToolRequirementRegistry(),
        toolDispatcher = AgentToolDispatcher(
            handlers = emptyList(),
            registry = LoopToolRequirementRegistry(emptySet()),
            gateway = com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentToolActionGateway(),
        ),
        applicationScope = scope,
        imageGenSettingsState = imageGenSettingsState,
    )

    /** 标题生成器：测试中标题设置关闭，不会发起真实请求。 */
    private val titleGenerator = AiConversationTitleGenerator(
        titleSettingsState = AiConversationTitleSettingsState(
            titleSettingsRepository = AiConversationTitleSettingsRepository(FakeTitleSettingsDataSource()),
            applicationScope = scope,
        ),
        providerConfigRepository = FakeProviderConfigRepository(),
        localModelRepository = localModelRepository,
        localModelConfigStore = localModelConfigStore,
        settingsState = settingsState,
        conversationRepository = repository,
        providerClientFactory = ProviderClientFactory(NoProviderRegistry),
        applicationScope = scope,
    )

    /** 被测落库器。 */
    private val recorder = AiChatTranscriptRecorder(
        messageRepository = messageRepository,
        conversationRepository = repository,
        coordinator = coordinator,
        titleGenerator = titleGenerator,
        applicationScope = scope,
    )

    /** 子智能体设置状态。 */
    private val subagentSettingsState = com.joker.defthand.feature.ai.impl.runtime.subagent.newSubagentSettingsState(
        scope,
        com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSettingsDataSource(),
    )

    /** 子智能体模型目录。 */
    private val subagentModelCatalog = com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentModelCatalog(
        providerConfigRepository = FakeProviderConfigRepository(),
        localModelRepository = localModelRepository,
        localModelConfigStore = localModelConfigStore,
        agentDefaultsState = agentDefaultsState,
    )

    /** 被测对话接入层。 */
    private val controller = AiAgentChatController(
        coordinator = coordinator,
        providerConfigRepository = FakeProviderConfigRepository(),
        localModelRepository = localModelRepository,
        localModelConfigStore = localModelConfigStore,
        settingsState = settingsState,
        agentDefaultsState = agentDefaultsState,
        capabilityState = AgentCapabilitySource { AgentToolCapabilities(rootAvailable = false) },
        aiToolCatalogState = dagger.Lazy { aiToolCatalogState },
        toolExecutor = ToolExecutor { ToolResult("") },
        requirementRegistry = LoopToolRequirementRegistry(emptySet()),
        transcriptRecorder = recorder,
        mcpServerManager = McpServerManager(
            repository = FakeMcpServerRepository(),
            oauthManager = McpOAuthManager(
                repository = FakeMcpServerRepository(),
                client = McpOAuthClient(OkHttpMcpOAuthHttp(OkHttpClient())),
                dispatcher = Dispatchers.Unconfined,
                nowMillis = { 1_700_000_000_000L },
            ),
            transport = McpHttpTransport { throw UnsupportedOperationException("测试不发起 MCP 请求") },
            applicationScope = scope,
            nowMillis = { 1_700_000_000_000L },
        ),
        subagentRunContext = SubagentRunContextHolder(),
        subagentSettingsState = subagentSettingsState,
        subagentModelCatalog = subagentModelCatalog,
        subagentSessionStore = com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore(
            com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSessionRepository(),
        ),
        memoryRepository = com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository(
            com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentMemoryStore(),
        ),
        skillRegistry = com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry(
            skillCatalog = com.joker.defthand.feature.ai.impl.runtime.skill.SkillCatalog(emptyList()),
            settingsState = SkillSettingsState(
                AiSkillSettingsRepository(FakeSkillSettingsDataSource()),
                scope,
            ),
        ),
        screenSession = AiRunScreenSession(FakeAiDisplayGateway()),
        applicationScope = scope,
        imageGenRunContextHolder = com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder(),
    )

    /** 单项授权后不连带打开其他敏感读取项，写入失败时保留禁用意图并允许重试。 */
    @Test
    fun toolPreferenceFailureAndRetry() = runBlocking {
        val state = aiToolCatalogState
        state.load().getOrThrow()
        catalogStore.fail = true
        state.setToolEnabled("recent_notifications", true)
        withTimeout(5_000) { state.saveFailed.first { it } }
        assertTrue(state.isEnabled("recent_notifications"))
        assertFalse(state.isEnabled("search_notification_history"))
        assertTrue(state.currentOptions().isToolEnabled("recent_notifications"))
        state.setToolEnabled("recent_notifications", false)
        assertFalse(state.isEnabled("recent_notifications"))
        catalogStore.fail = false
        state.retrySave()
        withTimeout(5_000) { state.saveFailed.first { !it } }
        assertEquals(state.settings.value, catalogStore.readSettings())
        // 两项均关闭时持久化领域标识，读取后必须同时禁用两个动作。
        val stored = requireNotNull(catalogStore.readSettings()).normalized().disabledTools
        assertTrue(ModelToolGroup.PERSONAL_SEARCH.id in stored)
        val disabled = ModelToolGroup.disabledActions(stored)
        for (name in listOf("recent_notifications", "search_notification_history")) {
            assertTrue(name in disabled)
            assertFalse(state.currentOptions().isToolEnabled(name))
        }
    }

    /** 独立记忆设置保存失败不发布新开关，重试成功后持久化。 */
    @Test
    fun memorySwitchCommit() = runBlocking {
        val state = aiToolCatalogState
        state.load().getOrThrow()
        val before = state.isEnabled("memory_get")
        catalogStore.fail = true
        assertFalse(state.saveToolEnabled("memory_get", !before))
        assertEquals(before, state.isEnabled("memory_get"))
        catalogStore.fail = false
        assertTrue(state.saveToolEnabled("memory_get", !before))
        assertEquals(!before, state.isEnabled("memory_get"))
        assertEquals(state.settings.value, catalogStore.readSettings())
    }

    /** 当前对话与请求不匹配时不能受理。 */
    @Test
    fun refuseInactiveConversation() = runBlocking {
        AiConversationState.selectConversation("active")
        assertFalse(controller.start(FIRST_PROMPT, "inactive", emptyList()))
        assertTrue(capturedRequests.isEmpty())
    }

    /** 阻塞旧会话查询时，切换会话应取消旧查询并只展示目标历史。 */
    @Test
    fun rapidSelectionCancelsPreviousHistory() = runBlocking {
        val first = repository.createConversation()
        val second = repository.createConversation()
        messageDataSource.upsert(row(second, 0, AiMessageTypes.USER, "目标问题"))
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        messageDataSource.beforeRead = { id ->
            if (id == first) {
                started.complete(Unit)
                try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
        }
        val selections = MutableStateFlow<String?>(first)
        val session = AiChatSessionCoordinator(
            scope, controller, recorder, AiImageRepository(FakeImageDataSource()),
            SubagentSessionStore(FakeSubagentSessionRepository()),
        )
        val observer = launch { session.observeConversations(selections) {} }
        try {
            withTimeout(5_000) {
                started.await()
                selections.value = second
                cancelled.await()
                val question = session.messages.first { it.isNotEmpty() }.single() as AiChatEntry.User
                assertEquals("目标问题", question.text)
                assertTrue(question.fromHistory)
            }
        } finally {
            observer.cancel()
            scope.cancel()
        }
    }

    /**
     * 首轮对话没有历史，请求里的历史列表为空。
     */
    @Test
    fun firstTurnSendsEmptyHistory() = runBlocking {
        val conversationId = repository.createConversation()

        val history = recorder.loadContextHistory(conversationId, FIRST_PROMPT)
        assertTrue(history.isEmpty())

        assertTrue(startWhenAccepted(FIRST_PROMPT, conversationId, history))
        awaitFinishedRun()

        assertTrue(capturedRequests.last().history.isEmpty())
        assertEquals(FIRST_PROMPT, capturedRequests.last().prompt)
    }

    /**
     * 第二轮运行携带第一轮的用户输入与助手回复。
     */
    @Test
    fun secondTurnCarriesPreviousTurn() = runBlocking {
        val conversationId = repository.createConversation()

        // 第一轮：历史为空，运行结束后消息落库。
        assertTrue(startWhenAccepted(FIRST_PROMPT, conversationId, recorder.loadContextHistory(conversationId, FIRST_PROMPT)))
        awaitFinishedRun()
        awaitPersisted(conversationId, rows = 2)

        // 第二轮：历史由消息表还原，包含第一轮的全部内容。
        val history = recorder.loadContextHistory(conversationId, SECOND_PROMPT)
        assertEquals(listOf(FIRST_PROMPT, ASSISTANT_REPLY), history.map { message -> message.content })
        assertEquals(
            listOf(AgentMessageRoles.USER, AgentMessageRoles.ASSISTANT),
            history.map { message -> message.role },
        )

        assertTrue(startWhenAccepted(SECOND_PROMPT, conversationId, history))
        awaitFinishedRun()

        val request = capturedRequests.last()
        assertEquals(SECOND_PROMPT, request.prompt)
        assertEquals(listOf(FIRST_PROMPT, ASSISTANT_REPLY), request.history.map { message -> message.content })
        // 本轮输入由 prompt 单独下发，不能同时进入历史列表。
        assertFalse(request.history.any { message -> message.content == SECOND_PROMPT })
    }

    /**
     * 会话标识为空或不存在的会话没有历史。
     */
    @Test
    fun missingConversationHasNoHistory() = runBlocking {
        assertTrue(recorder.loadContextHistory(null, FIRST_PROMPT).isEmpty())
        assertTrue(recorder.loadContextHistory("", FIRST_PROMPT).isEmpty())
        assertTrue(recorder.loadContextHistory("missing", FIRST_PROMPT).isEmpty())
    }

    /**
     * 思考、工具与系统提示不进入上下文历史。
     */
    @Test
    fun nonDialogueMessagesAreNotReplayed() = runBlocking {
        val conversationId = repository.createConversation()
        messageDataSource.upsert(row(conversationId, 0, AiMessageTypes.USER, "打开蓝牙"))
        messageDataSource.upsert(row(conversationId, 1, AiMessageTypes.THINKING, "先看快捷开关"))
        messageDataSource.upsert(
            row(conversationId, 2, AiMessageTypes.TOOL, "点击蓝牙开关").copy(
                toolName = "tap",
                toolStatus = "succeeded",
                resultSummary = "已点击",
            ),
        )
        messageDataSource.upsert(
            row(conversationId, 3, AiMessageTypes.SYSTEM_NOTICE, "run_failed").copy(resultSummary = "服务商返回错误"),
        )
        messageDataSource.upsert(row(conversationId, 4, AiMessageTypes.ASSISTANT, "已经打开蓝牙"))

        val history = recorder.loadContextHistory(conversationId, SECOND_PROMPT)

        assertEquals(listOf("打开蓝牙", "已经打开蓝牙"), history.map { message -> message.content })
    }

    /**
     * 异步落库已写入本轮输入时，历史里不再重复下发同一句。
     */
    @Test
    fun trailingCurrentPromptIsDropped() = runBlocking {
        val conversationId = repository.createConversation()
        messageDataSource.upsert(row(conversationId, 0, AiMessageTypes.USER, FIRST_PROMPT))
        messageDataSource.upsert(row(conversationId, 1, AiMessageTypes.ASSISTANT, ASSISTANT_REPLY))
        // 模拟落库器已先写入本轮输入。
        messageDataSource.upsert(row(conversationId, 2, AiMessageTypes.USER, SECOND_PROMPT))

        val history = recorder.loadContextHistory(conversationId, SECOND_PROMPT)

        assertEquals(listOf(FIRST_PROMPT, ASSISTANT_REPLY), history.map { message -> message.content })
    }

    /**
     * 历史中的助手消息只保留正文，思考内容不随历史回放。
     */
    @Test
    fun assistantReasoningIsNotReplayed() = runBlocking {
        val conversationId = repository.createConversation()
        messageDataSource.upsert(row(conversationId, 0, AiMessageTypes.USER, FIRST_PROMPT))
        messageDataSource.upsert(
            row(conversationId, 1, AiMessageTypes.ASSISTANT, ASSISTANT_REPLY)
                .copy(reasoningContent = "先寒暄再询问需求"),
        )

        val history = recorder.loadContextHistory(conversationId, SECOND_PROMPT)

        assertEquals("", history.last().reasoningContent)
        assertEquals(ASSISTANT_REPLY, history.last().content)
    }

    /**
     * 启动运行，直到协调器空闲才受理。
     *
     * 协调器在写入终态之后才释放活动运行，紧接上一轮结束时启动可能被短暂拒绝，
     * 因此按固定间隔重试而不是依赖固定延时。
     *
     * @param prompt 用户请求
     * @param conversationId 会话标识
     * @param history 历史消息
     * @return 受理成功时为 true
     * @author Joker.X
     */
    private suspend fun startWhenAccepted(
        prompt: String,
        conversationId: String,
        history: List<ConversationMessage>,
    ): Boolean = withTimeout(RUN_TIMEOUT_MILLIS) {
        // 控制器只允许当前选中的对话发起请求。
        AiConversationState.selectConversation(conversationId)
        while (!controller.start(prompt, conversationId, history)) {
            delay(RETRY_INTERVAL_MILLIS)
        }
        true
    }

    /**
     * 等待运行进入终态。
     *
     * @author Joker.X
     */
    private suspend fun awaitFinishedRun() {
        withTimeout(RUN_TIMEOUT_MILLIS) {
            coordinator.snapshot.first { snapshot -> snapshot.phase.isTerminal }
        }
    }

    /**
     * 等待消息落库到指定条数。
     *
     * 落库在应用级协程中异步执行，按条件等待避免固定延时带来的偶发失败。
     *
     * @param conversationId 会话标识
     * @param rows 期望的最少消息条数
     * @author Joker.X
     */
    private suspend fun awaitPersisted(conversationId: String, rows: Int) {
        withTimeout(RUN_TIMEOUT_MILLIS) {
            while (messageRepository.messages(conversationId).size < rows) {
                delay(RETRY_INTERVAL_MILLIS)
            }
        }
    }

    /**
     * 构造一条消息行。
     *
     * @param conversationId 会话标识
     * @param sortIndex 顺序号
     * @param type 消息类型
     * @param content 正文
     * @return 消息行
     * @author Joker.X
     */
    private fun row(conversationId: String, sortIndex: Int, type: String, content: String): AiMessageEntity =
        AiMessageEntity(
            id = conversationId + "#" + sortIndex,
            conversationId = conversationId,
            sortIndex = sortIndex,
            type = type,
            content = content,
            status = AiMessageStatuses.DONE,
            createdAt = 1L,
        )

    private companion object {

        /** 第一轮用户输入。 */
        const val FIRST_PROMPT = "你好"

        /** 第二轮用户输入。 */
        const val SECOND_PROMPT = "我上一句话说了什么"

        /** 固定助手回复。 */
        const val ASSISTANT_REPLY = "你好！有什么我可以帮你的吗？"

        /** 等待超时时间。 */
        const val RUN_TIMEOUT_MILLIS = 5_000L

        /** 重试间隔。 */
        const val RETRY_INTERVAL_MILLIS = 5L
    }


/**
 * 技能设置假数据源，始终返回默认设置（所有技能启用）。
 */
private class FakeSkillSettingsDataSource : com.joker.defthand.feature.ai.api.datastore.AiSkillSettingsStoreDataSource {
    override suspend fun readSettings(): com.joker.defthand.feature.ai.api.datastore.AiSkillSettings? = null
    override suspend fun writeSettings(settings: com.joker.defthand.feature.ai.api.datastore.AiSkillSettings): Result<Unit> = Result.success(Unit)
}

}

/**
 * 内存会话数据源。
 *
 * @author Joker.X
 */
private class FakeConversationDataSource : AiConversationDataSource {

    /** 会话表快照。 */
    private val rows = linkedMapOf<String, AiConversationEntity>()

    override fun observeIndex(): Flow<List<AiConversationIndexRow>> = flowOf(snapshot())

    override suspend fun indexRows(): List<AiConversationIndexRow> = snapshot()

    override suspend fun indexRow(id: String): AiConversationIndexRow? =
        snapshot().firstOrNull { row -> row.id == id }

    /**
     * 生成会话列表投影，测试只关心标识与时间。
     *
     * @return 会话列表投影
     * @author Joker.X
     */
    private fun snapshot(): List<AiConversationIndexRow> = rows.values.map { row ->
        AiConversationIndexRow(
            id = row.id,
            title = row.title,
            createdAt = row.createdAt,
            updatedAt = row.updatedAt,
            pinnedAt = row.pinnedAt,
            status = row.status,
            messageCount = 0,
            preview = null,
        )
    }

    override suspend fun findById(id: String): AiConversationEntity? = rows[id]

    override suspend fun latest(): AiConversationEntity? = rows.values.maxByOrNull { row -> row.updatedAt }

    override suspend fun upsert(entity: AiConversationEntity) {
        rows[entity.id] = entity
    }

    override suspend fun updateTitle(id: String, title: String) {
        rows[id]?.let { rows[id] = it.copy(title = title) }
    }

    override suspend fun updateUpdatedAt(id: String, updatedAt: Long) {
        rows[id]?.let { rows[id] = it.copy(updatedAt = updatedAt) }
    }

    override suspend fun updateStatus(id: String, status: Int, updatedAt: Long) {
        rows[id]?.let { rows[id] = it.copy(status = status, updatedAt = updatedAt) }
    }

    override suspend fun updatePinned(id: String, pinnedAt: Long?) {
        rows[id]?.let { rows[id] = it.copy(pinnedAt = pinnedAt) }
    }

    override suspend fun deleteById(id: String) {
        rows.remove(id)
    }

    override suspend fun deleteAll() {
        rows.clear()
    }

    override suspend fun count(): Int = rows.size
}

/**
 * 内存消息数据源。
 *
 * @author Joker.X
 */
private class FakeMessageDataSource : AiMessageDataSource {

    /** 消息表快照。 */
    private val rows = linkedMapOf<String, AiMessageEntity>()

    override fun observeByConversation(conversationId: String): Flow<List<AiMessageEntity>> =
        flowOf(list(conversationId))

    /** 查询执行前的挂起点，用于验证切换会话时的取消行为。 */
    var beforeRead: suspend (String) -> Unit = {}

    /**
     * 读取指定会话的消息。
     * @param conversationId 会话标识
     * @return 按序排列的历史消息
     */
    override suspend fun listByConversation(conversationId: String): List<AiMessageEntity> {
        beforeRead(conversationId)
        return list(conversationId)
    }

    override suspend fun findById(id: String): AiMessageEntity? = rows[id]

    override suspend fun nextSortIndex(conversationId: String): Int =
        (list(conversationId).maxOfOrNull { row -> row.sortIndex } ?: -1) + 1

    override suspend fun upsert(entity: AiMessageEntity) {
        rows.values
            .filter { row -> row.conversationId == entity.conversationId && row.sortIndex == entity.sortIndex }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
        rows[entity.id] = entity
    }

    override suspend fun replaceFrom(
        conversationId: String,
        fromSortIndex: Int,
        entities: List<AiMessageEntity>,
    ) {
        entities.forEach { entity -> upsert(entity) }
        deleteFromSortIndex(conversationId, fromSortIndex + entities.size)
    }

    override suspend fun updateContent(
        id: String,
        content: String,
        reasoningContent: String,
        status: String,
    ) {
        rows[id]?.let { rows[id] = it.copy(content = content, reasoningContent = reasoningContent, status = status) }
    }

    override suspend fun updateStatusByConversation(conversationId: String, from: String, to: String) {
        rows.values
            .filter { row -> row.conversationId == conversationId && row.status == from }
            .forEach { row -> rows[row.id] = row.copy(status = to) }
    }

    override suspend fun userSortIndex(conversationId: String, turnIndex: Int): Int? = null

    override suspend fun deleteFromSortIndex(conversationId: String, fromSortIndex: Int) {
        rows.values
            .filter { row -> row.conversationId == conversationId && row.sortIndex >= fromSortIndex }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
    }

    override suspend fun deleteById(id: String) {
        rows.remove(id)
    }

    override suspend fun deleteByConversation(conversationId: String) {
        rows.values
            .filter { row -> row.conversationId == conversationId }
            .map { row -> row.id }
            .forEach { id -> rows.remove(id) }
    }

    override suspend fun deleteAll() {
        rows.clear()
    }

    override suspend fun countByConversation(conversationId: String): Int = list(conversationId).size

    /**
     * 按会话取消息，按顺序号升序。
     *
     * @param conversationId 会话标识
     * @return 消息列表
     * @author Joker.X
     */
    private fun list(conversationId: String): List<AiMessageEntity> =
        rows.values.filter { row -> row.conversationId == conversationId }.sortedBy { row -> row.sortIndex }
}

/**
 * 步骤数据源替身，测试不写入步骤记录。
 *
 * @author Joker.X
 */
private class FakeStepDataSource : AiStepDataSource {

    override suspend fun insert(entity: AiStepEntity): Long = 0L

    override suspend fun deleteOtherSessions(keepSessionId: Long) = Unit

    override fun observeBySession(sessionId: Long): Flow<List<AiStepEntity>> = flowOf(emptyList())

    override suspend fun latestByConversation(conversationId: String): List<AiStepEntity> = emptyList()
}

/**
 * AI 默认值数据源替身，测试不读写 MMKV。
 *
 * @author Joker.X
 */
private class FakeAgentDefaultsDataSource : AiAgentDefaultsStoreDataSource {

    override suspend fun readThinkingEnabled(): Boolean = false

    override suspend fun writeThinkingEnabled(enabled: Boolean) = Unit

    override suspend fun readAutoCompactionEnabled(): Boolean = true

    override suspend fun writeAutoCompactionEnabled(enabled: Boolean) = Unit

    override suspend fun readRecordScreenshots(): Boolean = true

    override suspend fun writeRecordScreenshots(enabled: Boolean) = Unit
}

/**
 * 截图数据源替身，测试不读写文件。
 *
 * @author Joker.X
 */
private class FakeImageDataSource : AiImageDataSource {

    override suspend fun save(
        conversationId: String,
        messageId: String,
        bitmap: android.graphics.Bitmap,
    ): String? = null

    override suspend fun saveJpeg(
        conversationId: String,
        messageId: String,
        jpeg: ByteArray,
    ): String? = null

    override fun resolve(path: String?): File? = null

    override suspend fun deleteConversation(conversationId: String) = Unit

    override suspend fun delete(path: String?) = Unit

    override fun newId(): String = "id-" + System.nanoTime()
}

/**
 * 供应商配置仓库替身，返回固定的可运行配置。
 *
 * @author Joker.X
 */
private class FakeProviderConfigRepository : AiProviderConfigRepository {

    /** 固定配置。 */
    private val fixed = AiProviderConfig(
        configId = "config-1",
        providerId = "provider-1",
        providerName = "测试服务商",
        baseUrl = "https://example.test",
        apiKey = "test-key",
        model = "test-model",
        systemPrompt = "",
    )

    override val configs: StateFlow<List<AiProviderConfig>> = MutableStateFlow(listOf(fixed))

    override val selectedConfigId: StateFlow<String> = MutableStateFlow(fixed.configId)

    override val selectedConfig: StateFlow<AiProviderConfig?> = MutableStateFlow<AiProviderConfig?>(fixed)

    override val config: StateFlow<AiProviderConfig> = MutableStateFlow(fixed)

    override suspend fun addConfig(config: AiProviderConfig): Result<AiProviderConfig> =
        Result.success(config)

    override suspend fun updateConfig(config: AiProviderConfig): Result<Unit> = Result.success(Unit)

    override suspend fun deleteConfig(configId: String): Result<Unit> = Result.success(Unit)

    override suspend fun selectConfig(configId: String): Result<Unit> = Result.success(Unit)

    override suspend fun restoreDefault(): Result<Unit> = Result.success(Unit)

    override suspend fun reload(): Result<List<AiProviderConfig>> = Result.success(listOf(fixed))

    override suspend fun saveModel(configId: String, model: com.joker.defthand.feature.ai.api.model.agent.ProviderModel, select: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun deleteModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)

    override suspend fun importModels(configId: String, models: List<com.joker.defthand.feature.ai.api.model.agent.ProviderModel>, selectFirst: Boolean): Result<Int> = Result.success(models.size)

    override suspend fun selectModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)

    override suspend fun setModelEnabled(configId: String, modelKey: String, enabled: Boolean): Result<Unit> = Result.success(Unit)
}

/**
 * AI 设置数据源替身，读取返回空。
 *
 * @author Joker.X
 */
private class FakeSettingsDataSource : AiSettingsDataSource {

    override suspend fun load(): AiSettingsUiState? = null

    override suspend fun save(state: AiSettingsUiState) = Unit
}

/**
 * 任务校验开关数据源替身。
 *
 * @author Joker.X
 */
private class FakeTaskVerifyDataSource : AiTaskVerifyStoreDataSource {

    override suspend fun readEnabled(): Boolean = false

    override suspend fun writeEnabled(enabled: Boolean) = Unit
}

/**
 * 小窗开关数据源替身。
 *
 * @author Joker.X
 */
private class FakePipDataSource : AiPipStoreDataSource {

    override suspend fun readEnabled(): Boolean = false

    override suspend fun writeEnabled(enabled: Boolean) = Unit

    override suspend fun readOperable(): Boolean = false

    override suspend fun writeOperable(operable: Boolean) = Unit
}

/**
 * 标题设置数据源假实现。
 *
 * 返回关闭状态的设置：标题生成因此直接跳过，测试不发起任何模型请求。
 *
 * @author Joker.X
 */
private class FakeTitleSettingsDataSource : AiConversationTitleSettingsStoreDataSource {

    override suspend fun readSettings(): AiConversationTitleSettings = AiConversationTitleSettings(enabled = false)

    override suspend fun writeSettings(settings: AiConversationTitleSettings): Result<Unit> = Result.success(Unit)
}

/**
 * 空 Provider 注册表。
 *
 * 标题生成被关闭后不会创建客户端，直接调用视为测试装配错误。
 *
 * @author Joker.X
 */
private object NoProviderRegistry : AgentProviderRegistry {

    override fun register(providerType: String, factory: com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory) =
        throw UnsupportedOperationException("测试不支持注册 Provider")

    override fun unregister(providerType: String): Boolean = false

    override fun createClient(config: com.joker.defthand.feature.ai.api.model.agent.ModelConfig): AgentProviderClient =
        throw UnsupportedOperationException("测试不发起模型请求")

    override fun registeredProviderTypes(): Set<String> = emptySet()
}

/**
 * 空 MCP 服务器仓库。
 *
 * 不保存任何服务器：运行开始时按已保存配置发现连接，列表为空因此不会发起请求。
 *
 * @author Joker.X
 */
private class FakeMcpServerRepository : McpServerRepository {

    override val servers: StateFlow<List<McpServerConfig>> = MutableStateFlow(emptyList())

    override suspend fun addServer(
        config: McpServerConfig,
        bearerToken: String,
        oauthCredential: McpOAuthCredential?,
    ): Result<McpServerConfig> = Result.success(config)

    override suspend fun updateServer(
        config: McpServerConfig,
        bearerToken: String?,
        oauthCredential: McpOAuthCredential?,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun deleteServer(serverId: String): Result<Unit> = Result.success(Unit)

    override suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun setToolEnabled(serverId: String, toolName: String, enabled: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun setAllToolsEnabled(serverId: String, enabled: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun setAllServersToolsEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun reload(): Result<List<McpServerConfig>> = Result.success(emptyList())

    override suspend fun bearerToken(serverId: String): String? = null

    override suspend fun oauthCredential(serverId: String): McpOAuthCredential? = null

    override suspend fun saveOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit> = Result.success(Unit)

    override suspend fun clearOAuthCredential(serverId: String): Result<Unit> = Result.success(Unit)
}

/**
 * 空端侧模型数据源。
 *
 * 不保存任何已下载模型，仓库读取为空列表。
 *
 * @author Joker.X
 */
private class FakeLocalModelDataSource : AiLocalModelDataSource {

    override suspend fun upsert(model: LocalModel) = Unit

    override suspend fun delete(id: String) = Unit

    override suspend fun loadAll(): List<LocalModel> = emptyList()

    override fun observeAll(): Flow<List<LocalModel>> = MutableStateFlow(emptyList())
}

/**
 * 空端侧模型个性化设置数据源。
 *
 * 不保存任何覆盖值，仓库按模型默认值计算推理属性。
 *
 * @author Joker.X
 */
private class FakeLocalModelConfigDataSource : AiLocalModelConfigDataSource {

    override suspend fun upsert(modelId: String, config: LocalModelConfig) = Unit

    override suspend fun delete(modelId: String) = Unit

    override fun observeAll(): Flow<Map<String, LocalModelConfig>> = MutableStateFlow(emptyMap())
}

/** 保留工具设置并可模拟持久化失败。 */
private class FakeToolCatalogStoreDataSource : AiToolCatalogStoreDataSource {
    /** 故障开关。 */
    @Volatile
    var fail = false

    /** 最近成功写入的设置。 */
    @Volatile
    private var stored: AiToolCatalogSettings? = null

    /** 读取故障与写入故障独立模拟。 */
    var readFailure = false

    /** 返回最近成功写入的工具设置，读取异常时抛出错误。 */
    override suspend fun readSettings(): AiToolCatalogSettings? {
        check(!readFailure)
        return stored
    }

    /**
     * 按故障开关保存工具设置。
     * @param settings 待保存设置
     * @return 写入结果
     */
    override suspend fun writeSettings(settings: AiToolCatalogSettings): Result<Unit> = runCatching {
        check(!fail)
        stored = settings
    }
}

/** 生图设置数据源空实现。 */
private class HistoryImageGenSettingsStore : com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSource {
    override suspend fun readSettings(): com.joker.defthand.feature.ai.api.datastore.ImageGenSettings? = null
    override suspend fun writeSettings(settings: com.joker.defthand.feature.ai.api.datastore.ImageGenSettings): Result<Unit> = Result.success(Unit)
}

/** 生图凭据数据源空实现。 */
private class HistoryImageGenCredentialsStore : com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSource {
    override suspend fun readCredentials(): com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials = com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials()
    override suspend fun writeCredentials(credentials: com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials): Result<Unit> = Result.success(Unit)
}