package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 子智能体执行器入口的能力护栏。
 *
 * 所有判断在执行器边界完成，不在模型 Schema 层裁剪工具列表，使父子请求共享一致的工具声明前缀；
 * 嵌套派发与主会话专权能力对所有子智能体关闭，只读模式进一步拒绝一切可能产生副作用的调用。
 */
internal object SubagentToolGuard {

    /** 文件写入工具。 */
    private val FILE_WRITE_TOOLS = setOf("write_file", "edit_file")

    /** 修改设备、个人数据与剪贴板的工具。 */
    private val DEVICE_STATE_WRITE_TOOLS = setOf(
        "set_volume",
        "media_control",
        "set_flashlight",
        "set_brightness",
        "set_screen_timeout",
        "set_do_not_disturb",
        "set_hotspot",
        "set_setting",
        "set_device_state",
        "app_state_control",
        "set_alarm",
        "set_timer",
        "set_sound_mode",
        "set_clipboard",
    )

    /**
     * 主会话全局专权能力，子智能体不可调用。
     *
     * 记忆与自动化属于主会话的长期状态，写入只由主会话发起；生图依赖主运行的全局附件与会话历史，
     * 定时任务管理依赖主会话调度入口，子智能体调用会串用状态或扩大外部副作用，
     * 因此全部子任务（包含非只读与继承上下文模式）一律拒绝。
     */
    private val ROOT_EXCLUSIVE_TOOLS = setOf(
        "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget",
        "skills_install_from_github",
        "manage_automation",
        "generate_image",
        "scheduled_tasks",
        "scheduled_task_update_memo",
        "scheduled_task_report",
    )

    /** 屏幕、手势、前台交互与等待类工具，只读模式下拒绝。 */
    private val GUI_TOOLS = setOf(
        "observe_screen",
        "ask_explorer",
        "release_gui",
        "tap",
        "tap_area",
        "tap_element",
        "click_sequence",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
        "type_text",
        "press_key",
        "set_clipboard",
        "get_clipboard",
        "wait",
        "wait_for_text",
        "wait_for_package",
        "open_system_panel",
        "launch_app",
        "present_to_user",
        "open_uri",
        "input_text",
        "replace_text",
        "clear_text",
        "paste_text",
    )

    /** 只读模式下浏览器允许的动作：导航、检索、提取、查找、滚动与只读等待。 */
    private val READONLY_BROWSER_ACTIONS = setOf(
        "navigate",
        "search",
        "get_readable",
        "get_text",
        "find_elements",
        "scroll",
        "screenshot",
        "get_page_info",
        "go_back",
        "go_forward",
        "reload",
        "wait_for_selector",
    )

    /**
     * 判断工具是否占用屏幕 GUI 控制权。
     *
     * @param toolName 工具名
     * @param registry 工具需求注册表，可为空
     * @return 占用 GUI 控制权时为 true
     */
    fun isGuiTool(toolName: String, registry: AgentToolRequirementRegistry? = null): Boolean {
        val normalized = toolName.trim()
        if (normalized in GUI_TOOLS) return true
        return registry?.requiresGuiControl(normalized) == true
    }

    /**
     * 评估一次工具调用。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数 JSON 文本
     * @param readonly 是否处于只读沙箱
     * @param registry 工具需求注册表，可为空
     * @return 放行或带原因码的拒绝
     */
    fun evaluate(
        toolName: String,
        argumentsJson: String,
        readonly: Boolean,
        registry: AgentToolRequirementRegistry? = null,
    ): SubagentToolDecision {
        val normalized = toolName.trim()
        if (normalized.isEmpty()) {
            return SubagentToolDecision.Reject(SubagentErrorCodes.UNKNOWN_TOOL, "工具名称不能为空")
        }
        if (normalized in SubagentToolNames.ALL) {
            return SubagentToolDecision.Reject(
                SubagentErrorCodes.DEPTH_EXCEEDED,
                "当前已处于子智能体层级（depth=1/1），禁止嵌套派发 subagent；请直接使用基础工具完成当前子任务。",
            )
        }
        if (normalized in ROOT_EXCLUSIVE_TOOLS) {
            return SubagentToolDecision.Reject(
                SubagentErrorCodes.MAIN_AGENT_ONLY,
                "工具 " + normalized + " 属于主会话全局专权能力，子智能体不可调用；如需执行请在最终汇报中交由主 Agent 处理。",
            )
        }
        if (!readonly) return SubagentToolDecision.Allow
        if (normalized in FILE_WRITE_TOOLS) {
            return readonlyReject(normalized, "只读取证模式下禁止写入或修改文件")
        }
        if (isGuiTool(normalized, registry)) {
            return readonlyReject(normalized, "只读取证模式下禁止启动应用或操作屏幕界面")
        }
        if (normalized in DEVICE_STATE_WRITE_TOOLS) {
            return readonlyReject(normalized, "只读取证模式下禁止修改设备状态、日程、闹钟或便签")
        }
        if (normalized == "browser_use") {
            val args = parseArguments(argumentsJson)
            val action = args?.get("action")?.asString()?.trim()?.lowercase().orEmpty()
                .ifEmpty { if (args?.get("query")?.asString()?.isNotBlank() == true) "search" else "" }
            if (action !in READONLY_BROWSER_ACTIONS) {
                return readonlyReject(
                    "browser_use(" + action.ifEmpty { "unknown" } + ")",
                    "只读取证模式下禁止在网页中输入、点击或提交表单，仅允许导航、快照、提取正文、查找元素与滚动查阅",
                )
            }
        }
        if (normalized.startsWith("mcp_")) {
            return readonlyReject(normalized, "只读取证模式下禁止调用可能产生外部副作用的 MCP 工具")
        }
        return SubagentToolDecision.Allow
    }

    /**
     * 构造只读拒绝说明。
     *
     * @param target 被拦截的工具及动作
     * @param detail 拒绝原因
     * @return 拒绝决策
     */
    private fun readonlyReject(target: String, detail: String): SubagentToolDecision.Reject =
        SubagentToolDecision.Reject(
            SubagentErrorCodes.READONLY_LOCKED,
            detail + "（被拦截调用：" + target + "）；如需执行修改操作请在最终回复中说明并交由主 Agent 处理。",
        )

    /**
     * 解析参数对象。
     *
     * @param argumentsJson 参数 JSON 文本
     * @return 参数对象，非法时为空
     */
    private fun parseArguments(argumentsJson: String): JsonObject? =
        runCatching { Json.parseToJsonElement(argumentsJson.ifBlank { "{}" }).jsonObject }.getOrNull()

    /**
     * 读取 JSON 元素的字符串取值。
     *
     * @return 字符串值，非原始类型时为 null
     */
    private fun kotlinx.serialization.json.JsonElement.asString(): String? =
        (this as? JsonPrimitive)?.contentOrNull ?: runCatching { jsonPrimitive.booleanOrNull?.toString() }.getOrNull()
}

/**
 * 子智能体工具护栏的评估结果。
 */
internal sealed interface SubagentToolDecision {

    /** 放行到子智能体作用域执行器。 */
    data object Allow : SubagentToolDecision

    /**
     * 拒绝调用，返回结构化失败结果。
     *
     * @param code 稳定原因码
     * @param message 面向模型的拒绝说明
     */
    data class Reject(val code: String, val message: String) : SubagentToolDecision
}
