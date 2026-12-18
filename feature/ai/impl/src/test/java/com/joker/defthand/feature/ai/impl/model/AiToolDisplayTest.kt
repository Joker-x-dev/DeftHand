package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 工具展示信息测试。
 *
 * 保证当前发布的全部工具都有中文名与专属图标、名称无重复，且未知工具回落英文 ID 与通用图标；
 * 展示信息缺失会让工具页重新出现英文 ID 或无图标行。
 *
 * @author Joker.X
 */
class AiToolDisplayTest {

    /** 当前发布的全部工具名。 */
    private val publishedTools: Set<String> = DefaultAgentToolCatalog(
        DefaultAgentToolRequirementRegistry(),
        DefaultAgentToolCatalog.defaultSections(),
    ).descriptors(
        AgentToolCapabilities(rootAvailable = true),
        ALL_OPTIONS,
    ).map { descriptor -> descriptor.name }.toSet()

    /** 已发布工具都有中文名、无重复、无遗漏。 */
    @Test
    fun `已发布工具显示名全覆盖且无重复`() {
        assertEquals(84, publishedTools.size)
        assertEquals(publishedTools, AiToolDisplay.nameToolIds())
        assertEquals(publishedTools.size, AiToolDisplay.nameToolIds().size)

        val displayNames = publishedTools.map { toolId -> AiToolDisplay.name(toolId) }
        assertTrue(displayNames.all { name -> name.isNotBlank() })
        // 显示名全部是中文名，不应回落为英文工具 ID。
        assertTrue(publishedTools.none { toolId -> AiToolDisplay.name(toolId) == toolId })
        assertEquals(displayNames.size, displayNames.distinct().size)
    }

    /** 已发布工具都有专属图标、无遗漏，并保留通用兜底。 */
    @Test
    fun `已发布工具图标全覆盖`() {
        assertEquals(publishedTools, AiToolDisplay.iconToolIds())
        assertTrue(publishedTools.all { toolId -> AiToolDisplay.hasIcon(toolId) })
        assertEquals(AiImplRes.drawable.ic_tabler_tool, AiToolDisplay.icon("unknown_tool"))
    }

    /** 未知工具回落英文 ID 与通用图标。 */
    @Test
    fun `未知工具选择回落`() {
        val toolId = "unknown_tool"
        assertEquals(toolId, AiToolDisplay.name(toolId))
        assertEquals(false, AiToolDisplay.hasName(toolId))
        assertEquals(false, AiToolDisplay.hasIcon(toolId))
        assertEquals(AiImplRes.drawable.ic_tabler_tool, AiToolDisplay.icon(toolId))
    }

    private companion object {

        /** 全部分组开启时的目录开关。 */
        val ALL_OPTIONS = AgentToolCatalogOptions(
            terminalTools = true,
            browserTools = true,
            deviceDirectTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            skillGitHubDiscovery = true,
            skillGitHubInstall = true,
            memoryTools = true,
            memoryWritable = true,
            localWebSearch = true,
            imageGenTools = true,
        )
    }
}