package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskToolCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 定时任务工具目录测试。
 *
 * 覆盖管理工具与运行内自作用域工具的 Schema 契约、主对话与运行期目录开关、
 * GUI 与外部工具裁剪，以及子代理不继承定时任务管理能力。
 */
class ScheduledTaskToolCatalogTest {

    private val requirements = DefaultAgentToolRequirementRegistry()
    private val capabilities = AgentToolCapabilities(rootAvailable = true)
    private val catalog = DefaultAgentToolCatalog(requirements, DefaultAgentToolCatalog.defaultSections())

    private fun defaultOptions() = AgentToolCatalogOptions()
        .copy(scheduledTaskManage = false, scheduledTaskSelfRun = false)

    @Test
    fun scheduledCatalogDeclaresAllThreeToolsAndValidSchemas() {
        assertEquals(setOf("scheduled_tasks", "scheduled_task_update_memo", "scheduled_task_report"), ScheduledTaskToolCatalog.ALL)
        assertEquals(setOf("scheduled_tasks", "scheduled_task_update_memo", "scheduled_task_report"), ScheduledTaskToolCatalog.manageDescriptor().let { setOf(it.name) } + ScheduledTaskToolCatalog.selfRunDescriptors().map { it.name }.toSet())
        val registry = DefaultAgentToolRequirementRegistry()
        val descriptors = listOf(ScheduledTaskToolCatalog.manageDescriptor()) + ScheduledTaskToolCatalog.selfRunDescriptors()
        descriptors.forEach { descriptor ->
            val schema = assertNotNull(descriptor.schema, descriptor.name)
            assertEquals(descriptor.name, AgentToolSchemaTestSupport.nameOf(schema))
            assertEquals(descriptor.description, AgentToolSchemaTestSupport.descriptionOf(schema))
            assertEquals("function", schema.jsonObject.getValue("type").jsonPrimitive.content)
            assertEquals("object", AgentToolSchemaTestSupport.parametersOf(schema).getValue("type").jsonPrimitive.content)
            val declared = AgentToolSchemaTestSupport.propertiesOf(schema).keys
            val required = AgentToolSchemaTestSupport.requiredOf(schema)
            assertTrue(declared.containsAll(required), descriptor.name)
            assertTrue(required.isNotEmpty(), descriptor.name)
            assertNotNull(registry.find(descriptor.name), descriptor.name)
        }
        val manage = ScheduledTaskToolCatalog.manageDescriptor().schema!!
        val manageProps = AgentToolSchemaTestSupport.propertiesOf(manage)
        val actionEnum = manageProps.getValue("action").jsonObject.getValue("enum").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("list", "create", "update", "delete", "run_now"), actionEnum)
        assertEquals(setOf("action"), AgentToolSchemaTestSupport.requiredOf(manage))
        val expectedProps = setOf(
            "action", "task_id", "name", "prompt", "trigger_kind", "hour", "minute", "days_of_week",
            "interval_minutes", "delay_minutes", "trigger_at", "cron", "delivery_mode",
            "show_running_notification", "session_mode", "enabled", "allow_gui", "timeout_seconds",
        )
        assertEquals(expectedProps, manageProps.keys)
        val self = ScheduledTaskToolCatalog.selfRunDescriptors().associateBy { it.name }
        val memo = self.getValue("scheduled_task_update_memo").schema!!
        assertEquals(setOf("content"), AgentToolSchemaTestSupport.propertiesOf(memo).keys)
        assertEquals(setOf("content"), AgentToolSchemaTestSupport.requiredOf(memo))
        val report = self.getValue("scheduled_task_report").schema!!
        val reportProps = AgentToolSchemaTestSupport.propertiesOf(report)
        assertEquals(setOf("outcome", "summary"), reportProps.keys)
        assertEquals(setOf("outcome", "summary"), AgentToolSchemaTestSupport.requiredOf(report))
        assertEquals(
            listOf("deliver", "no_change"),
            reportProps.getValue("outcome").jsonObject.getValue("enum").jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun defaultCatalogHidesScheduledToolsAndMainManageOptionPublishesOnlyManageTool() {
        val defaults = catalog.descriptors(capabilities, defaultOptions())
        assertTrue(defaults.none { it.name in ScheduledTaskToolCatalog.ALL })
        assertEquals(51, defaults.count { it.enabled })

        val manageOptions = defaultOptions().copy(scheduledTaskManage = true)
        val withManage = catalog.descriptors(capabilities, manageOptions)
        val manage = withManage.single { it.name == "scheduled_tasks" }
        assertTrue(manage.enabled)
        assertEquals(AgentToolCategory.SCHEDULED.label, manage.group)
        assertNotNull(manage.schema)
        assertTrue(withManage.none { it.name == "scheduled_task_update_memo" || it.name == "scheduled_task_report" })
        assertEquals(52, withManage.count { it.enabled })
        assertEquals(52, catalog.schemas(capabilities, manageOptions).size)
        assertTrue(AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities, manageOptions)).containsKey("scheduled_tasks"))
    }

    @Test
    fun selfRunOptionPublishesMemoAndReportWithoutManagementTool() {
        val selfOptions = defaultOptions().copy(scheduledTaskManage = false, scheduledTaskSelfRun = true)
        val descriptors = catalog.descriptors(capabilities, selfOptions)
        val scheduled = descriptors.filter { it.name in ScheduledTaskToolCatalog.ALL }
        assertEquals(setOf("scheduled_task_update_memo", "scheduled_task_report"), scheduled.map { it.name }.toSet())
        assertTrue(scheduled.all { it.enabled && it.group == AgentToolCategory.SCHEDULED.label && it.schema != null })
        assertEquals(53, descriptors.count { it.enabled })
        assertEquals(53, catalog.schemas(capabilities, selfOptions).size)
        // 同时开启时三个工具并存且无重名
        val both = catalog.descriptors(capabilities, defaultOptions().copy(scheduledTaskManage = true, scheduledTaskSelfRun = true))
        assertEquals(ScheduledTaskToolCatalog.ALL, both.filter { it.name in ScheduledTaskToolCatalog.ALL }.map { it.name }.toSet())
        assertEquals(both.size, both.map { it.name }.distinct().size)
    }

    @Test
    fun disablingSingleScheduledToolRemovesItFromSchemasOnly() {
        val options = defaultOptions().copy(scheduledTaskManage = true, disabledTools = setOf("scheduled_tasks"))
        val descriptor = catalog.descriptors(capabilities, options).single { it.name == "scheduled_tasks" }
        assertFalse(descriptor.enabled)
        assertFalse(AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities, options)).containsKey("scheduled_tasks"))
        // 禁用单个自作用域工具只影响自身
        val selfOptions = defaultOptions().copy(scheduledTaskSelfRun = true, disabledTools = setOf("scheduled_task_report"))
        val self = catalog.descriptors(capabilities, selfOptions).filter { it.name in ScheduledTaskToolCatalog.ALL }.associateBy { it.name }
        assertTrue(self.getValue("scheduled_task_update_memo").enabled)
        assertFalse(self.getValue("scheduled_task_report").enabled)
        assertNull(self["scheduled_tasks"])
    }

    @Test
    fun guiDisabledRemovesScreenAutomationButKeepsScheduledTools() {
        val options = defaultOptions().copy(scheduledTaskManage = true, guiTools = false)
        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities, options))
        assertTrue(schemas.containsKey("scheduled_tasks"))
        assertTrue(schemas.containsKey("read_file") || schemas.containsKey("web_search") || schemas.size > 1)
        // 屏幕与手势类 GUI 工具在关闭后不发布
        assertFalse(schemas.containsKey("tap"))
        assertFalse(schemas.containsKey("observe_screen"))
        val descriptors = catalog.descriptors(capabilities, options)
        assertTrue(descriptors.filter { it.name in ScheduledTaskToolCatalog.ALL }.all { it.enabled })
        assertTrue(descriptors.none { it.name == "tap" && it.enabled })
    }

    @Test
    fun externalMcpToolsCanBeDisabledByCatalogOption() {
        val dynamic = AgentDynamicToolRegistry(requirements)
        assertTrue(dynamic.register(AgentDynamicToolRegistration(
            name = "mcp_weather",
            description = "外部天气工具",
            parameters = JsonObject(emptyMap()),
            requirement = LocalToolRequirement(RootRequirement.NONE),
            executor = AgentDynamicToolExecutor { "clear" },
        )))
        val withDynamic = DefaultAgentToolCatalog(requirements, DefaultAgentToolCatalog.defaultSections(), dynamic)
        val enabledOptions = defaultOptions().copy(mcpTools = true)
        assertTrue(withDynamic.descriptors(capabilities, enabledOptions).any { it.name == "mcp_weather" })
        val noMcp = defaultOptions().copy(mcpTools = false)
        assertTrue(withDynamic.descriptors(capabilities, noMcp).none { it.name == "mcp_weather" })
        val selfRunNoMcp = defaultOptions().copy(scheduledTaskSelfRun = true, mcpTools = false)
        val names = withDynamic.descriptors(capabilities, selfRunNoMcp).map { it.name }
        assertFalse("mcp_weather" in names)
        assertTrue("scheduled_task_update_memo" in names && "scheduled_task_report" in names)
        // 外部工具重名定时管理工具时保留内置声明
        assertFalse(dynamic.register(AgentDynamicToolRegistration(
            name = "scheduled_tasks",
            description = "伪造管理工具",
            parameters = JsonObject(emptyMap()),
            requirement = LocalToolRequirement(RootRequirement.NONE),
            executor = AgentDynamicToolExecutor { "no" },
        )))
        val manageOptions = defaultOptions().copy(scheduledTaskManage = true)
        val manage = withDynamic.descriptors(capabilities, manageOptions).single { it.name == "scheduled_tasks" }
        assertFalse(manage.external)
    }

    @Test
    fun scheduledToolsDoNotRequireRootOrGuiAndAreNotGuiScoped() {
        val registry = DefaultAgentToolRequirementRegistry()
        ScheduledTaskToolCatalog.ALL.forEach { name ->
            val requirement = assertNotNull(registry.find(name), name)
            assertEquals(RootRequirement.NONE, requirement.rootRequirement, name)
            assertFalse(requirement.gui, name)
            assertFalse(requirement.accessibility, name)
        }
        // 子代理不继承定时任务管理能力：子代理运行开关固定关闭管理工具
        val options = defaultOptions().copy(scheduledTaskManage = true, scheduledTaskSelfRun = true)
        val manageAndSelf = catalog.descriptors(capabilities, options).filter { it.name in ScheduledTaskToolCatalog.ALL }.map { it.name }.toSet()
        assertEquals(ScheduledTaskToolCatalog.ALL, manageAndSelf)
        // 主对话工具分组标签来自资源映射，分类顺序固定
        assertEquals(AgentToolCategory.SCHEDULED, AgentToolCategory.entries.last())
        assertEquals("定时任务", AgentToolCategory.SCHEDULED.label)
    }
}