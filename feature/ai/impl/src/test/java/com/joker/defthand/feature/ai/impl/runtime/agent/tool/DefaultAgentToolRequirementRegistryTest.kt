package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolSystemAccess
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 工具需求注册表测试。
 *
 * 覆盖登记项有效性、Root 等级分布、标记位叠加与动态登记注销行为。登记表是发布与执行共用的
 * 唯一权限来源，任一项与实际工具不一致都会让目录发布失败或在执行前误判可用性。
 *
 * @author Joker.X
 */
class DefaultAgentToolRequirementRegistryTest {

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 模型目录发布的工具必须全部登记。 */
    @Test
    fun `发布工具全部登记`() {
        PUBLISHED_TOOLS.forEach { name ->
            assertNotNull(registry.find(name), "工具未登记：" + name)
        }
    }

    /** Root 等级分布与设计文档一致。 */
    @Test
    fun `Root 等级分布符合设计文档`() {
        val partial = registry.toolNames.filter { registry.rootRequirement(it) == RootRequirement.PARTIAL }
        val required = registry.toolNames.filter { registry.rootRequirement(it) == RootRequirement.REQUIRED }
        val none = registry.toolNames.filter { registry.rootRequirement(it) == RootRequirement.NONE }

        assertEquals(PARTIAL_TOOLS, partial.toSet())
        assertEquals(REQUIRED_TOOLS, required.toSet())
        // 单一 subagent 委派工具与生图、定时任务管理工具均不依赖 Root，计入 NONE 分组。
        assertEquals(61, none.size, "不需要 Root 的工具数量与清单不一致")
        assertTrue("subagent" in none)
        assertFalse("subagent_run" in none)
        assertTrue("generate_image" in none)
        assertTrue("scheduled_tasks" in none)
        assertTrue("scheduled_task_update_memo" in none)
        assertTrue("scheduled_task_report" in none)
        assertEquals(PARTIAL_TOOLS.size + REQUIRED_TOOLS.size + none.size, registry.toolNames.size)
    }

    /** 历史文本工具保留执行契约但不进入模型目录。 */
    @Test
    fun `历史文本工具保留执行条件`() {
        LEGACY_TEXT_TOOLS.forEach { name ->
            val requirement = assertNotNull(registry.find(name))
            assertEquals(RootRequirement.NONE, requirement.rootRequirement)
            assertTrue(requirement.accessibility, "历史文本工具依赖无障碍：" + name)
            assertTrue(requirement.gui, "历史文本工具占用 GUI：" + name)
            assertTrue(requirement.freshObservation, "历史文本工具要求新观察：" + name)
            assertFalse(name in PUBLISHED_TOOLS, "历史文本工具不再发布：" + name)
        }
    }

    /** 未登记工具的查询返回稳定结果。 */
    @Test
    fun `未登记工具查询返回空`() {
        assertNull(registry.find(UNKNOWN_TOOL))
        assertEquals(false, registry.requiresAccessibility(UNKNOWN_TOOL))
        assertEquals(false, registry.requiresFreshObservation(UNKNOWN_TOOL))
        assertEquals(false, registry.requiresGuiControl(UNKNOWN_TOOL))
    }

    /** 空白工具名的 GUI 判定不抛异常。 */
    @Test
    fun `空工具名不占用 GUI`() {
        assertFalse(registry.requiresGuiControl(null))
    }

    /** 未登记工具读取 Root 等级时显式失败。 */
    @Test
    fun `未登记工具读取 Root 等级失败`() {
        assertFailsWith<IllegalArgumentException> { registry.rootRequirement(UNKNOWN_TOOL) }
    }

    /** 动态工具重复登记时以最新声明覆盖并保持唯一。 */
    @Test
    fun `重复登记覆盖旧声明`() {
        val sizeBefore = registry.toolNames.size
        registry.register(UNKNOWN_TOOL, LocalToolRequirement(RootRequirement.REQUIRED))
        assertEquals(RootRequirement.REQUIRED, registry.rootRequirement(UNKNOWN_TOOL))
        assertEquals(sizeBefore + 1, registry.toolNames.size)

        registry.register(UNKNOWN_TOOL, LocalToolRequirement(RootRequirement.NONE))
        assertEquals(RootRequirement.NONE, registry.rootRequirement(UNKNOWN_TOOL))
        assertEquals(sizeBefore + 1, registry.toolNames.size)
    }

    /** 注销返回被移除的声明，重复注销返回空。 */
    @Test
    fun `注销返回被移除声明`() {
        registry.register(UNKNOWN_TOOL, LocalToolRequirement(RootRequirement.PARTIAL))
        val removed = assertNotNull(registry.unregister(UNKNOWN_TOOL))
        assertEquals(RootRequirement.PARTIAL, removed.rootRequirement)
        assertNull(registry.unregister(UNKNOWN_TOOL))
        assertNull(registry.find(UNKNOWN_TOOL))
    }

    /** 空白工具名拒绝登记。 */
    @Test
    fun `空白工具名拒绝登记`() {
        assertFailsWith<IllegalArgumentException> {
            registry.register("   ", LocalToolRequirement(RootRequirement.NONE))
        }
    }

    /** 无障碍、GUI 与观察标记按工具语义叠加。 */
    @Test
    fun `执行标记按语义叠加`() {
        assertTrue(registry.requiresAccessibility("tap"))
        assertTrue(registry.requiresGuiControl("tap"))
        assertTrue(registry.requiresFreshObservation("tap"))

        assertTrue(registry.requiresAccessibility("press_key"))
        assertTrue(registry.requiresFreshObservation("press_key"))

        assertFalse(registry.requiresAccessibility("get_clipboard"))
        assertTrue(registry.requiresGuiControl("get_clipboard"))

        assertTrue(registry.requiresAccessibility("open_system_panel"))
        assertTrue(registry.requiresGuiControl("open_system_panel"))
        assertFalse(registry.requiresFreshObservation("open_system_panel"))

        assertFalse(registry.requiresAccessibility("device_status"))
        assertFalse(registry.requiresGuiControl("device_status"))
        assertFalse(registry.requiresFreshObservation("device_status"))

        assertFalse(registry.requiresGuiControl("memory_get"))
    }

    /** 通知类工具声明通知访问能力。 */
    @Test
    fun `通知工具声明系统能力`() {
        listOf("recent_notifications", "search_notification_history").forEach { name ->
            val requirement = assertNotNull(registry.find(name))
            assertEquals(ToolSystemAccess.NOTIFICATIONS, requirement.systemAccess)
        }
    }

    /** 使用情况与定位类工具声明对应系统能力。 */
    @Test
    fun `使用情况与定位工具声明系统能力`() {
        listOf("recent_app_activity", "app_usage_summary").forEach { name ->
            val requirement = assertNotNull(registry.find(name))
            assertEquals(ToolSystemAccess.USAGE, requirement.systemAccess, name)
            assertEquals(RootRequirement.NONE, requirement.rootRequirement, name)
        }
        assertEquals(
            ToolSystemAccess.LOCATION,
            assertNotNull(registry.find("get_current_location")).systemAccess,
        )
    }

    /** 屏幕观察工具声明无障碍与 GUI 依赖，GUI 释放工具不占用控制器。 */
    @Test
    fun `屏幕观察工具声明执行条件`() {
        val observe = assertNotNull(registry.find("observe_screen"))
        assertEquals(RootRequirement.NONE, observe.rootRequirement)
        assertTrue(observe.accessibility)
        assertTrue(observe.gui)
        assertFalse(observe.freshObservation)

        val release = assertNotNull(registry.find("release_gui"))
        assertEquals(RootRequirement.NONE, release.rootRequirement)
        assertFalse(release.accessibility)
        assertFalse(release.gui)
    }

    /** 私有常量。 */
    private companion object {

        /** 设计文档中不依赖 Root 的文本工具。 */
        val LEGACY_TEXT_TOOLS = setOf("input_text", "replace_text", "clear_text", "paste_text")

        /** 依赖 Root 或特殊权限的工具。 */
        val PARTIAL_TOOLS = setOf(
            "press_key",
            "open_system_panel",
            "network_info",
            "set_sound_mode",
            "get_current_context",
            "recent_notifications",
            "search_notification_history",
            "read_image",
            "get_setting",
            "set_alarm",
            "set_timer",
        )

        /** 必须使用 Root 的工具。 */
        val REQUIRED_TOOLS = setOf(
            "get_device_state",
            "get_display_state",
            "set_brightness",
            "set_screen_timeout",
            "set_do_not_disturb",
            "get_hotspot",
            "set_hotspot",
            "wifi_credentials",
            "list_alarms",
            "list_active_timers",
            "read_sms_code",
            "top_memory_apps",
            "top_storage_apps",
            "set_setting",
            "set_device_state",
            "app_state_control",
            "get_logcat",
            "get_health_summary",
        )

        /** 模型目录发布的手势、文本系统、设备、网页、浏览器、文件、手机、记忆、技能、子代理与通知工具。 */
        val PUBLISHED_TOOLS = setOf(
            "observe_screen",
            "release_gui",
            "tap",
            "tap_area",
            "tap_element",
            "long_press",
            "long_press_element",
            "swipe",
            "scroll",
            "scroll_element",
            "type_text",
            "set_clipboard",
            "get_clipboard",
            "press_key",
            "wait",
            "wait_for_text",
            "wait_for_package",
            "open_system_panel",
            "get_flashlight",
            "set_flashlight",
            "get_sound_state",
            "device_status",
            "network_info",
            "inspect_app",
            "media_control",
            "top_memory_apps",
            "top_storage_apps",
            "web_search",
            "fetch_url",
            "browser_use",
            "read_file",
            "read_image",
            "write_file",
            "edit_file",
            "stat_file",
            "list_directory",
            "glob_files",
            "grep_files",
            "search_apps",
            "launch_app",
            "present_to_user",
            "open_uri",
            "memory_get",
            "memory_write",
            "skills_list",
            "skills_read",
            "skills_read_resource",
            "skills_list_curated",
            "skills_inspect_github",
            "skills_install_from_github",
            "manage_automation",
            "subagent",
            "recent_notifications",
            "search_notification_history",
            "get_setting",
            "set_setting",
            "set_device_state",
            "app_state_control",
            "get_logcat",
            "recent_app_activity",
            "app_usage_summary",
            "get_current_location",
            "get_device_environment",
            "get_health_summary",
        )

        /** 未登记的工具名。 */
        const val UNKNOWN_TOOL = "not_registered_tool"
    }
}