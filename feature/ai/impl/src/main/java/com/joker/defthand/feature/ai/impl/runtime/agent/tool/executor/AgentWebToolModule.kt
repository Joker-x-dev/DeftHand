package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.Context
import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserRunSession
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSessionRegistry
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentResourceScope
import com.joker.defthand.feature.ai.impl.runtime.web.AgentWebRuntime
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 网页与浏览器工具装配。
 *
 * 网页运行时与三个工具执行器集中在此构造：网页运行时持有匿名 HTTP 客户端与正文快照缓存，
 * 浏览器执行器按会话键复用同一个 WebView。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentWebToolModule {

    /**
     * 提供网页运行时。
     *
     * @return 网页抓取、正文提取与内置免配置搜索的运行时
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentWebRuntime(): AgentWebRuntime = AgentWebRuntime()

    /**
     * 提供网页搜索执行器。
     *
     * @param runtime 网页运行时
     * @param settingsRepository 网页工具设置仓库
     * @return 网页搜索执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideWebSearchToolHandler(
        runtime: AgentWebRuntime,
        settingsRepository: AiWebToolSettingsRepository,
    ): WebSearchToolHandler = WebSearchToolHandler(runtime, settingsRepository)

    /**
     * 提供网页正文读取执行器。
     *
     * @param runtime 网页运行时
     * @param settingsRepository 网页工具设置仓库
     * @return 网页正文读取执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideFetchUrlToolHandler(
        runtime: AgentWebRuntime,
        settingsRepository: AiWebToolSettingsRepository,
    ): FetchUrlToolHandler = FetchUrlToolHandler(runtime, settingsRepository)

    /**
     * 提供共享浏览器执行器。
     *
     * @param context 应用上下文
     * @param settingsRepository 网页工具设置仓库
     * @return 浏览器执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideBrowserUseToolHandler(
        @ApplicationContext context: Context,
        settingsRepository: AiWebToolSettingsRepository,
    ): BrowserUseToolHandler = BrowserUseToolHandler(
        // 会话键在每次调用时解析：运行中指向当前对话，空闲时指向手动浏览会话。
        sessionProvider = { BrowserSessionRegistry.session(context, BrowserRunSession.current()) },
        sessionKeyProvider = { BrowserRunSession.current() },
        subagentSessionProvider = { scope -> BrowserSessionRegistry.session(context, scope.browserKey) },
        settingsRepository = settingsRepository,
    ).also {
        // 子智能体资源作用域释放时关闭其专属浏览器会话，避免离屏 WebView 长期驻留。
        SubagentResourceScope.BrowserCleanup.close = { key ->
            BrowserSessionRegistry.closeSession(key)
        }
    }
}
