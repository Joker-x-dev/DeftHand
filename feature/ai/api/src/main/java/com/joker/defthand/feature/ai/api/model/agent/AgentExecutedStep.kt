
package com.joker.defthand.feature.ai.api.model.agent

/**
 * Agent 一次屏幕操作的归一化步骤。
 *
 * 录制与规则转换只依赖本结构，不再从模型文本或截断参数反推；坐标使用屏幕像素。
 *
 * @param toolCallId 工具调用标识
 * @param toolName 工具名
 * @param action 归一化动作
 * @param startX 起点横坐标
 * @param startY 起点纵坐标
 * @param endX 终点横坐标
 * @param endY 终点纵坐标
 * @param inputText 输入文本
 * @param selector 规则选择器，无法生成时为 null
 * @param foregroundPackage 操作前台包名
 * @param success 是否成功
 * @param source 来源，NODE/COORDINATE/OTHER
 * @author Joker.X
 */
data class AgentExecutedStep(
    val toolCallId: String,
    val toolName: String,
    val action: AgentExecutedAction,
    val startX: Float = 0f,
    val startY: Float = 0f,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val inputText: String = "",
    val selector: String? = null,
    val foregroundPackage: String = "",
    val success: Boolean = true,
    val source: String = "OTHER",
)

/**
 * 归一化屏幕动作。
 *
 * @author Joker.X
 */
enum class AgentExecutedAction {
    /** 坐标点击。 */
    CLICK,

    /** 节点点击。 */
    TAP_ELEMENT,

    /** 文本输入。 */
    INPUT,

    /** 滑动。 */
    SWIPE,

    /** 返回。 */
    BACK,

    /** 非屏幕动作。 */
    OTHER,
}
