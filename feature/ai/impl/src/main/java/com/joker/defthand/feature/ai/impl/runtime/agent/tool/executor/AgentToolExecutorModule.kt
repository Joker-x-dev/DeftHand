package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import javax.inject.Provider
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import android.content.Context
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.impl.runtime.action.ActionExecutor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubDiscovery
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPackageInstaller
import com.joker.defthand.feature.ai.impl.runtime.skill.OkHttpSkillGitHubTransport
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunToolHandler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions

/**
 * 工具执行层装配。
 *
 * 生产动作执行接口与执行前校验实现绑定到工具执行层，单个工具执行器在装配入口集中构造，
 * 新增工具只在此列表追加一行，聚合器不按工具名写分支。动作执行接口以接口形式对外提供，
 * 单元测试可以替换为假实现。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentToolExecutorModule {

    /**
     * 提供动作执行接口的生产实现。
     *
     * @param executor 统一动作执行接口
     * @param screen 本轮屏幕目标会话
     * @return 委托无障碍通道的动作执行接口
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentToolActionGateway(
        executor: ActionExecutor,
        screen: AiRunScreenSession,
    ): AgentToolActionGateway = A11yToolActionGateway(executor, screen)

    /**
     * 提供执行前目标校验接口的生产实现。
     *
     * @return 委托 SafetyNet 的目标校验接口
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentToolTargetVerifier(): AgentToolTargetVerifier = SafetyNetToolTargetVerifier()

    /**
     * 提供屏幕观察数据来源的生产实现。
     *
     * @param screen 本轮屏幕目标会话
     * @return 委托感知层的屏幕观察数据来源
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentScreenObservationSource(
        screen: AiRunScreenSession,
        settingsState: AiSettingsState,
        providerConfigRepository: AiProviderConfigRepository,
        localModelRepository: LocalModelRepository,
    ): AgentScreenObservationSource = PerceptionScreenObservationSource(
        screen,
        settingsState,
        providerConfigRepository,
        localModelRepository,
    )

    /**
     * 提供特权命令执行接口的生产实现。
     *
     * @return 复用特权服务与系统服务 Binder 的命令执行接口
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentPrivilegeCommandRunner(): AgentPrivilegeCommandRunner = PrivilegeCommandRunner()

    /**
     * 提供设备能力读取接口的生产实现。
     *
     * @return 委托 Android 系统服务的设备能力实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentDeviceFacts(): AgentDeviceFacts = AndroidDeviceFacts()

    /**
     * 提供文件访问沙箱。
     *
     * 根目录限定为应用私有工作区与应用专属外部目录，工具无法访问键值存储、数据库与会话截图。
     *
     * @param context 应用上下文
     * @return 文件访问沙箱
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentFileSandbox(@ApplicationContext context: Context): AgentFileSandbox =
        AgentFileSandbox(AgentFileRoots.workspaceRoots(context))

    /**
     * 提供图片附件通道。
     *
     * @param context 应用上下文
     * @return 图片附件通道实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentImageAttachmentSource(@ApplicationContext context: Context): AgentImageAttachmentSource =
        AndroidAgentImageAttachmentSource(context)

    /**
     * 提供记忆存储后端。
     *
     * @return 基于 MMKV 的记忆存储
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentMemoryStore(): AgentMemoryStore = MmkvAgentMemoryStore()

    /**
     * 提供记忆仓库。
     *
     * @param store 记忆存储后端
     * @return 全局作用域的记忆仓库
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentMemoryRepository(store: AgentMemoryStore): AgentMemoryRepository =
        AgentMemoryRepository(store)

    /**
     * 提供应用检索、启动与 URI 打开能力。
     *
     * @param context 应用上下文
     * @param screen 本轮屏幕目标会话
     * @return 委托包管理器、应用列表仓库与虚拟屏会话的实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentAppController(
        @ApplicationContext context: Context,
        screen: AiRunScreenSession,
    ): AgentAppController = AndroidAgentAppController(context, screen)

    /**
     * 提供系统时钟应用读写能力。
     *
     * @param context 应用上下文
     * @return 委托标准时钟 Intent 与时钟提供者的实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentClockController(@ApplicationContext context: Context): AgentClockController =
        AndroidAgentClockController(context)

    /**
     * 提供技能数据来源。
     *
     * 内置技能与用户安装技能经同一仓库合并，工具不需要区分内容来自 assets 还是应用私有目录。
     *
     * @param registry 技能仓库
     * @return 读取技能元信息、正文与资源的来源
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentSkillSource(registry: SkillRegistry): AgentSkillSource =
        RegistryAgentSkillSource(registry)

    /**
     * 提供工具执行聚合器。
     *
     * @param registry 工具需求注册表
     * @param gateway 动作执行接口
     * @param verifier 执行前目标校验接口
     * @param observations 观察快照仓库
     * @param screenObservation 屏幕观察数据来源
     * @param privilegeRunner 特权命令执行接口
     * @param deviceFacts 设备能力读取接口
     * @param fileSandbox 文件访问沙箱
     * @param imageAttachment 图片附件通道
     * @param memory 记忆仓库
     * @param catalogState 执行时的记忆访问开关
     * @param appController 应用检索与启动能力
     * @param clock 系统时钟应用读写能力
     * @param skills 技能数据来源
     * @param subagentRun 子智能体委派工具执行器
     * @param webSearch 网页搜索执行器
     * @param fetchUrl 网页正文读取执行器
     * @param browserUse 共享浏览器执行器
     * @param dynamicTools 动态工具注册表，提供外部工具的运行期执行器
     * @param screen 本轮屏幕目标会话，用于标记只访问网页的工具调用
     * @return 已装配全部工具执行器的聚合器
     * @author Joker.X
     */

    /**
     * 提供通知仓库的生产实现。
     *
     * 只读取当前通知，不保留历史。
     * @return 通知仓库实现
     */
    @Provides
    @Singleton
    fun provideAgentNotificationRepository(): AgentNotificationRepository = ListenerAgentNotificationRepository()

    /**
     * 提供应用使用事件来源。
     * @param context 应用上下文
     * @return 系统使用事件来源
     */
    @Provides
    @Singleton
    fun provideAgentUsageSource(@ApplicationContext context: Context): AgentUsageSource =
        AndroidAgentUsageSource(context)

    /**
     * 提供技能压缩包下载通道。
     *
     * @param transport GitHub 请求通道
     * @return 下载通道
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSkillArchiveDownloader(
        transport: OkHttpSkillGitHubTransport,
    ): SkillArchiveDownloader = transport

    /**
     * 提供虚拟屏画面移交能力。
     *
     * @return 委托小窗会话状态的移交实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentDisplayHandover(): AgentDisplayHandover = AiDisplaySessionHandover()

    /**
     * 提供技能安装临时工作区。
     *
     * @param context 应用上下文
     * @return 基于应用缓存目录的工作区
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentSkillInstallWorkspace(
        @ApplicationContext context: Context,
    ): AgentSkillInstallWorkspace = AndroidAgentSkillInstallWorkspace(context)


    /**
     * 提供生图工具执行器。
     *
     * @param imageGenSettingsRepository 生图设置仓库
     * @param generatedImageRepository 受管生成图片仓库
     * @param conversationMessageRepository 对话消息仓库
     * @param runContextHolder 生图运行上下文
     * @param httpClients 生图 HTTP 客户端
     * @return 生图工具执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideGenerateImageToolHandler(
        imageGenSettingsRepository: com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository,
        generatedImageRepository: com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository,
        conversationMessageRepository: com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenConversationHistory,
        runContextHolder: com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder,
        httpClients: com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenHttpClients,
    ): GenerateImageToolHandler = GenerateImageToolHandler(
        settingsRepository = imageGenSettingsRepository,
        generatedImageRepository = generatedImageRepository,
        messageRepository = conversationMessageRepository,
        runContextHolder = runContextHolder,
        httpClients = httpClients,
    )

    @Provides
    @Singleton
    fun provideAgentToolDispatcher(
        capabilitySource: AgentCapabilitySource,
        registry: AgentToolRequirementRegistry,
        gateway: AgentToolActionGateway,
        verifier: AgentToolTargetVerifier,
        observations: AgentToolObservationStore,
        screenObservation: AgentScreenObservationSource,
        privilegeRunner: AgentPrivilegeCommandRunner,
        deviceFacts: AgentDeviceFacts,
        fileSandbox: AgentFileSandbox,
        imageAttachment: AgentImageAttachmentSource,
        memory: AgentMemoryRepository,
        catalogState: Provider<AiToolCatalogState>,
        appController: AgentAppController,
        clock: AgentClockController,
        skills: AgentSkillSource,
        subagentRun: SubagentRunToolHandler,
        webSearch: WebSearchToolHandler,
        fetchUrl: FetchUrlToolHandler,
        browserUse: BrowserUseToolHandler,
        dynamicTools: AgentDynamicToolRegistry,
        notificationRepository: AgentNotificationRepository,
        usageSource: AgentUsageSource,
        skillDiscovery: SkillGitHubDiscovery,
        skillDownloader: SkillArchiveDownloader,
        skillInstaller: SkillPackageInstaller,
        skillWorkspace: AgentSkillInstallWorkspace,
        displayHandover: AgentDisplayHandover,
        snapshots: Provider<com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository>,
        subscriptionRepository: com.joker.defthand.feature.rule.api.repository.SubscriptionRepository,
        generateImage: GenerateImageToolHandler,
        exclusiveGate: AgentToolExclusiveGate,
        scheduledTaskRepository: com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository,
        scheduledTaskRunner: com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner,
    ): AgentToolDispatcher {
        val coordinates = AgentCoordinateResolver(gateway, observations)
        val targets = AgentNodeTargetResolver(gateway, observations)
        val scroller = AgentScrollRunner(gateway)
        val fileOperations = AgentFileToolOperations(fileSandbox)
        val fileSearch = AgentFileSearch(fileSandbox)
        return AgentToolDispatcher(
            handlers = listOf<AgentToolHandler<*>>(
                ObserveScreenToolHandler(screenObservation, observations),
                AskExplorerToolHandler(screenObservation, observations),
                ReleaseGuiToolHandler(observations),
                TapToolHandler(coordinates, gateway),
                TapAreaToolHandler(coordinates, gateway),
                TapElementToolHandler(targets, verifier, gateway),
                ClickSequenceToolHandler(targets, verifier, gateway),
                LongPressToolHandler(coordinates, gateway),
                LongPressElementToolHandler(targets, verifier, gateway),
                SwipeToolHandler(coordinates, gateway),
                ScrollToolHandler(scroller),
                ScrollElementToolHandler(targets, scroller),
                TypeTextToolHandler(targets, gateway),
                SetClipboardToolHandler(gateway),
                GetClipboardToolHandler(gateway),
                PressKeyToolHandler(gateway),
                WaitToolHandler(gateway),
                WaitForTextToolHandler(gateway),
                WaitForPackageToolHandler(gateway),
                OpenSystemPanelToolHandler(gateway),
                ReadFileToolHandler(fileOperations),
                WriteFileToolHandler(fileOperations),
                EditFileToolHandler(fileOperations),
                StatFileToolHandler(fileOperations),
                ListDirectoryToolHandler(fileOperations),
                GlobFilesToolHandler(fileSearch),
                GrepFilesToolHandler(fileSearch),
                ReadImageToolHandler(fileSandbox, imageAttachment),
                MemoryGetToolHandler(memory),
                MemoryWriteToolHandler(memory),
                MindToolHandler(BuiltinTool.MIND_READ, memory) { catalogState.get().isEnabled(it) },
                MindToolHandler(BuiltinTool.MIND_UPDATE, memory) { catalogState.get().isEnabled(it) },
                MindToolHandler(BuiltinTool.MIND_WRITE_BRIEF, memory) { catalogState.get().isEnabled(it) },
                MindToolHandler(BuiltinTool.MIND_FORGET, memory) { catalogState.get().isEnabled(it) },
                GetSettingToolHandler(privilegeRunner, deviceFacts),
                SetSettingToolHandler(privilegeRunner, deviceFacts),
                GetDeviceStateToolHandler(privilegeRunner, deviceFacts),
                SetDeviceStateToolHandler(privilegeRunner, deviceFacts),
                AppStateControlToolHandler(privilegeRunner, deviceFacts),
                GetCurrentContextToolHandler(deviceFacts),
                GetDisplayStateToolHandler(privilegeRunner, deviceFacts),
                SetBrightnessToolHandler(privilegeRunner, deviceFacts),
                SetScreenTimeoutToolHandler(privilegeRunner, deviceFacts),
                SetDoNotDisturbToolHandler(privilegeRunner, deviceFacts),
                SetVolumeToolHandler(deviceFacts),
                SetSoundModeToolHandler(deviceFacts),
                GetSoundStateToolHandler(deviceFacts),
                GetLogcatToolHandler(privilegeRunner),
                DeviceStatusToolHandler(deviceFacts),
                NetworkInfoToolHandler(privilegeRunner, deviceFacts),
                InspectAppToolHandler(deviceFacts),
                TopMemoryAppsToolHandler(privilegeRunner),
                TopStorageAppsToolHandler(privilegeRunner),
                MediaControlToolHandler(privilegeRunner, deviceFacts),
                GetFlashlightToolHandler(deviceFacts),
                SetFlashlightToolHandler(deviceFacts),
                SearchAppsToolHandler(appController),
                LaunchAppToolHandler(appController),
                OpenUriToolHandler(appController),
                SetAlarmToolHandler(clock),
                SetTimerToolHandler(clock),
                ListAlarmsToolHandler(clock),
                ListActiveTimersToolHandler(clock),
                ManageAutomationToolHandler(subscriptionRepository) { AutomationSnapshotEditor(subscriptionRepository, snapshots.get()) },
                // 定时任务管理与本任务自作用域工具
                ScheduledTasksToolHandler(scheduledTaskRepository, scheduledTaskRunner),
                ScheduledTaskUpdateMemoToolHandler(scheduledTaskRepository),
                ScheduledTaskReportToolHandler(),
                SkillsListToolHandler(skills),
                SkillsReadToolHandler(skills),
                SkillsReadResourceToolHandler(skills),
                SkillsListCuratedToolHandler(skills),
                // 热点读写
                GetHotspotToolHandler(privilegeRunner),
                SetHotspotToolHandler(privilegeRunner),
                // Wi-Fi 凭据
                WifiCredentialsToolHandler(privilegeRunner),
                // 短信验证码
                ReadSmsCodeToolHandler(privilegeRunner),
                // 当前位置
                GetCurrentLocationToolHandler(deviceFacts),
                // 设备环境
                GetDeviceEnvironmentToolHandler(deviceFacts),
                // 应用使用统计
                AppUsageSummaryToolHandler(usageSource),
                RecentAppActivityToolHandler(usageSource),
                // 健康摘要
                GetHealthSummaryToolHandler(),
                // 通知
                RecentNotificationsToolHandler(notificationRepository),
                SearchNotificationHistoryToolHandler(notificationRepository),
                // 技能 GitHub
                SkillsInspectGithubToolHandler(skillDiscovery),
                SkillsInstallFromGithubToolHandler(
                    discovery = skillDiscovery,
                    downloader = skillDownloader,
                    installer = skillInstaller,
                    workspace = skillWorkspace,
                ),
                // 结果呈现
                PresentToUserToolHandler(appController, displayHandover),
                subagentRun,
                webSearch,
                fetchUrl,
                browserUse,
                generateImage,
            ),
            registry = registry,
            gateway = gateway,
            dynamicTools = dynamicTools,
            exclusiveGate = exclusiveGate,
            capabilitySource = capabilitySource,
        )
    }

    /**
     * 把聚合器绑定为工具执行入口。
     *
     * @param dispatcher 工具执行聚合器
     * @return 工具执行入口契约
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideToolExecutor(dispatcher: AgentToolDispatcher): ToolExecutor = dispatcher

    /**
     * 把聚合器绑定为可在协程中取消的工具执行入口。
     *
     * @param dispatcher 工具执行聚合器
     * @return 可在协程中取消的工具执行入口
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentSuspendingToolExecutor(dispatcher: AgentToolDispatcher): AgentSuspendingToolExecutor = dispatcher
}
