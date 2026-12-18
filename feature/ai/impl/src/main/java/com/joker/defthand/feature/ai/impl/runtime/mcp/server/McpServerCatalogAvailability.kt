package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.state.AgentToolCapabilityState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import kotlinx.coroutines.runBlocking

/**
 * 本地 MCP 服务的工具可发布范围计算。
 *
 * 统一读取工具目录开关与设备能力，按设备可用性、用户工具开关与 Root 开关裁剪目录条目；
 * 工具执行桥与设置页共用同一计算结果，保证展示的可用分级与实际发布范围一致。
 *
 * @param catalogState 工具目录开关状态
 * @param capabilityState 设备能力状态
 * @param toolCatalog 工具目录组装器
 * @author Joker.X
 */
internal class McpServerCatalogAvailability(
    private val catalogState: AiToolCatalogState,
    private val capabilityState: AgentToolCapabilityState,
    private val toolCatalog: DefaultAgentToolCatalog,
) {

    /**
     * 构造列表阶段的工具条目。
     *
     * 列表按设备能力与工具开关裁剪目录，但不因无障碍瞬时断开而隐藏屏幕工具，执行前由执行层复核连接状态。
     *
     * @param allowRoot 是否允许 Root 能力
     * @return 工具目录全部条目，包含未启用项
     */
    fun descriptorsForListing(allowRoot: Boolean): List<AgentToolDescriptor> {
        ensureLoaded()
        val capabilities = capabilityState.capabilities.value
        val effective = if (allowRoot) capabilities else capabilities.copy(rootAvailable = false)
        return toolCatalog.descriptors(effective.copy(accessibilityAvailable = true), catalogState.catalogOptions.value)
    }

    /**
     * 计算指定配置下允许对外发布的本机工具。
     *
     * @param settings 当前服务配置
     * @return 已启用的可对外工具条目
     */
    fun exposedFunctions(settings: McpServerHostSettings): List<AgentToolDescriptor> =
        McpServerToolPolicy.exposedDescriptors(descriptorsForListing(settings.allowRoot), settings.tiers)

    /**
     * 汇总当前配置下本机存在可用工具的分级。
     *
     * @param allowRoot 是否允许 Root 能力
     * @return 存在至少一个已启用工具的分级集合
     */
    fun availableTiers(allowRoot: Boolean): Set<McpExposureTier> =
        McpServerToolPolicy.availableTiers(descriptorsForListing(allowRoot))

    /** 确保工具目录开关已从持久化存储加载。 */
    private fun ensureLoaded() {
        runCatching { runBlocking { catalogState.load() } }
    }
}
