package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 自动化工具判定。
 *
 * 只把会观察或操作设备界面的工具归为自动化任务：屏幕观察、节点查找、手势、文本输入、
 * 按键、应用启动与系统面板。文件、网页、浏览器、记忆、通知等工具不触发操作截图，
 * 也不把运行标记为自动化任务，避免纯后台工具误点亮灵动岛或发布任务完成通知。
 *
 * @author Joker.X
 */
internal object AgentAutomationTools {

    /** 会读取或操作设备界面的工具名。 */
    private val SCREEN_OR_GUI_TOOLS: Set<String> = setOf(
        // 屏幕观察
        "observe_screen",
        "ask_explorer",
        // 手势
        "tap",
        "tap_area",
        "tap_element",
        "click_sequence",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
        // 文本与按键
        "type_text",
        "press_key",
        "open_system_panel",
        // 应用入口
        "launch_app",
        "present_to_user",
        "open_uri",
    )

    /**
     * 判断工具是否属于界面自动化。
     *
     * @param name 工具名
     * @return 会读取或操作设备界面时为 true
     * @author Joker.X
     */
    fun contains(name: String): Boolean = name in SCREEN_OR_GUI_TOOLS
}
