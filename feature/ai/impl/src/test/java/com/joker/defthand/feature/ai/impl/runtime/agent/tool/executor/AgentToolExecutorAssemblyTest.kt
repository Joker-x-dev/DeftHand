package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskArchive
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskArchiveSession
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskEngine
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskEngineOutcome
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskEngineStatus
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskNotifier
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskPlatformEffects
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledTaskDao
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledArchive
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledNotifier
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledEffects
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubDiscovery
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubTransport
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPackageInstaller
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSessionRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.FakeSubagentSettingsDataSource
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentConcurrencyPool
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentExecutor
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunToolHandler
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentSessionStore
import com.joker.defthand.feature.ai.impl.runtime.subagent.newSubagentSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.joker.defthand.feature.ai.impl.runtime.web.AgentWebRuntime
import java.io.File
import java.nio.file.Files
import javax.inject.Provider
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader

/**
 * 工具执行层装配测试。
 *
 * 核对已接入执行器的工具名集合、需求注册表登记与模型工具目录三者一致：
 * 执行器新增或改名时必须同步登记与目录声明，避免模型看到工具却执行不了。
 *
 * @author Joker.X
 */
class AgentToolExecutorAssemblyTest {

    /** 不支持的子操作、越界值及错误类型必须在弹出授权前被拒绝。 */
    @Test
    fun validateBeforeAuthorization() {
        val dispatcher = dispatcher(DefaultAgentToolRequirementRegistry(), newSandbox())
        val invalid = listOf(
            ToolCall("read", "get_device_state", """{"target":"nfc"}"""),
            ToolCall("write", "set_device_state", """{"target":"nfc","enabled":true}"""),
            ToolCall("range", "set_brightness", """{"percent":101}"""),
            ToolCall("timeout", "set_screen_timeout", """{"seconds":-1}"""),
            ToolCall("type", "set_device_state", """{"target":"wifi","enabled":{}}"""),
            ToolCall("missing", "set_setting", "{}"),
        )
        invalid.forEach { call -> kotlin.test.assertNotNull(dispatcher.authorizationFailure(call), call.name) }
        kotlin.test.assertNull(dispatcher.authorizationFailure(ToolCall("ok", "get_device_state", """{"target":"wifi"}""")))
    }


    /** 已接入执行层的工具名集合。 */
    private val expected = setOf(
        "observe_screen",
        "ask_explorer",
        "release_gui",
        "tap",
        "tap_area",
        "tap_element",
        "click_sequence",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
        "type_text",
        "set_clipboard",
        "get_clipboard",
        "press_key",
        "wait",
        "wait_for_text",
        "wait_for_package",
        "open_system_panel",
        "read_file",
        "write_file",
        "edit_file",
        "stat_file",
        "list_directory",
        "glob_files",
        "grep_files",
        "read_image",
        "memory_get",
        "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget",
        "get_setting",
        "set_setting",
        "get_device_state",
        "set_device_state",
        "app_state_control",
        "get_current_context",
        "get_display_state",
        "set_brightness",
        "set_screen_timeout",
        "set_do_not_disturb",
        "set_volume",
        "set_sound_mode",
        "get_sound_state",
        "get_logcat",
        "device_status",
        "network_info",
        "inspect_app",
        "top_memory_apps",
        "top_storage_apps",
        "media_control",
        "get_flashlight",
        "set_flashlight",
        "search_apps",
        "launch_app",
        "open_uri",
        "set_alarm",
        "set_timer",
        "list_alarms",
        "list_active_timers",
        "skills_list",
        "skills_read",
        "skills_read_resource",
        "skills_list_curated",
        "subagent",
        "web_search",
        "fetch_url",
        "browser_use",
        // 补齐的 14 个工具
        "present_to_user",
        "get_hotspot",
        "set_hotspot",
        "wifi_credentials",
        "read_sms_code",
        "get_device_environment",
        "get_current_location",
        "app_usage_summary",
        "recent_app_activity",
        "get_health_summary",
        "recent_notifications",
        "search_notification_history",
        "skills_inspect_github",
        "skills_install_from_github",
        "manage_automation",
        "generate_image",
        "scheduled_tasks",
        "scheduled_task_update_memo",
        "scheduled_task_report",
    )

    /** 网页工具设置数据源假实现，装配测试不读写真实存储。 */
    private object FakeWebToolSettingsStore : AiWebToolSettingsStoreDataSource {

        override suspend fun readSettings(): AiWebToolSettings? = null

        override suspend fun writeSettings(settings: AiWebToolSettings): Result<Unit> = Result.success(Unit)
    }

    /**
     * 构造测试用聚合器。
     *
     * @param registry 工具需求注册表
     * @param sandbox 文件访问沙箱
     * @return 工具执行聚合器
     * @author Joker.X
     */
    private fun dispatcher(
        registry: DefaultAgentToolRequirementRegistry,
        sandbox: AgentFileSandbox,
    ): AgentToolDispatcher {
        val webSettings = AiWebToolSettingsRepository(FakeWebToolSettingsStore)
        val webRuntime = AgentWebRuntime()
        return AgentToolExecutorModule.provideAgentToolDispatcher(
        capabilitySource = AgentCapabilitySource { AgentToolCapabilities(rootAvailable = true) },
        registry = registry,
        gateway = FakeAgentToolActionGateway(),
        verifier = AgentToolTargetVerifier { _, _ -> AgentToolTargetVerdict.Proceed },
        observations = AgentToolObservationStore(),
        screenObservation = FakeAgentScreenObservationSource(),
        privilegeRunner = FakeAgentPrivilegeCommandRunner(),
        deviceFacts = FakeAgentDeviceFacts(),
        fileSandbox = sandbox,
        imageAttachment = FakeAgentImageAttachmentSource(),
        memory = AgentMemoryRepository(FakeAgentMemoryStore()),
        catalogState = javax.inject.Provider { error("装配测试不访问真实偏好") },
        appController = FakeAgentAppController(),
        clock = FakeAgentClockController(),
        skills = FakeAgentSkillSource(),
        // 子代理工具只核对装配结果，执行器在此不参与运行。
        subagentRun = subagentRunHandler(registry),
        // 网页工具只核对装配结果，浏览器会话在装配测试中不会被创建。
        webSearch = WebSearchToolHandler(webRuntime, webSettings),
        fetchUrl = FetchUrlToolHandler(webRuntime, webSettings),
        browserUse = BrowserUseToolHandler(
            sessionProvider = { error("装配测试不创建浏览器会话") },
            sessionKeyProvider = { AiBrowserSessionKeys.MANUAL },
            settingsRepository = webSettings,
        ),
        // 外部工具由 MCP 服务器在运行期登记，装配测试使用空注册表。
        dynamicTools = AgentDynamicToolRegistry(registry),
        // 通知与技能安装只核对装配结果，网络与文件系统在装配测试中不会被访问。
        notificationRepository = ListenerAgentNotificationRepository(granted = { false }),
        usageSource = AgentUsageSource { AgentUsageRead.Denied },
        skillDiscovery = SkillGitHubDiscovery(FakeSkillGitHubTransport()),
        skillDownloader = FakeSkillGitHubTransport(),
        skillInstaller = SkillPackageInstaller(
            root = Files.createTempDirectory("skills-temp").toFile(),
            builtinSkillIds = { emptySet() },
        ),
        skillWorkspace = FakeSkillInstallWorkspace(),
        displayHandover = FakeAgentDisplayHandover(),
        // 录制与规则管理只核对装配结果，订阅数据源在装配测试中不会被访问。
        snapshots = javax.inject.Provider { error("装配测试无需读取快照") },
        subscriptionRepository = SubscriptionRepository(
            indexDataSource = FakeSubscriptionIndexDataSource(),
            fileDataSource = FakeSubscriptionFileDataSource(),
        ),
        // 生图工具只核对装配结果，执行器在装配测试中不会被调用。
        generateImage = GenerateImageToolHandler(
            settingsRepository = com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository(
                FakeImageGenSettingsStore(),
                FakeImageGenCredentialsStore(),
                FakeAiProviderConfigRepository(),
            ),
            generatedImageRepository = FakeGeneratedImageRepository(),
            messageRepository = object : com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenConversationHistory {
                override suspend fun messages(conversationId: String) = emptyList<com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity>()
            },
            runContextHolder = com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder(),
            httpClients = com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenHttpClients(okhttp3.OkHttpClient()),
        ),
        exclusiveGate = AgentToolExclusiveGate(),
        // 定时任务执行器在装配测试中只核对工具名与登记一致性，不触发运行。
        scheduledTaskRepository = ScheduledTaskRepository(FakeScheduledTaskDao(), dagger.Lazy { FakeScheduledTaskAlarmSync() }),
        scheduledTaskRunner = ScheduledTaskRunner(
            repository = ScheduledTaskRepository(FakeScheduledTaskDao(), dagger.Lazy { FakeScheduledTaskAlarmSync() }),
            engine = ScheduledTaskEngine { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED) },
            archive = FakeScheduledArchive(),
            notifier = FakeScheduledNotifier(),
            effects = FakeScheduledEffects(),
            alarmSync = FakeScheduledTaskAlarmSync(),
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()),
        ),
    )
    }

    /**
     * 构造装配测试用的子代理派发工具。
     *
     * @param registry 工具需求注册表
     * @return 派发工具执行器
     * @author Joker.X
     */
    private fun subagentRunHandler(
        registry: DefaultAgentToolRequirementRegistry,
    ): SubagentRunToolHandler {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val executor = SubagentExecutor(
            runStream = AgentRunStream { emptyFlow() },
            sessionStore = SubagentSessionStore(FakeSubagentSessionRepository()),
            concurrencyPool = SubagentConcurrencyPool(),
            runContextHolder = SubagentRunContextHolder(),
            settingsState = newSubagentSettingsState(scope, FakeSubagentSettingsDataSource()),
            requirementRegistry = registry,
            baseToolExecutor = Provider { ToolExecutor { ToolResult(content = "{}") } },
        )
        return SubagentRunToolHandler(executor)
    }

    /**
     * 创建测试用文件沙箱。
     *
     * @return 以临时目录为根目录的文件沙箱
     * @author Joker.X
     */
    private fun newSandbox(): AgentFileSandbox {
        val root = Files.createTempDirectory("agent-executor-assembly").toFile()
        root.deleteOnExit()
        return agentFileSandboxOf(root)
    }

    /** 已接入工具集合与预期一致。 */
    @Test
    fun `已接入工具集合固定`() {
        val dispatcher = dispatcher(DefaultAgentToolRequirementRegistry(), newSandbox())
        assertEquals(expected, dispatcher.supportedToolNames)
    }

    /** 注册表只允许四个历史文本名称缺少独立执行器。 */
    @Test
    fun `已接入工具全部完成登记`() {
        val registry = DefaultAgentToolRequirementRegistry()
        val legacyNames = setOf("input_text", "replace_text", "clear_text", "paste_text")
        assertEquals(expected + legacyNames, registry.toolNames.toSet())
    }

    /** 已接入工具全部进入模型工具目录。 */
    @Test
    fun `已接入工具全部进入工具目录`() {
        val registry = DefaultAgentToolRequirementRegistry()
        val catalog = DefaultAgentToolCatalog(registry, DefaultAgentToolCatalog.defaultSections())
        val options = AgentToolCatalogOptions(
            terminalTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            skillGitHubDiscovery = true,
            skillGitHubInstall = true,
            memoryTools = true,
            imageGenTools = true,
            // 目录发布同时覆盖主对话管理工具与运行内自作用域工具
            scheduledTaskManage = true,
            scheduledTaskSelfRun = true,
        )
        val published = catalog
            .descriptors(
                capabilities = AgentToolCapabilities(rootAvailable = true),
                options = options,
            )
            .mapTo(mutableSetOf()) { descriptor -> descriptor.name }
        val personal = setOf("mind_read", "mind_update", "mind_write_brief", "mind_forget")
        assertEquals(expected - personal, published)
        val chat = catalog.descriptors(
            capabilities = AgentToolCapabilities(rootAvailable = true),
            options = options.copy(scheduledTaskSelfRun = false),
        ).map { it.name }.toSet()
        assertEquals(expected, published + chat)
    }

    /** 没有小窗会话时 present_to_user 返回虚拟屏不可用，而不是假装成功。 */
    @Test
    fun `present_to_user 无会话时返回虚拟屏不可用`() = runBlocking {
        val dispatcher = dispatcher(DefaultAgentToolRequirementRegistry(), newSandbox())
        val result = dispatcher.dispatch(
            ToolCall(id = "call-1", name = "present_to_user", argumentsJson = "{}"),
        )
        val payload = result.payload()
        assertEquals(
            AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE,
            payload["code"]?.jsonPrimitive?.content,
        )
    }
}

/** 测试用技能安装工作区，使用 JVM 临时目录。 */
private class FakeSkillInstallWorkspace : AgentSkillInstallWorkspace {
    override fun tempDirectory(): File = Files.createTempDirectory("skill-github").toFile()
}

/** 测试用虚拟屏会话移交假实现，装配测试不建立真实小窗。 */
private class FakeAgentDisplayHandover : AgentDisplayHandover {
    override fun isSessionActive(): Boolean = false

    override suspend fun targetPackage(): String? = null

    override suspend fun releaseSession() = Unit
}

/** 测试用 GitHub 传输假实现，不访问网络。 */
private class FakeSkillGitHubTransport : SkillGitHubTransport, com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader {
    override fun get(url: String): Result<SkillHttpResponse> =
        Result.success(SkillHttpResponse(code = 200, body = "{}"))

    override fun download(owner: String, repository: String, ref: String, destination: File): Result<Unit> =
        Result.failure(IllegalStateException("装配测试不下载技能包"))
}

/** 测试用订阅索引数据源假实现，装配测试不读写数据库。 */
private class FakeSubscriptionIndexDataSource : SubscriptionIndexDataSource {
    override fun observeItems() = emptyFlow<List<RuleSubsItemEntity>>()

    override suspend fun queryItems(): List<RuleSubsItemEntity> = emptyList()

    override suspend fun upsertItem(item: RuleSubsItemEntity) = Unit

    override suspend fun updateItemEnable(id: Long, enable: Boolean) = Unit

    override suspend fun deleteItem(id: Long) = Unit
}

/** 测试用订阅文件数据源假实现，装配测试不读写文件。 */
private class FakeSubscriptionFileDataSource : SubscriptionFileDataSource {
    override fun read(id: Long): RawSubscription? = null

    override fun write(subscription: RawSubscription) = Unit

    override fun delete(id: Long) = Unit

    override fun exists(id: Long): Boolean = false

    override fun readText(uri: android.net.Uri): String = ""
}