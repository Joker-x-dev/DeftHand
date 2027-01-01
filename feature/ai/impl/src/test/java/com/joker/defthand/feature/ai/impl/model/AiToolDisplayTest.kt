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
        assertTrue("scheduled_tasks" in publishedTools)
        assertEquals(BuiltinTool.entries.size, BuiltinTool.byId.size)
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

    /** 中文回复中的工具引用使用显示名，保留代码与外部工具。 */
    @Test
    fun renderAnswerTools() {
        assertEquals(
            "通过「查找可用功能」和「查询显示状态」读取亮度",
            ToolAnswerLabels.render("通过 `discover_capabilities` 和 get_display_state 读取亮度").replace(" ", ""),
        )
        val example = "示例\n```json\n{\"name\":\"set_alarm\"}\n```\n`external_id`"
        assertEquals(example, ToolAnswerLabels.render(example))
        val protocol = "工具 ID 为 `get_display_state`"
        assertEquals(protocol, ToolAnswerLabels.render(protocol))
        assertEquals("打开应用", AiToolDisplay.name("launch_app"))
        assertEquals("管理定时任务", AiToolDisplay.name("scheduled_tasks"))
    }

    /** 全部内置动作、合并入口和辅助工具均能独立显示中文。 */
    @Test
    fun allToolLabels() {
        assertTrue(BuiltinTool.entries.all { tool -> tool.summary.any { it in '一'..'龥' } && '_' !in tool.summary })
        val ids = publishedTools + ModelToolGroup.byId.keys + setOf("list_tools", "load_tools", "discover_capabilities")
        ids.forEach { id ->
            val label = AiToolDisplay.name(id)
            assertTrue(label.any { it in '一'..'龥' }, id)
            assertEquals("「$label」", ToolAnswerLabels.render(id), id)
            assertEquals("工具： 「$label」", ToolAnswerLabels.render("工具： $id"), id)
        }
    }

    private companion object {

        /** 全部分组开启时的目录开关。 */
        val ALL_OPTIONS = AgentToolCatalogOptions(
            scheduledTaskManage = true,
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
    /** 普通答复转换错误与权限名称，保留应用包名、链接及代码。 */
    @Test
    fun permissionLabels() {
        val rendered = ToolAnswerLabels.render("缺少 LISTENER，返回 `NOTIFICATION_ACCESS_REQUIRED`，TOOL_NOT_AVAILABLE")
        assertEquals("缺少 「通知使用权」，返回 「通知使用权」，「当前对话中工具不可用」", rendered)
        val sample = "com.example.search_apps https://example.org/TOOL_NOT_AVAILABLE"
        assertEquals(sample, ToolAnswerLabels.render(sample))
    }
}
