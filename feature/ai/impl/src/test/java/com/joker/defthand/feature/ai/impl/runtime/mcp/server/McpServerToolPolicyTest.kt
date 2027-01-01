package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 本地 MCP 服务工具开放策略测试。
 *
 * 验证八类能力分级的默认开关与敏感确认语义、DeftHand 实际接入执行层的工具全部归类或明确排除、
 * 未归类工具与外部动态工具从不发布、开放范围受设备能力与工具目录开关共同约束，以及 Root 关闭时
 * 依赖 Root 的工具不可见。
 *
 * @author Joker.X
 */
class McpServerToolPolicyTest {

    /** Shell 和 Root 对外授权独立，未知身份及未连接状态不能被配置放行。 */
    @Test
    fun externalAccessCannotUpgradeIdentity() {
        val shell = AgentToolCapabilities(rootAvailable = false, shellAvailable = true)
        val root = AgentToolCapabilities(rootAvailable = true)
        val legacy = McpServerHostSettings(allowRoot = true)
        val shellOnly = McpServerHostSettings(allowShell = true)
        assertFalse(legacy.restrict(shell).privilegeAvailable)
        assertFalse(legacy.allows(PrivilegeSource.SHELL))
        assertTrue(legacy.restrict(root).rootAvailable)
        assertTrue(shellOnly.restrict(shell).shellAvailable)
        assertFalse(shellOnly.restrict(root).privilegeAvailable)
        assertFalse(shellOnly.allows(PrivilegeSource.ROOT))
        assertFalse(shellOnly.allows(PrivilegeSource.OTHER))
        assertFalse(legacy.allows(PrivilegeSource.SYSTEM))
        assertFalse(legacy.restrict(AgentToolCapabilities(rootAvailable = false)).privilegeAvailable)
        assertFalse(McpServerHostSettings().allows(PrivilegeSource.SHELL))
    }

    /** 需求注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 使用默认分区的工具目录。 */
    private val catalog = DefaultAgentToolCatalog(
        registry = registry,
        sections = DefaultAgentToolCatalog.defaultSections(),
    )

    /** 全部工具分组开关打开且具备 Root 的设备能力快照。 */
    private val fullCapabilities = AgentToolCapabilities(rootAvailable = true, accessibilityAvailable = true, visionAvailable = true)

    /** 打开全部工具分组的目录开关。 */
    private val allOptions = AgentToolCatalogOptions(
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
        subagentTools = true,
    )

    /** DeftHand 执行层已接入的真实内置工具名。 */
    private val executedToolNames = setOf(
        "app_state_control", "app_usage_summary", "ask_explorer", "browser_use", "click_sequence",
        "device_status", "edit_file", "fetch_url", "get_clipboard", "get_current_context",
        "get_current_location", "get_device_environment", "get_device_state", "get_display_state",
        "get_flashlight", "get_health_summary", "get_hotspot", "get_logcat", "get_setting",
        "get_sound_state", "glob_files", "grep_files", "inspect_app", "launch_app",
        "list_active_timers", "list_alarms", "list_directory", "long_press", "long_press_element",
        "manage_automation", "media_control", "memory_get", "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget", "network_info",
        "observe_screen", "open_system_panel", "open_uri", "present_to_user", "press_key",
        "read_file", "read_image", "read_sms_code", "recent_app_activity", "recent_notifications",
        "release_gui", "scroll", "scroll_element", "search_apps", "search_notification_history",
        "set_alarm", "set_brightness", "set_clipboard", "set_device_state", "set_do_not_disturb",
        "set_flashlight", "set_hotspot", "set_screen_timeout", "set_setting", "set_sound_mode",
        "set_timer", "set_volume", "skills_inspect_github", "skills_install_from_github",
        "skills_list", "skills_list_curated", "skills_read", "skills_read_resource", "stat_file",
        "swipe", "tap", "tap_area", "tap_element", "top_memory_apps", "top_storage_apps",
        "type_text", "wait", "wait_for_package", "wait_for_text", "web_search",
        "wifi_credentials", "write_file",
    )

    /** 八类能力分级具备唯一的持久化取值与固定的默认开关、确认语义。 */
    @Test
    fun `eight tiers keep default switches and confirmation semantics`() {
        assertEquals(8, McpExposureTier.entries.size)
        assertEquals(8, McpExposureTier.entries.map { it.wireValue }.distinct().size)
        assertEquals(8, McpExposureTier.entries.mapNotNull { McpExposureTier.fromWireValue(it.wireValue) }.distinct().size)
        assertNull(McpExposureTier.fromWireValue("unknown"))
        assertEquals(setOf(McpExposureTier.BASIC, McpExposureTier.DEVICE_CONTROL), McpExposureTier.defaults)
        assertEquals(
            setOf(McpExposureTier.PERSONAL, McpExposureTier.CREDENTIALS, McpExposureTier.SYSTEM_MODIFY),
            McpExposureTier.entries.filter { it.requiresConfirmation }.toSet(),
        )
        assertTrue(McpExposureTier.entries.filter { it.defaultEnabled }.none { it.requiresConfirmation })
    }

    /** 已接入执行层的每个内置工具必须归类到唯一分级或被明确排除，两者不重叠。 */
    @Test
    fun `every executed tool is classified or explicitly excluded`() {
        val classified = McpServerToolPolicy.classifiedToolNames
        val excluded = McpServerToolPolicy.excludedToolNames
        val unhandled = executedToolNames.filterNot { it in classified || it in excluded }
        assertEquals(emptyList(), unhandled)
        assertTrue(classified.intersect(excluded).isEmpty())
        assertEquals(85, executedToolNames.size)
        // 每个已归类工具必须对应真实工具目录条目，避免映射到不存在的工具名
        val catalogNames = catalog.descriptors(fullCapabilities, allOptions).map { it.name }.toSet()
        assertEquals(classified, classified.intersect(catalogNames))
    }

    /** 默认只开放基础信息与设备控制，屏幕、个人数据、终端等高级能力保持关闭。 */
    @Test
    fun `default tiers expose only basic and device control tools`() {
        val descriptors = catalog.descriptors(fullCapabilities, allOptions)
        val exposed = McpServerToolPolicy.exposedDescriptors(descriptors, McpExposureTier.defaults)
        val names = exposed.map { it.name }.toSet()
        assertTrue("device_status" in names)
        assertTrue("launch_app" in names)
        assertTrue("set_alarm" in names)
        assertTrue("get_current_context" in names)
        assertFalse("observe_screen" in names)
        assertFalse("get_clipboard" in names)
        assertFalse("read_sms_code" in names)
        assertFalse("write_file" in names)
        assertFalse("web_search" in names)
        assertFalse("tap" in names)
        assertTrue(exposed.all { McpServerToolPolicy.tierOf(it.name) in McpExposureTier.defaults })
    }

    /** 全部八类开放时，记忆、技能、自动化任务与子代理工具仍不发布。 */
    @Test
    fun `unclassified and excluded tools are never exposed`() {
        val descriptors = catalog.descriptors(fullCapabilities, allOptions)
        val exposed = McpServerToolPolicy.exposedDescriptors(descriptors, McpExposureTier.entries.toSet())
        val names = exposed.map { it.name }.toSet()
        assertTrue(names.any { McpServerToolPolicy.tierOf(it) == McpExposureTier.TERMINAL })
        assertTrue(names.any { McpServerToolPolicy.tierOf(it) == McpExposureTier.CREDENTIALS })
        assertTrue(names.any { McpServerToolPolicy.tierOf(it) == McpExposureTier.PERSONAL })
        assertTrue(names.any { McpServerToolPolicy.tierOf(it) == McpExposureTier.SYSTEM_MODIFY })
        assertTrue(names.any { McpServerToolPolicy.tierOf(it) == McpExposureTier.WEB })
        McpServerToolPolicy.excludedToolNames.forEach { excluded -> assertFalse(excluded in names) }
        listOf(
            "memory_get", "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget", "skills_list", "skills_read", "manage_automation",
            "subagent", "generate_image", "scheduled_tasks", "scheduled_task_update_memo", "scheduled_task_report",
            "subagent_run", "subagent_profile",
        ).forEach {
            assertFalse(it in names, "不应发布未归类或排除的工具：$it")
        }
        assertNull(McpServerToolPolicy.tierOf("mcp_weather"))
        assertNull(McpServerToolPolicy.tierOf("unknown_tool"))
        val external = descriptors.first().copy(name = "mcp_weather", external = true)
        assertFalse(McpServerToolPolicy.isExposed(external.name, McpExposureTier.entries.toSet()))
    }

    /** 用户关闭的工具分组或单工具禁用集合与设备能力缺失会同步缩小对外工具清单。 */
    @Test
    fun `tool catalog switches and capabilities narrow exposure`() {
        val defaults = AgentToolCatalogOptions()
        val defaultDescriptors = catalog.descriptors(fullCapabilities, defaults)
        val allExposed = McpServerToolPolicy.exposedDescriptors(
            catalog.descriptors(fullCapabilities, allOptions),
            McpExposureTier.entries.toSet(),
        ).map { it.name }.toSet()
        assertTrue("write_file" in allExposed)
        val defaultEnabled = McpServerToolPolicy.exposedDescriptors(defaultDescriptors, McpExposureTier.entries.toSet()).map { it.name }.toSet()
        // 默认工具开关关闭终端与敏感读写分组，对应分级的工具不会出现
        assertFalse("write_file" in defaultEnabled)
        assertFalse("read_file" in defaultEnabled)
        assertFalse("wifi_credentials" in defaultEnabled)
        // 剪贴板工具属于目录常驻文本工具，但位于个人数据分级，默认分级下不对外
        assertTrue("get_clipboard" in defaultEnabled)
        val defaultTierExposed = McpServerToolPolicy.exposedDescriptors(defaultDescriptors, McpExposureTier.defaults).map { it.name }.toSet()
        assertFalse("get_clipboard" in defaultTierExposed)
        assertFalse("set_setting" in defaultEnabled)
        assertTrue("device_status" in defaultEnabled)
        // 单工具禁用后即使目录开关打开也不发布
        val disabled = catalog.descriptors(fullCapabilities, allOptions.copy(disabledTools = setOf("device_status", "write_file")))
        val names = McpServerToolPolicy.exposedDescriptors(disabled, McpExposureTier.entries.toSet()).map { it.name }.toSet()
        assertFalse("device_status" in names)
        assertFalse("write_file" in names)
        // 无障碍断开不隐藏列表中的屏幕工具，由执行层复核并返回原因码
        val noAccessibility = catalog.descriptors(fullCapabilities.copy(accessibilityAvailable = false), allOptions)
        val accessibilityTier = McpExposureTier.SCREEN
        val listed = McpServerToolPolicy.exposedDescriptors(noAccessibility, setOf(accessibilityTier))
        assertFalse(listed.any { it.name == "tap" })
        val listingCapabilities = fullCapabilities.copy(accessibilityAvailable = true)
        assertTrue(
            McpServerToolPolicy.exposedDescriptors(catalog.descriptors(listingCapabilities, allOptions), setOf(accessibilityTier))
                .any { it.name == "tap" },
        )
    }

    /** Root 不可用或未开启时，依赖 Root 的工具不进入对外清单。 */
    @Test
    fun `root dependent tools are hidden without root capability`() {
        val withRoot = catalog.descriptors(fullCapabilities, allOptions)
        val exposedWithRoot = McpServerToolPolicy.exposedDescriptors(withRoot, McpExposureTier.entries.toSet()).map { it.name }.toSet()
        assertTrue("get_device_state" in exposedWithRoot)
        assertTrue("read_sms_code" in exposedWithRoot)
        assertTrue("wifi_credentials" in exposedWithRoot)
        val noRoot = catalog.descriptors(fullCapabilities.copy(rootAvailable = false), allOptions)
        val exposedWithoutRoot = McpServerToolPolicy.exposedDescriptors(noRoot, McpExposureTier.entries.toSet()).map { it.name }.toSet()
        assertFalse("get_device_state" in exposedWithoutRoot)
        assertFalse("read_sms_code" in exposedWithoutRoot)
        assertFalse("wifi_credentials" in exposedWithoutRoot)
        // 普通能力工具不因 Root 关闭而消失
        assertTrue("device_status" in exposedWithoutRoot)
        assertTrue("launch_app" in exposedWithoutRoot)
        assertTrue("write_file" in exposedWithoutRoot)
        val required = withRoot.filter { it.name in executedToolNames && it.requirement.rootRequirement == RootRequirement.REQUIRED }
        assertTrue(required.isNotEmpty())
        assertTrue(required.none { it.name in exposedWithoutRoot })
    }

    /** 可用分级只统计当前设备存在已启用工具的分级，并忽略禁用与外部条目。 */
    @Test
    fun `available tiers reflect enabled device tools`() {
        val descriptors = catalog.descriptors(fullCapabilities, allOptions)
        val all = McpServerToolPolicy.availableTiers(descriptors)
        assertEquals(McpExposureTier.entries.toSet(), all)
        val limited = catalog.descriptors(
            fullCapabilities.copy(rootAvailable = false),
            AgentToolCatalogOptions(deviceDirectTools = true, browserTools = false),
        )
        val available = McpServerToolPolicy.availableTiers(limited)
        assertTrue(McpExposureTier.BASIC in available)
        assertTrue(McpExposureTier.DEVICE_CONTROL in available)
        assertFalse(McpExposureTier.CREDENTIALS in available)
        assertFalse(McpExposureTier.WEB in available)
        assertFalse(McpExposureTier.TERMINAL in available)
        val empty = descriptors.map { it.copy(enabled = false) }
        assertTrue(McpServerToolPolicy.availableTiers(empty).isEmpty())
        val external = descriptors.first().copy(name = "dynamic_external", external = true, enabled = true)
        // 外部动态工具名不在固定归类中，按名称查询不会命中任何分级
        assertNull(McpServerToolPolicy.tierOf(external.name))
        assertNotNull(McpServerToolPolicy.tierOf("get_current_context"))
    }
}
