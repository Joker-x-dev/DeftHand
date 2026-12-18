package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.content.Context
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentSuspendingToolExecutor
import com.joker.defthand.feature.ai.impl.state.AgentToolCapabilityState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 本地 MCP 服务宿主运行期依赖。
 *
 * 服务宿主以进程级对象承载监听与通知生命周期，通过 Hilt 入口点取得工具执行入口、工具目录状态、
 * 设备能力状态与服务配置仓库，保持与页面和其他运行时共享同一实例。
 *
 * @param context 应用上下文
 * @param settingsRepository 服务配置与令牌仓库
 * @param toolExecutor 可在协程中取消的工具执行入口
 * @param toolCatalog 工具目录组装器
 * @param requirementRegistry 工具需求注册表
 * @param catalogState 工具目录开关状态
 * @param capabilityState 设备能力状态
 * @author Joker.X
 */
@Singleton
internal class McpServerHostDependencies @Inject constructor(
    @param:ApplicationContext val context: Context,
    val settingsRepository: McpServerHostSettingsRepository,
    val toolExecutor: AgentSuspendingToolExecutor,
    val toolCatalog: DefaultAgentToolCatalog,
    val requirementRegistry: AgentToolRequirementRegistry,
    val catalogState: AiToolCatalogState,
    val capabilityState: AgentToolCapabilityState,
) {

    /** 工具可发布范围计算，与工具执行桥共享同一目录状态。 */
    val catalogAvailability: McpServerCatalogAvailability = McpServerCatalogAvailability(catalogState, capabilityState, toolCatalog)
}

/**
 * 本地 MCP 服务宿主的 Hilt 入口点。
 *
 * @author Joker.X
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface McpServerHostEntryPoint {

    /**
     * 取得服务宿主依赖。
     *
     * @return 进程内共享的依赖集合
     */
    fun dependencies(): McpServerHostDependencies
}
