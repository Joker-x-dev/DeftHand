package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.core.accessibility.A11yChannel

/**
 * 规则设置页面状态。
 *
 * @param automatorMode 当前执行通道类型值
 * @param actionToastEnabled 是否展示触发提示
 * @param actionToastText 触发提示文案模板
 * @param scopeAppCount 局部无障碍白名单中的应用数量
 * @param enableBlockA11y 是否启用「局部关闭」
 * @param blockA11yFollowMatch 屏蔽列表是否跟随按应用禁用列表
 * @param blockMatchCount 已禁用的应用数量
 * @param blockA11yCount 独立屏蔽无障碍的应用数量
 * @param disabledPageCount 已禁用的页面数量
 * @param statusNotification 是否启用常驻状态通知
 * @param notifTitle 常驻通知标题，为空时使用应用名称
 * @param notifText 常驻通知内容，为空时展示运行状态
 * @param snapshotButton 是否展示快照按钮
 * @param activityService 是否展示界面服务
 * @param eventService 是否展示事件服务
 * @param trackService 是否展示悬浮窗追踪
 * @author Joker.X
 */
data class RuleSettingsUiState(
    val automatorMode: Int = A11yChannel.A11yMode.value,
    val actionToastEnabled: Boolean = true,
    val actionToastText: String = "",
    val scopeAppCount: Int = 0,
    val enableBlockA11y: Boolean = false,
    val blockA11yFollowMatch: Boolean = true,
    val blockMatchCount: Int = 0,
    val blockA11yCount: Int = 0,
    val disabledPageCount: Int = 0,
    val statusNotification: Boolean = false,
    val notifTitle: String = "",
    val notifText: String = "",
    val snapshotButton: Boolean = false,
    val activityService: Boolean = false,
    val eventService: Boolean = false,
    val trackService: Boolean = false,
)