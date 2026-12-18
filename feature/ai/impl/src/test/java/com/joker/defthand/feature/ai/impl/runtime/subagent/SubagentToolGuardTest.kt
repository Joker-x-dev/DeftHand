package com.joker.defthand.feature.ai.impl.runtime.subagent

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体执行器护栏测试。
 *
 * 覆盖只读沙箱对文件写入、设备修改、屏幕 GUI、浏览器表单与 MCP 工具的拦截，
 * 以及所有子智能体都不可调用嵌套派发与主会话专权能力的约束。
 */
class SubagentToolGuardTest {

    private fun reject(tool: String, args: String = "{}", readonly: Boolean = true) {
        val decision = SubagentToolGuard.evaluate(tool, args, readonly)
        val rejected = assertIs<SubagentToolDecision.Reject>(decision, tool)
        assertEquals(SubagentErrorCodes.READONLY_LOCKED, rejected.code, tool)
    }

    private fun allow(tool: String, args: String = "{}", readonly: Boolean = true) {
        assertEquals(SubagentToolDecision.Allow, SubagentToolGuard.evaluate(tool, args, readonly), tool)
    }

    @Test
    fun `只读模式拦截文件写入与编辑且放行读取检索`() {
        reject("write_file")
        reject("edit_file")
        allow("read_file")
        allow("glob_files")
        allow("grep_files")
        allow("list_directory")
        allow("read_image")
        allow("web_search")
        allow("fetch_url")
        allow("memory_get")
    }

    @Test
    fun `只读模式拦截设备状态与个人数据写入并放行只读查询`() {
        listOf(
            "set_volume", "media_control", "set_flashlight", "set_brightness", "set_screen_timeout",
            "set_do_not_disturb", "set_hotspot", "set_setting", "set_device_state", "app_state_control",
            "set_alarm", "set_timer", "set_sound_mode", "set_clipboard",
        ).forEach { tool -> reject(tool) }
        allow("get_setting")
        allow("get_device_state")
        allow("device_status")
        allow("get_clipboard", readonly = false)
        reject("get_clipboard")
    }

    @Test
    fun `只读模式拦截全部屏幕手势前台交互与等待工具`() {
        listOf(
            "observe_screen", "release_gui", "tap", "tap_area", "tap_element", "click_sequence",
            "long_press", "long_press_element", "swipe", "scroll", "scroll_element", "type_text",
            "press_key", "get_clipboard", "wait", "wait_for_text", "wait_for_package",
            "open_system_panel", "launch_app", "present_to_user", "open_uri", "ask_explorer",
        ).forEach { tool -> reject(tool) }
        assertTrue(SubagentToolGuard.isGuiTool("tap"))
        assertTrue(SubagentToolGuard.isGuiTool("present_to_user"))
    }

    @Test
    fun `只读模式按动作校验浏览器并拦截表单输入与点击`() {
        allow("browser_use", """{"action":"navigate","url":"https://example.com"}""")
        allow("browser_use", """{"action":"get_readable"}""")
        allow("browser_use", """{"action":"get_text"}""")
        allow("browser_use", """{"action":"find_elements","selector":"a"}""")
        allow("browser_use", """{"action":"scroll","direction":"down"}""")
        allow("browser_use", """{"action":"screenshot"}""")
        allow("browser_use", """{"query":"daily build notes"}""")
        reject("browser_use", """{"action":"type","selector":"input","text":"hello"}""")
        reject("browser_use", """{"action":"type","selector":"input","text":"hello","submit":true}""")
        reject("browser_use", """{"action":"click","selector":"button"}""")
        reject("browser_use", """{"action":"unknown"}""")
        reject("browser_use", "not-json")
        allow("browser_use", """{"action":"type","selector":"input","text":"hello"}""", readonly = false)
    }

    @Test
    fun `只读模式拦截全部 MCP 动态工具但非只读子任务可用`() {
        reject("mcp_github_create_issue")
        reject("mcp_browser_click")
        // 只读取证模式对所有 MCP 工具零放行，外部副作用无法在子任务内审计。
        reject("mcp_github_search_repositories")
        allow("mcp_github_create_issue", readonly = false)
        allow("mcp_github_search_repositories", readonly = false)
    }

    @Test
    fun `所有子智能体都禁止嵌套派发与主会话专权工具`() {
        listOf(true, false).forEach { readonly ->
            val nested = assertIs<SubagentToolDecision.Reject>(
                SubagentToolGuard.evaluate("subagent", """{"description":"x","prompt":"y"}""", readonly),
            )
            assertEquals(SubagentErrorCodes.DEPTH_EXCEEDED, nested.code)
            val legacy = assertIs<SubagentToolDecision.Reject>(
                SubagentToolGuard.evaluate("subagent_profile", "{}", readonly),
            )
            assertEquals(SubagentErrorCodes.DEPTH_EXCEEDED, legacy.code)
            listOf(
                "memory_write",
                "skills_install_from_github",
                "manage_automation",
                "generate_image",
                "scheduled_tasks",
                "scheduled_task_update_memo",
                "scheduled_task_report",
            ).forEach { tool ->
                val denied = assertIs<SubagentToolDecision.Reject>(SubagentToolGuard.evaluate(tool, "{}", readonly), tool)
                assertEquals(SubagentErrorCodes.MAIN_AGENT_ONLY, denied.code, tool)
                assertTrue(denied.message.contains("主会话全局专权能力"), tool)
                // 除主会话专权之外的边界不受只读状态影响。
                assertTrue(denied.message.contains(tool), tool)
            }
        }
    }

    @Test
    fun `非只读子任务允许写入设备修改与 GUI 工具`() {
        listOf(
            "write_file", "edit_file", "set_volume", "set_setting", "tap", "type_text",
            "observe_screen", "set_alarm",
        ).forEach { tool -> allow(tool, readonly = false) }
    }

    @Test
    fun `空白工具名按未知工具拒绝`() {
        val denied = assertIs<SubagentToolDecision.Reject>(SubagentToolGuard.evaluate("  ", "{}", false))
        assertEquals(SubagentErrorCodes.UNKNOWN_TOOL, denied.code)
    }
}
