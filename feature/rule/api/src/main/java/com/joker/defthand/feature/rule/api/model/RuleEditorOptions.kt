package com.joker.defthand.feature.rule.api.model

/**
 * 规则编辑器的枚举取值与字段关联规则。
 *
 * 取值来自 gkd 的动作执行器与匹配状态重置类型，页面下拉、校验与条件展示共用同一份定义，
 * 避免三处各写一份后逐渐不一致。
 *
 * @author Joker.X
 */
object RuleEditorOptions {

    /** 动作名称，顺序与 `GkdAction` 的动作执行器一致。 */
    val ACTIONS = listOf(
        "clickNode",
        "clickCenter",
        "click",
        "longClickNode",
        "longClickCenter",
        "longClick",
        "back",
        "none",
        "swipe",
    )

    /**
     * 会读取坐标位置的动作。
     *
     * 这些动作在节点边界内按下，未声明坐标时回退到节点中心，因此坐标是可选项。
     */
    val POSITION_ACTIONS = setOf("clickCenter", "click", "longClickCenter", "longClick")

    /**
     * 需要滑动参数的动作。
     *
     * 滑动动作缺少起点或时长时执行必定失败，页面必须展示滑动参数编辑。
     */
    val SWIPE_ACTIONS = setOf("swipe")

    /** 匹配状态重置时机，缺省为 `activity`。 */
    val RESET_MATCHES = listOf("activity", "match", "app")

    /** 匹配状态重置时机的缺省取值。 */
    const val DEFAULT_RESET_MATCH = "activity"

    /**
     * 判断动作是否需要展示滑动参数编辑。
     *
     * @param action 动作名称，为空表示未声明
     * @return 需要展示时返回 true
     * @author Joker.X
     */
    fun needsSwipeArgument(action: String?): Boolean = action in SWIPE_ACTIONS

    /**
     * 判断动作是否需要展示坐标位置编辑。
     *
     * @param action 动作名称，为空表示未声明
     * @return 需要展示时返回 true
     * @author Joker.X
     */
    fun supportsPosition(action: String?): Boolean = action in POSITION_ACTIONS
}
