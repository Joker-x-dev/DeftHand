package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.impl.state.RuleSettingsUiState

/**
 * 规则设置预览数据。
 *
 * 规则设置页包含十余项开关与计数，默认状态全部关闭且计数为零，
 * 直接以默认值预览无法验证开启后的文案与统计布局，因此提供一组已配置状态。
 *
 * @author Joker.X
 */

/** 已开启通知、快照与悬浮窗服务的设置状态。 */
val previewRuleSettingsConfigured: RuleSettingsUiState = RuleSettingsUiState(
    actionToastEnabled = true,
    actionToastText = "已跳过启动广告",
    scopeAppCount = 12,
    enableBlockA11y = true,
    blockA11yFollowMatch = true,
    blockMatchCount = 8,
    blockA11yCount = 6,
    disabledPageCount = 4,
    statusNotification = true,
    notifTitle = "规则服务运行中",
    notifText = "订阅与规则组正在生效",
    snapshotButton = true,
    activityService = true,
    eventService = false,
    trackService = true,
)

/** 全部为默认值的设置状态。 */
val previewRuleSettingsDefault: RuleSettingsUiState = RuleSettingsUiState()

/**
 * 规则设置预览参数提供者。
 *
 * @author Joker.X
 */
class RuleSettingsUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleSettingsUiState> {

    /** 已配置与默认两组稳定输入。 */
    override val values: Sequence<RuleSettingsUiState>
        get() = sequenceOf(
            previewRuleSettingsConfigured,
            previewRuleSettingsDefault,
        )
}
