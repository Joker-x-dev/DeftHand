package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase

/**
 * 推荐回复的动作判定规则。
 *
 * 动作建议只在运行正常完成且本轮出现屏幕操作时给出，能力边界在推荐阶段就收敛：
 * - 纯问答或仅有观察 / 读取类工具：不给动作建议；
 * - 仅有输入、滑动、坐标点击等无法生成选择器的操作：只给「转存为录制」；
 * - 包含可独立勾选的节点点击：同时给「转存为录制」与「转为规则」；
 * - 运行失败或取消：不给动作建议。
 *
 * 观察类工具（observe_screen、read_image 等）不产生可转存步骤，因此不参与「全部为节点点击」
 * 的判定，否则每个真实节点任务都会因为先观察页面而失去规则入口。设备设置、网页、文件与记忆
 * 类工具同样不产生屏幕操作，有它们且没有任何屏幕操作时不给动作建议，避免推荐一个必然失败的入口。
 *
 * @author Joker.X
 */
internal object AiReplySuggestionPolicy {

    /** 规则可转换的节点点击工具：gkd 规则按选择器匹配节点，只有这类操作能落地为规则。 */
    private val NODE_CLICK_TOOLS = setOf("tap_element", "long_press_element", "click_sequence")

    /** 屏幕操作工具：会改变界面状态、可能被转存为录制的工具。 */
    val SCREEN_ACTION_TOOLS = setOf(
        "click_sequence",
        "tap",
        "tap_area",
        "tap_element",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
        "type_text",
        "press_key",
    )

    /**
     * 判定本轮可展示的动作建议。
     *
     * @param phase 当前运行阶段
     * @param tools 本轮工具活动，按发生顺序排列
     * @return 动作建议，按展示顺序排列；不可展示时为空列表
     * @author Joker.X
     */
    fun actions(phase: AgentRunPhase, tools: List<AiToolActivity>): List<AiReplySuggestionAction> {
        if (phase != AgentRunPhase.COMPLETED) return emptyList()
        val coordinateWithSnapshot = tools.zipWithNext().any { (before, action) ->
            before.toolName == "observe_screen" && before.success == true && action.success == true &&
                action.toolName in setOf("tap", "tap_area", "long_press")
        }
        val screenActions = tools.asSequence()
            .filter { it.success == true && !it.sensitive }
            .map { tool -> tool.toolName }
            .filter { name -> name in SCREEN_ACTION_TOOLS }
            .toList()
        if (screenActions.isEmpty()) return emptyList()
        return if (coordinateWithSnapshot || screenActions.any { name -> name in NODE_CLICK_TOOLS }) {
            listOf(
                AiReplySuggestionAction.CONVERT_TO_MACRO,
                AiReplySuggestionAction.CONVERT_TO_RULE,
            )
        } else {
            listOf(AiReplySuggestionAction.CONVERT_TO_MACRO)
        }
    }
}
