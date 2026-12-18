package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.toCatalogOptions
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.AiToolOption

/**
 * 工具目录布局测试。
 *
 * 覆盖分区枚举数量、默认发布集合与工具目录组装器的一致性、分组开关推导、单项禁用与执行层接入标记；
 * 分组与开关推导失效会让设置页展示与运行期目录不一致。
 *
 * @author Joker.X
 */
class AiToolCatalogLayoutTest {

    /** 工具需求注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 待测布局，声明 tap 与 read_file 已接入执行层。 */
    private val layout = AiToolCatalogLayout(
        registry = registry,
        implementedTools = setOf("tap", "read_file"),
    )

    /** 全部分组开启时枚举出全部已发布工具。 */
    @Test
    fun `枚举全部分区与工具`() {
        val groups = layout.groups(AiToolCatalogSettings())
        // 工具总数与工具目录组装器发布的条目保持一致。
        // 含单一 subagent 委派、生图和定时任务管理分组。
        assertEquals(83, layout.totalToolCount)
        assertEquals(83, groups.sumOf { group -> group.tools.size })
        assertEquals(83, groups.flatMap { group -> group.tools }.map { tool -> tool.name }.distinct().size)
        assertEquals(16, groups.size)
        assertEquals(AgentToolCategory.SCREEN, groups.first().category)
        assertEquals(AgentToolCategory.SCHEDULED, groups.last().category)
        // 主对话只发布定时任务管理入口；记事本与交付上报工具仅在任务运行内发布
        assertEquals(1, groups.last().tools.size)
        assertEquals("scheduled_tasks", groups.last().tools.single().name)
    }

    /** 默认设置下的启用集合与工具目录组装器的默认发布集合一致。 */
    @Test
    fun `默认设置与目录组装结果一致`() {
        val catalog = DefaultAgentToolCatalog(
            registry = registry,
            sections = DefaultAgentToolCatalog.defaultSections(),
        )
        val published = catalog.descriptors(
            capabilities = AgentToolCapabilities(rootAvailable = true),
            options = AiToolCatalogSettings().toCatalogOptions(),
        )
            .filter { descriptor -> descriptor.enabled }
            .map { descriptor -> descriptor.name }
            .toSet()
        val enabled = layout.groups(AiToolCatalogSettings())
            .flatMap { group -> group.tools }
            .filter { tool -> tool.enabled }
            .map { tool -> tool.name }
            .toSet()
        assertEquals(published, enabled)
    }

    /** 分组开关按工具目录分区的实际前置条件推导。 */
    @Test
    fun `分组开关按工具声明推导`() {
        assertEquals(emptySet(), layout.requiredOptions("tap"))
        assertEquals(setOf(AiToolOption.TERMINAL_TOOLS), layout.requiredOptions("read_file"))
        assertEquals(setOf(AiToolOption.BROWSER_TOOLS), layout.requiredOptions("browser_use"))
        assertEquals(
            setOf(AiToolOption.BROWSER_TOOLS, AiToolOption.LOCAL_WEB_SEARCH),
            layout.requiredOptions("web_search"),
        )
        assertEquals(
            setOf(AiToolOption.MEMORY_TOOLS, AiToolOption.MEMORY_WRITABLE),
            layout.requiredOptions("memory_write"),
        )
        assertEquals(
            setOf(AiToolOption.SKILL_GITHUB_DISCOVERY),
            layout.requiredOptions("skills_list_curated"),
        )
        assertEquals(
            setOf(AiToolOption.SKILL_GITHUB_INSTALL),
            layout.requiredOptions("skills_install_from_github"),
        )
        assertEquals(
            setOf(AiToolOption.DEVICE_SENSITIVE_READ_TOOLS),
            layout.requiredOptions("recent_notifications"),
        )
        assertEquals(
            setOf(AiToolOption.SCHEDULED_TASKS),
            layout.requiredOptions("scheduled_tasks"),
        )
    }

    /** 分区关闭后组内工具全部不参与发布。 */
    @Test
    fun `分组关闭后组内工具停用`() {
        val enabledSettings = AiToolCatalogSettings(terminalTools = true)
        val enabledGroup = layout.groups(enabledSettings)
            .first { group -> group.category == AgentToolCategory.FILE }
        assertTrue(enabledGroup.allEnabled)

        val disabledGroup = layout.groups(enabledSettings.copy(terminalTools = false))
            .first { group -> group.category == AgentToolCategory.FILE }
        assertTrue(disabledGroup.tools.none { tool -> tool.enabled })
        assertFalse(disabledGroup.allEnabled)

        // 定时任务分组关闭后组内管理工具全部停用
        val scheduledGroup = layout.groups(AiToolCatalogSettings(scheduledTasks = false))
            .first { group -> group.category == AgentToolCategory.SCHEDULED }
        assertTrue(scheduledGroup.tools.none { tool -> tool.enabled })
        assertFalse(scheduledGroup.allEnabled)
    }

    /** 单项禁用只影响目标工具。 */
    @Test
    fun `单项禁用只影响目标工具`() {
        val group = layout.groups(AiToolCatalogSettings(disabledTools = listOf("tap")))
            .first { item -> item.category == AgentToolCategory.GESTURE }
        assertFalse(group.tools.first { tool -> tool.name == "tap" }.enabled)
        assertTrue(group.tools.first { tool -> tool.name == "tap_area" }.enabled)
    }

    /** 执行层接入标记来自执行器集合。 */
    @Test
    fun `执行层接入标记来自执行器集合`() {
        val group = layout.groups(AiToolCatalogSettings())
            .first { item -> item.category == AgentToolCategory.GESTURE }
        assertTrue(group.tools.first { tool -> tool.name == "tap" }.implemented)
        assertFalse(group.tools.first { tool -> tool.name == "tap_area" }.implemented)
    }

    /** 分区工具名按目录声明顺序返回。 */
    @Test
    fun `分区工具名按声明顺序返回`() {
        assertEquals(
            listOf("observe_screen", "ask_explorer", "release_gui"),
            layout.toolNames(AgentToolCategory.SCREEN),
        )
    }
}
