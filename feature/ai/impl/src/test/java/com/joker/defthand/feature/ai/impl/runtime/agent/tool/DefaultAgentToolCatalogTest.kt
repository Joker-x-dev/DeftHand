package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 工具目录组装器测试。
 *
 * 覆盖禁用过滤、分组开关、能力不足时的剔除与降级、敏感标记与 Schema 结构。
 * 目录是模型侧唯一的工具入口，过滤条件失效会让不可执行的工具被发布或在执行前才失败。
 *
 * @author Joker.X
 */
class DefaultAgentToolCatalogTest {

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 默认分区的目录组装器。 */
    private val catalog = DefaultAgentToolCatalog(registry, DefaultAgentToolCatalog.defaultSections())

    /** 具备 Root 与无障碍能力。 */
    private val fullCapabilities = AgentToolCapabilities(rootAvailable = true)

    /** 默认条件发布基础目录工具。 */
    @Test
    fun `默认条件发布基础目录工具`() {
        val schemas = catalog.schemas(fullCapabilities)
        assertEquals(BASE_PUBLISHED_TOOLS, AgentToolSchemaTestSupport.byName(schemas).keys)
    }

    /** 全部分组开启时发布全部工具且无重名。 */
    @Test
    fun `全部分组开启发布全部工具`() {
        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(fullCapabilities, ALL_OPTIONS))
        assertEquals(ALL_PUBLISHED_TOOLS, schemas.keys)
        assertEquals(ALL_PUBLISHED_TOOLS.size, schemas.keys.size)
        assertEquals(84, schemas.size)
    }

    /** 默认条件与全条件发布的工具数量固定且无重名。 */
    @Test
    fun `发布数量与唯一性固定`() {
        assertEquals(50, catalog.schemas(fullCapabilities).size)

        val descriptors = catalog.descriptors(fullCapabilities, ALL_OPTIONS)
        assertEquals(86, descriptors.size)
        assertEquals(descriptors.size, descriptors.map { it.name }.distinct().size)
    }

    /** 每条 Schema 都是合法的 function 形态。 */
    @Test
    fun `Schema 为 function 形态`() {
        catalog.schemas(fullCapabilities).forEach { element ->
            val schema = element.jsonObject
            assertEquals("function", schema.getValue("type").jsonPrimitive.content)
            val function = AgentToolSchemaTestSupport.functionOf(schema)
            assertTrue(AgentToolSchemaTestSupport.nameOf(schema).isNotBlank(), "工具名不能为空")
            assertTrue(AgentToolSchemaTestSupport.descriptionOf(schema).isNotBlank(), "工具说明不能为空")
            assertEquals("object", AgentToolSchemaTestSupport.parametersOf(schema).getValue("type").jsonPrimitive.content)
            assertTrue(function.containsKey("parameters"), "缺少参数声明")
            val required = AgentToolSchemaTestSupport.requiredOf(schema)
            val declared = AgentToolSchemaTestSupport.propertiesOf(schema).keys
            assertTrue(declared.containsAll(required), "必填参数必须出现在参数声明中")
        }
    }

    /** 用户禁用的工具不进入 Schema，但保留在条目列表中。 */
    @Test
    fun `禁用工具被过滤`() {
        val options = AgentToolCatalogOptions(disabledTools = setOf("tap", "device_status"))
        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(fullCapabilities, options))
        assertFalse(schemas.containsKey("tap"))
        assertFalse(schemas.containsKey("device_status"))
        assertTrue(schemas.containsKey("tap_area"))

        val descriptors = catalog.descriptors(fullCapabilities, options).associateBy { it.name }
        assertEquals(false, assertNotNull(descriptors["tap"]).enabled)
        assertEquals(true, assertNotNull(descriptors["tap_area"]).enabled)
    }

    /** 分组开关关闭时不发布该组工具。 */
    @Test
    fun `设备分组关闭时不发布`() {
        val options = AgentToolCatalogOptions(deviceDirectTools = false)
        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(fullCapabilities, options))
        DEVICE_TOOLS.forEach { name -> assertFalse(schemas.containsKey(name), "分组关闭仍发布：" + name) }
        assertEquals(BASE_PUBLISHED_TOOLS - DEVICE_TOOLS, schemas.keys)
    }

    /** 无障碍不可用时剔除依赖无障碍的工具。 */
    @Test
    fun `无障碍不可用时剔除依赖工具`() {
        val capabilities = AgentToolCapabilities(
            rootAvailable = true,
            accessibilityAvailable = false,
            accessibilityRecoveryAvailable = false,
        )
        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities))
        GESTURE_TOOLS.forEach { name -> assertFalse(schemas.containsKey(name), "无障碍不可用仍发布：" + name) }
        assertFalse(schemas.containsKey("type_text"))
        assertTrue(schemas.containsKey("device_status"))
    }

    /** Root 不足时剔除必需特权工具，保留可降级工具。 */
    @Test
    fun `缺少 Root 时剔除必需工具`() {
        val section = FakeToolCatalogSection(
            listOf(
                fakeDescriptor("set_brightness"),
                fakeDescriptor("set_volume"),
            ),
        )
        val fakeCatalog = DefaultAgentToolCatalog(registry, listOf(section))

        val privileged = AgentToolSchemaTestSupport.byName(
            fakeCatalog.schemas(AgentToolCapabilities(rootAvailable = true)),
        )
        assertEquals(setOf("set_brightness", "set_volume"), privileged.keys)

        val unprivileged = AgentToolSchemaTestSupport.byName(
            fakeCatalog.schemas(AgentToolCapabilities(rootAvailable = false)),
        )
        assertEquals(setOf("set_volume"), unprivileged.keys)

        val descriptors = fakeCatalog.descriptors(AgentToolCapabilities(rootAvailable = false))
            .associateBy { it.name }
        assertEquals(false, assertNotNull(descriptors["set_brightness"]).enabled)
        assertEquals(true, assertNotNull(descriptors["set_volume"]).enabled)
    }

    /** 粘贴依赖可读取的剪贴板与无障碍输入目标。 */
    @Test
    fun `Root 身份不改变无障碍按键集合`() {
        val options = AgentToolCatalogOptions()
        val privileged = AgentToolSchemaTestSupport.byName(catalog.schemas(fullCapabilities, options))
        val unprivileged = AgentToolSchemaTestSupport.byName(
            catalog.schemas(AgentToolCapabilities(rootAvailable = false), options),
        )

        val privilegedEnum = AgentToolSchemaTestSupport.enumOf(
            assertNotNull(privileged["press_key"]),
            "button",
        )
        val unprivilegedEnum = AgentToolSchemaTestSupport.enumOf(
            assertNotNull(unprivileged["press_key"]),
            "button",
        )
        assertTrue(privilegedEnum.contains("PASTE"))
        assertEquals(privilegedEnum, unprivilegedEnum)
    }

    /** 未在注册表登记的工具不发布。 */
    @Test
    fun `未登记工具不发布`() {
        val fakeCatalog = DefaultAgentToolCatalog(
            registry,
            listOf(FakeToolCatalogSection(listOf(fakeDescriptor("not_registered_tool")))),
        )
        assertTrue(fakeCatalog.schemas(fullCapabilities).isEmpty())
        assertTrue(fakeCatalog.descriptors(fullCapabilities).isEmpty())
    }

    /** 敏感工具按策略打标。 */
    @Test
    fun `敏感工具标记`() {
        val fakeCatalog = DefaultAgentToolCatalog(
            registry,
            listOf(
                FakeToolCatalogSection(
                    listOf(fakeDescriptor("wifi_credentials"), fakeDescriptor("device_status")),
                ),
            ),
        )
        val descriptors = fakeCatalog.descriptors(AgentToolCapabilities(rootAvailable = true))
            .associateBy { it.name }
        assertEquals(true, assertNotNull(descriptors["wifi_credentials"]).sensitive)
        assertEquals(false, assertNotNull(descriptors["device_status"]).sensitive)
        assertNotNull(assertNotNull(descriptors["wifi_credentials"]).schema)
    }

    /** 条目携带注册表声明的权限等级。 */
    @Test
    fun `条目携带权限声明`() {
        val descriptors = catalog.descriptors(fullCapabilities).associateBy { it.name }
        val tap = assertNotNull(descriptors["tap"])
        assertEquals(registry.find("tap"), tap.requirement)
        assertEquals(RootRequirement.NONE, tap.requirement.rootRequirement)
        assertTrue(tap.requirement.accessibility)
        assertNull(descriptors["not_registered_tool"])
    }

    /** 系统控制与状态工具携带注册表权限等级、必填参数与敏感标记。 */
    @Test
    fun `系统控制工具权限与敏感标记`() {
        val descriptors = catalog.descriptors(fullCapabilities, ALL_OPTIONS).associateBy { it.name }
        SYSTEM_CONTROL_ROOT_REQUIREMENT.forEach { (name, root) ->
            val descriptor = assertNotNull(descriptors[name], "缺少工具：" + name)
            assertEquals(root, descriptor.requirement.rootRequirement, name)
            assertEquals(
                SYSTEM_CONTROL_REQUIRED.getValue(name),
                AgentToolSchemaTestSupport.requiredOf(assertNotNull(descriptor.schema)),
                name,
            )
            assertEquals(name in SENSITIVE_SYSTEM_CONTROL_TOOLS, descriptor.sensitive, name)
        }
    }

    /** 未连接高级服务时保留普通工具与已获系统访问权的工具。 */
    @Test
    fun `无高级服务时系统控制工具分级剔除`() {
        val unprivileged = AgentToolSchemaTestSupport.byName(
            catalog.schemas(AgentToolCapabilities(rootAvailable = false), ALL_OPTIONS),
        )
        val ordinary = setOf("set_alarm", "set_timer", "list_alarms", "list_active_timers", "set_volume",
            "get_current_context", "set_sound_mode", "read_image", "get_setting", "get_current_location", "get_device_environment",
            "recent_app_activity", "app_usage_summary")
        assertEquals(ordinary.intersect(SYSTEM_CONTROL_ROOT_REQUIREMENT.keys),
            unprivileged.keys.intersect(SYSTEM_CONTROL_ROOT_REQUIREMENT.keys))
    }

    /** 构造测试用工具条目。 */
    private fun fakeDescriptor(name: String): AgentToolDescriptor =
        agentToolDescriptor(name = name, description = "测试工具说明")

    /** 声明固定条目的分区替身。 */
    private class FakeToolCatalogSection(
        private val declared: List<AgentToolDescriptor>,
    ) : AgentToolCatalogSection {

        /** 分区类别。 */
        override val category: AgentToolCategory = AgentToolCategory.DEVICE_SENSITIVE_ACTION

        /** 返回固定条目。 */
        override fun descriptors(
            options: AgentToolCatalogOptions,
            capabilities: AgentToolCapabilities,
        ): List<AgentToolDescriptor> = declared
    }

    /** 测试常量。 */
    private companion object {

        /** 屏幕观察工具，始终发布。 */
        val SCREEN_TOOLS = setOf("observe_screen", "ask_explorer", "release_gui")

        /** 手势工具。 */
        val GESTURE_TOOLS = setOf(
            "tap",
            "tap_area",
            "tap_element",
            "click_sequence",
            "long_press",
            "long_press_element",
            "swipe",
            "scroll",
            "scroll_element",
        )

        /** 设备直接控制工具。 */
        val DEVICE_TOOLS = setOf(
            "get_flashlight",
            "set_flashlight",
            "get_sound_state",
            "device_status",
            "network_info",
            "inspect_app",
            "media_control",
            "top_memory_apps",
            "top_storage_apps",
            "get_device_state",
            "get_display_state",
            "set_brightness",
            "set_screen_timeout",
            "get_hotspot",
            "set_alarm",
            "set_timer",
            "set_volume",
        )

        /** 设备敏感读取工具。 */
        val SENSITIVE_READ_TOOLS = setOf(
            "wifi_credentials",
            "list_alarms",
            "list_active_timers",
            "read_sms_code",
            "get_setting",
            "recent_app_activity",
            "app_usage_summary",
            "get_current_location",
            "get_device_environment",
            "get_health_summary",
            "get_logcat",
        )

        /** 设备敏感操作工具。 */
        val SENSITIVE_ACTION_TOOLS = setOf(
            "set_sound_mode",
            "set_do_not_disturb",
            "set_hotspot",
            "set_setting",
            "set_device_state",
            "app_state_control",
        )

        /** 文本与系统工具。 */
        val TEXT_TOOLS = setOf(
            "type_text",
            "set_clipboard",
            "get_clipboard",
            "press_key",
            "wait",
            "wait_for_text",
            "wait_for_package",
            "open_system_panel",
        )

        /** 网页工具。 */
        val WEB_TOOLS = setOf("web_search", "fetch_url")

        /** 浏览器工具。 */
        val BROWSER_TOOLS = setOf("browser_use")

        /** 文件工具。 */
        val FILE_TOOLS = setOf(
            "read_image",
            "read_file",
            "write_file",
            "edit_file",
            "stat_file",
            "list_directory",
            "glob_files",
            "grep_files",
        )

        /** 手机专属工具。 */
        val PHONE_TOOLS = setOf(
            "get_current_context",
            "search_apps",
            "launch_app",
            "present_to_user",
            "open_uri",
        )

        /** 记忆工具。 */
        val MEMORY_TOOLS = setOf("memory_get", "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget")

        /** 依赖 GitHub 通道的技能工具。 */
        val GITHUB_SKILL_TOOLS = setOf(
            "skills_list_curated",
            "skills_inspect_github",
            "skills_install_from_github",
        )

        /** 基础技能工具。 */
        val BASE_SKILL_TOOLS = setOf("skills_list", "skills_read", "skills_read_resource")

        /** 子智能体工具。 */
        val SUBAGENT_TOOLS = setOf("subagent")

        /** 录制与规则管理工具。 */
        val AUTOMATION_TOOLS = setOf("manage_automation")

        /** 通知工具。 */
        val NOTIFICATION_TOOLS = setOf("recent_notifications", "search_notification_history")

        /** 默认条件发布的工具并集。 */
        val BASE_PUBLISHED_TOOLS =
            SCREEN_TOOLS + GESTURE_TOOLS + TEXT_TOOLS + DEVICE_TOOLS + WEB_TOOLS + BROWSER_TOOLS +
                PHONE_TOOLS + BASE_SKILL_TOOLS + SUBAGENT_TOOLS + AUTOMATION_TOOLS

        /** 全部分组开启后发布的工具并集。 */
        val ALL_PUBLISHED_TOOLS =
            BASE_PUBLISHED_TOOLS + FILE_TOOLS + MEMORY_TOOLS + GITHUB_SKILL_TOOLS + NOTIFICATION_TOOLS +
                SENSITIVE_READ_TOOLS + SENSITIVE_ACTION_TOOLS - setOf("set_hotspot", "get_health_summary")

        /** 系统控制与状态工具的 Root 等级。 */
        val SYSTEM_CONTROL_ROOT_REQUIREMENT = mapOf(
            "get_device_state" to RootRequirement.NONE,
            "get_display_state" to RootRequirement.NONE,
            "set_brightness" to RootRequirement.NONE,
            "set_screen_timeout" to RootRequirement.NONE,
            "get_hotspot" to RootRequirement.NONE,
            "set_hotspot" to RootRequirement.NONE,
            "set_do_not_disturb" to RootRequirement.NONE,
            "wifi_credentials" to RootRequirement.REQUIRED,
            "set_alarm" to RootRequirement.NONE,
            "set_timer" to RootRequirement.NONE,
            "list_alarms" to RootRequirement.NONE,
            "list_active_timers" to RootRequirement.NONE,
            "read_sms_code" to RootRequirement.REQUIRED,
            "top_memory_apps" to RootRequirement.NONE,
            "top_storage_apps" to RootRequirement.NONE,
            "get_current_context" to RootRequirement.NONE,
            "set_sound_mode" to RootRequirement.NONE,
            "set_volume" to RootRequirement.NONE,
            "read_image" to RootRequirement.NONE,
            "get_setting" to RootRequirement.NONE,
            "set_setting" to RootRequirement.NONE,
            "set_device_state" to RootRequirement.NONE,
            "app_state_control" to RootRequirement.NONE,
            "get_logcat" to RootRequirement.NONE,
            "get_health_summary" to RootRequirement.NONE,
            "recent_app_activity" to RootRequirement.NONE,
            "app_usage_summary" to RootRequirement.NONE,
            "get_current_location" to RootRequirement.NONE,
            "get_device_environment" to RootRequirement.NONE,
        )

        /** 系统控制与状态工具的必填参数集合。 */
        val SYSTEM_CONTROL_REQUIRED = mapOf(
            "get_device_state" to setOf("target"),
            "get_display_state" to emptySet(),
            "set_brightness" to setOf("percent"),
            "set_screen_timeout" to setOf("seconds"),
            "get_hotspot" to emptySet(),
            "set_hotspot" to setOf("enabled"),
            "set_do_not_disturb" to setOf("mode"),
            "wifi_credentials" to emptySet(),
            "set_alarm" to setOf("hour", "minute"),
            "set_timer" to setOf("duration_seconds"),
            "list_alarms" to emptySet(),
            "list_active_timers" to emptySet(),
            "read_sms_code" to emptySet(),
            "top_memory_apps" to emptySet(),
            "top_storage_apps" to emptySet(),
            "get_current_context" to emptySet(),
            "set_sound_mode" to setOf("mode"),
            "set_volume" to setOf("stream", "percent"),
            "read_image" to setOf("path"),
            "get_setting" to setOf("namespace", "key"),
            "set_setting" to setOf("namespace", "key", "value"),
            "set_device_state" to setOf("target", "enabled"),
            "app_state_control" to setOf("package_name", "action"),
            "get_logcat" to emptySet(),
            "get_health_summary" to emptySet(),
            "recent_app_activity" to emptySet(),
            "app_usage_summary" to emptySet(),
            "get_current_location" to emptySet(),
            "get_device_environment" to emptySet(),
        )

        /** 需要敏感标记的系统控制与状态工具。 */
        val SENSITIVE_SYSTEM_CONTROL_TOOLS = setOf(
            "wifi_credentials",
            "list_alarms",
            "list_active_timers",
            "read_sms_code",
            "read_image",
            "get_setting",
            "set_setting",
            "get_logcat",
            "get_health_summary",
            "recent_app_activity",
            "app_usage_summary",
            "get_current_location",
            "get_device_environment",
        )

        /** 全部分组开启的目录开关。 */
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
        )
    }
}
