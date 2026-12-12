package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 推荐回复动作判定测试。
 *
 * 覆盖需求中的规则表：纯问答不给动作；全部为节点点击时给出录制与规则；存在输入、滑动、坐标点击或
 * 长按节点时只给录制；仅有观察与读取工具不给动作；失败、取消与非终态都不给动作。
 *
 * @author Joker.X
 */
class AiReplySuggestionPolicyTest {

    /** 纯问答没有工具调用时不出现动作建议。 */
    @Test
    fun `纯问答不给动作建议`() {
        val actions = AiReplySuggestionPolicy.actions(AgentRunPhase.COMPLETED, emptyList())
        assertTrue(actions.isEmpty())
    }

    /** 全部屏幕操作都是节点点击时同时给出录制与规则。 */
    @Test
    fun `全部节点点击给出录制与规则`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("observe_screen"), tool("tap_element"), tool("tap_element")),
        )
        assertEquals(
            listOf(AiReplySuggestionAction.CONVERT_TO_MACRO, AiReplySuggestionAction.CONVERT_TO_RULE),
            actions,
        )
    }

    /** 含文本输入时只给录制。 */
    @Test
    fun `含文本输入只给录制`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("tap_element"), tool("type_text")),
        )
        assertEquals(listOf(AiReplySuggestionAction.CONVERT_TO_MACRO), actions)
    }

    /** 含滑动时只给录制。 */
    @Test
    fun `含滑动只给录制`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("tap_element"), tool("swipe")),
        )
        assertEquals(listOf(AiReplySuggestionAction.CONVERT_TO_MACRO), actions)
    }

    /** 坐标点击无法生成选择器，只给录制。 */
    @Test
    fun `坐标点击只给录制`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("tap"), tool("tap_element")),
        )
        assertEquals(listOf(AiReplySuggestionAction.CONVERT_TO_MACRO), actions)
    }

    /** 长按节点不属于规则可表达的节点点击，只给录制。 */
    @Test
    fun `长按节点只给录制`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("long_press_element")),
        )
        assertEquals(listOf(AiReplySuggestionAction.CONVERT_TO_MACRO), actions)
    }

    /** 只有观察与读取工具时不产生可转存操作，不给动作建议。 */
    @Test
    fun `仅观察与读取不给动作建议`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.COMPLETED,
            listOf(tool("observe_screen"), tool("read_file"), tool("web_search")),
        )
        assertTrue(actions.isEmpty())
    }

    /** 运行失败不给动作建议。 */
    @Test
    fun `失败不给动作建议`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.FAILED,
            listOf(tool("tap_element")),
        )
        assertTrue(actions.isEmpty())
    }

    /** 运行取消不给动作建议。 */
    @Test
    fun `取消不给动作建议`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.CANCELLED,
            listOf(tool("tap_element")),
        )
        assertTrue(actions.isEmpty())
    }

    /** 运行中不展示动作建议，避免在结果未定时推荐转存。 */
    @Test
    fun `运行中不给动作建议`() {
        val actions = AiReplySuggestionPolicy.actions(
            AgentRunPhase.RUNNING,
            listOf(tool("tap_element")),
        )
        assertTrue(actions.isEmpty())
    }

    /**
     * 构造工具活动。
     *
     * @param name 工具名
     * @return 已完成的工具活动
     * @author Joker.X
     */
    private fun tool(name: String): AiToolActivity = AiToolActivity(
        key = name + "-1",
        toolName = name,
        summary = "",
        state = AiToolState.SUCCEEDED,
    )
}
