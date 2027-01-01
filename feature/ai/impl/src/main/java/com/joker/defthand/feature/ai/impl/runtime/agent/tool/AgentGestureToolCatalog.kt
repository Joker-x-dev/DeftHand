package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 手势工具目录。
 *
 * 声明屏幕手势与节点交互工具的 Schema，参数名、必填项、枚举值与坐标空间与 Eta 保持一致，
 * 模型侧调用契约不随项目改造变化。节点类工具要求 index 与 observation_id 来自同一次观察，
 * 执行前复核由需求注册表的新观察标记驱动。
 *
 * @author Joker.X
 */
internal class AgentGestureToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.GESTURE

    /**
     * 列出手势工具条目。
     *
     * @param options 目录开关，手势工具不参与分组开关
     * @param capabilities 当前设备能力快照，手势工具不受能力收窄
     * @return 手势工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = listOf(
        agentToolDescriptor(
            name = BuiltinTool.TAP,
            description = DESCRIPTION_TAP,
            properties = mapOf(
                "x" to AgentToolSchema.integer("点击位置的水平坐标，取值含义由 coordinate_space 决定。"),
                "y" to AgentToolSchema.integer("点击位置的垂直坐标，取值含义由 coordinate_space 决定。"),
                "coordinate_space" to AgentToolSchema.coordinateSpace(),
            ),
            required = listOf("x", "y", "coordinate_space"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.TAP_AREA,
            description = DESCRIPTION_TAP_AREA,
            properties = mapOf(
                "x1" to AgentToolSchema.integer("矩形左上角的水平坐标，取值含义由 coordinate_space 决定。"),
                "y1" to AgentToolSchema.integer("矩形左上角的垂直坐标，取值含义由 coordinate_space 决定。"),
                "x2" to AgentToolSchema.integer("矩形右下角的水平坐标，取值含义由 coordinate_space 决定。"),
                "y2" to AgentToolSchema.integer("矩形右下角的垂直坐标，取值含义由 coordinate_space 决定。"),
                "coordinate_space" to AgentToolSchema.coordinateSpace(),
            ),
            required = listOf("x1", "y1", "x2", "y2", "coordinate_space"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.TAP_ELEMENT,
            description = DESCRIPTION_TAP_ELEMENT,
            properties = mapOf(
                "index" to AgentToolSchema.integer("同一次 observe_screen 返回的 UI 节点 index。"),
                "observation_id" to AgentToolSchema.text(
                    "与 index 来自同一次最近 observe_screen 的 observation_id。",
                ),
            ),
            required = listOf("index", "observation_id"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.CLICK_SEQUENCE,
            description = DESCRIPTION_CLICK_SEQUENCE,
            properties = mapOf(
                "indices" to AgentToolSchema.integerArray(
                    "按顺序点击的 UI 节点编号，最多 10 个；全部来自同一次观察。",
                    minimum = 0,
                    maxItems = 10,
                ),
                "observation_id" to AgentToolSchema.text(
                    "与 indices 来自同一次最近 observe_screen 的 observation_id。",
                ),
                "interval_ms" to AgentToolSchema.integer(
                    "相邻点击间隔，100 到 2000 毫秒，默认 100。",
                ),
            ),
            required = listOf("indices", "observation_id"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.LONG_PRESS,
            description = DESCRIPTION_LONG_PRESS,
            properties = mapOf(
                "x" to AgentToolSchema.integer("长按位置的水平坐标，取值含义由 coordinate_space 决定。"),
                "y" to AgentToolSchema.integer("长按位置的垂直坐标，取值含义由 coordinate_space 决定。"),
                "duration_ms" to AgentToolSchema.integer("长按时长，300 到 3000，默认 800"),
                "coordinate_space" to AgentToolSchema.coordinateSpace(),
            ),
            required = listOf("x", "y", "coordinate_space"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.LONG_PRESS_ELEMENT,
            description = DESCRIPTION_LONG_PRESS_ELEMENT,
            properties = mapOf(
                "index" to AgentToolSchema.integer("同一次 observe_screen 返回的 UI 节点 index。"),
                "observation_id" to AgentToolSchema.text(
                    "与 index 来自同一次最近 observe_screen 的 observation_id。",
                ),
                "duration_ms" to AgentToolSchema.integer("长按时长，300 到 3000，默认 800"),
            ),
            required = listOf("index", "observation_id"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.SWIPE,
            description = DESCRIPTION_SWIPE,
            properties = mapOf(
                "x1" to AgentToolSchema.integer("起点的水平坐标，取值含义由 coordinate_space 决定。"),
                "y1" to AgentToolSchema.integer("起点的垂直坐标，取值含义由 coordinate_space 决定。"),
                "x2" to AgentToolSchema.integer("终点的水平坐标，取值含义由 coordinate_space 决定。"),
                "y2" to AgentToolSchema.integer("终点的垂直坐标，取值含义由 coordinate_space 决定。"),
                "duration_ms" to AgentToolSchema.integer("滑动时长，100 到 2000，默认 500"),
                "coordinate_space" to AgentToolSchema.coordinateSpace(),
            ),
            required = listOf("x1", "y1", "x2", "y2", "coordinate_space"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.SCROLL,
            description = DESCRIPTION_SCROLL,
            properties = mapOf(
                "direction" to AgentToolSchema.enumString(DESCRIPTION_DIRECTION, "up", "down", "left", "right"),
                "amount" to AgentToolSchema.enumString(DESCRIPTION_AMOUNT, "page", "small"),
            ),
            required = listOf("direction"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.SCROLL_ELEMENT,
            description = DESCRIPTION_SCROLL_ELEMENT,
            properties = mapOf(
                "index" to AgentToolSchema.integer("同一次 observe_screen 返回的可滚动 UI 节点 index。"),
                "observation_id" to AgentToolSchema.text(
                    "与 index 来自同一次最近 observe_screen 的 observation_id。",
                ),
                "direction" to AgentToolSchema.enumString(
                    "内容浏览方向；down 显示下方内容，up 显示上方内容。",
                    "up",
                    "down",
                    "left",
                    "right",
                ),
                "amount" to AgentToolSchema.enumString(DESCRIPTION_AMOUNT, "page", "small"),
            ),
            required = listOf("index", "observation_id", "direction"),
        ),
    )

    /** 手势工具面向模型的用途说明。 */
    private companion object {

        /** 点击坐标。 */
        const val DESCRIPTION_TAP =
            "点击坐标。能用节点时优先 tap_element；看截图定位时用 coordinate_space=normalized（0–999），" +
                "坐标来自 ui_nodes 时用 screen。"

        /** 点击矩形区域中心。 */
        const val DESCRIPTION_TAP_AREA =
            "点击矩形区域中心。大按钮、大列表项和可见文字区域优先用这个工具；坐标系同 tap，必须显式填写 coordinate_space。"

        /** 原子连点。 */
        const val DESCRIPTION_CLICK_SEQUENCE =
            "按顺序快速点击同一次观察中的多个节点，用于瞬时可消失的弹层或连续确认。" +
                "执行前会一次性校验全部目标；任一目标失效则整组不执行，避免只点中一半。" +
                "普通操作仍优先使用 tap_element。"

        /** 点击 UI 节点。 */
        const val DESCRIPTION_TAP_ELEMENT =
            "点击指定观察快照中的 UI 节点。index 与 observation_id 必须来自同一次最近的 observe_screen；" +
                "若观察已过期，先重新观察。Runtime 会在执行前确认 DeftHand 无障碍服务已经连接。"

        /** 长按坐标。 */
        const val DESCRIPTION_LONG_PRESS =
            "长按坐标。能用节点时优先 long_press_element；坐标系同 tap，必须显式填写 coordinate_space。"

        /** 长按 UI 节点。 */
        const val DESCRIPTION_LONG_PRESS_ELEMENT =
            "长按指定观察快照中的 UI 节点。index 与 observation_id 必须来自同一次最近的 observe_screen；" +
                "若观察已过期，先重新观察。Runtime 会在执行前确认 DeftHand 无障碍服务已经连接。"

        /** 滑动手势。 */
        const val DESCRIPTION_SWIPE =
            "从一个坐标拖到另一个坐标（手指方向），用于拖动滑块、轮播、地图等精确手势。浏览列表请用 scroll。" +
                "坐标系同 tap，必须显式填写 coordinate_space。"

        /** 滚动屏幕主列表。 */
        const val DESCRIPTION_SCROLL =
            "按内容浏览方向滚动当前屏幕的主列表：down 显示下方内容，up 显示上方内容，left/right 同理。" +
                "结果里 moved=false 且 at_boundary=true 表示已到底，换方向或结束；页面有多个列表时用 scroll_element 指定目标。"

        /** 滚动指定节点。 */
        const val DESCRIPTION_SCROLL_ELEMENT =
            "按内容浏览方向滚动指定观察快照中的可滚动 UI 节点：down 显示下方内容，up 显示上方内容，" +
                "left 显示左侧内容，right 显示右侧内容。index 与 observation_id 必须来自同一次最近的 observe_screen；" +
                "若观察已过期，先重新观察。Runtime 会在执行前确认 DeftHand 无障碍服务已经连接。"

        /** 滚动方向说明。 */
        const val DESCRIPTION_DIRECTION =
            "内容浏览方向：down 显示下方内容，up 显示上方内容，left 显示左侧内容，right 显示右侧内容。"

        /** 滚动幅度说明。 */
        const val DESCRIPTION_AMOUNT =
            "page 约翻一屏（默认），small 只露出少量新内容，用于把目标项微调进视野。"
    }
}
