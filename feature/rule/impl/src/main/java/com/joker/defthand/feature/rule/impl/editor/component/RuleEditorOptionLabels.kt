package com.joker.defthand.feature.rule.impl.editor.component

import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 编辑模式的枚举取值文案映射。
 *
 * 订阅里保存的始终是内核取值（`clickNode`、`activity` 等），界面只展示中文说法：
 * 普通用户不该看到内核字段名，而写回订阅时又必须保持原值。因此这里只做「取值 → 文案资源」的映射，
 * 下拉选中后仍按原下标写回原值。
 *
 * @author Joker.X
 */

/**
 * 执行动作取值对应的文案资源。
 *
 * @param action 内核动作取值
 * @return 文案资源 ID，未知动作返回空表示回退展示原值
 * @author Joker.X
 */
@StringRes
fun actionLabelRes(action: String): Int? = when (action) {
    "clickNode" -> RuleRes.string.rule_editor_action_click_node
    "clickCenter" -> RuleRes.string.rule_editor_action_click_center
    "click" -> RuleRes.string.rule_editor_action_click
    "longClickNode" -> RuleRes.string.rule_editor_action_long_click_node
    "longClickCenter" -> RuleRes.string.rule_editor_action_long_click_center
    "longClick" -> RuleRes.string.rule_editor_action_long_click
    "back" -> RuleRes.string.rule_editor_action_back
    "none" -> RuleRes.string.rule_editor_action_none
    "swipe" -> RuleRes.string.rule_editor_action_swipe
    else -> null
}

/**
 * 匹配状态重置时机取值对应的文案资源。
 *
 * @param value 内核取值，为空表示跟随默认
 * @return 文案资源 ID，未知取值返回空表示回退展示原值
 * @author Joker.X
 */
@StringRes
fun resetMatchLabelRes(value: String): Int? = when (value) {
    "activity" -> RuleRes.string.rule_editor_reset_match_activity
    "match" -> RuleRes.string.rule_editor_reset_match_match
    "app" -> RuleRes.string.rule_editor_reset_match_app
    else -> null
}

/**
 * 动作取值对应的图标资源。
 *
 * 点击、长按、返回、滑动与不执行各用独立语义图标，指向元素与指向坐标复用同一组图标，
 * 让下拉菜单在长列表里仍能按动作类型快速定位。
 *
 * @param action 内核动作取值
 * @return 图标资源 ID，未知取值返回空表示不展示图标
 * @author Joker.X
 */
@DrawableRes
fun actionIconRes(action: String): Int? = when (action) {
    "clickNode", "click" -> RuleRes.drawable.ic_tabler_hand_click
    "clickCenter", "longClickCenter" -> CoreRes.drawable.ic_tabler_focus_centered
    "longClickNode", "longClick" -> RuleRes.drawable.ic_tabler_hand_stop
    "back" -> RuleRes.drawable.ic_tabler_arrow_left
    "none" -> CoreRes.drawable.ic_tabler_x
    "swipe" -> RuleRes.drawable.ic_tabler_swipe
    else -> null
}

/**
 * 匹配状态重置时机对应的图标资源。
 *
 * 页面切换、匹配后重置与应用切换分别对应页面、重置与应用三个语义图标。
 *
 * @param value 内核取值
 * @return 图标资源 ID
 * @author Joker.X
 */
@DrawableRes
fun resetMatchIconRes(value: String): Int = when (value) {
    "match" -> RuleRes.drawable.ic_tabler_refresh
    "app" -> CoreRes.drawable.ic_tabler_apps
    else -> RuleRes.drawable.ic_tabler_layout
}
