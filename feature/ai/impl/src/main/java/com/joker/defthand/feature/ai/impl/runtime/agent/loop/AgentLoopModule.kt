package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSession
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AgentModelRetry
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolScreenshotRecorder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Agent 主循环装配。
 *
 * 循环本身不持有运行状态，运行期状态全部由每次运行创建，因此以单例装配即可；工具执行器、运行控制与
 * 审批策略属于单次运行的输入，不进入本模块的装配范围。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentLoopModule {

    /**
     * 提供系统提示组装器。
     *
     * @return 使用随 App 发布模板的系统提示组装器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentPromptBuilder(): AgentPromptBuilder = AgentPromptBuilder()

    /**
     * 提供模型请求重试策略。
     *
     * 重试等待通过运行控制协同取消与暂停，因此不依赖其他注入项。
     *
     * @return 模型请求重试策略
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentModelRetry(): AgentModelRetry = AgentModelRetry()

    /**
     * 提供 Agent 主循环。
     *
     * @param providerClientFactory Provider 客户端工厂
     * @param toolCatalog 工具目录组装器
     * @param contextSession 上下文会话
     * @param promptBuilder 系统提示组装器
     * @param modelRetry 模型请求重试策略
     * @param screenshots 工具执行后的操作截图采集
     * @return Agent 主循环
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentLoop(
        providerClientFactory: ProviderClientFactory,
        toolCatalog: DefaultAgentToolCatalog,
        contextSession: AgentContextSession,
        promptBuilder: AgentPromptBuilder,
        modelRetry: AgentModelRetry,
        screenshots: AgentToolScreenshotRecorder,
    ): AgentLoop = AgentLoop(
        providerClientFactory = providerClientFactory,
        toolCatalog = toolCatalog,
        contextSession = contextSession,
        promptBuilder = promptBuilder,
        modelRetry = modelRetry,
        screenshots = screenshots,
    )
}
