package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.ui.component.state.TriState
import com.joker.defthand.feature.rule.api.model.RuleExcludeAppRow
import com.joker.defthand.feature.rule.api.model.RuleExcludePageRow
import com.joker.defthand.feature.rule.impl.state.RuleGroupExcludeUiState

/**
 * 规则组排除项预览数据。
 *
 * 排除页同时展示应用三态开关与页面勾选列表，默认状态两者皆空，
 * 因此在此提供覆盖三态各分支的应用行与页面行，并保留一组空状态。
 *
 * @author Joker.X
 */

/** 应用排除样本，覆盖启用、关闭与跟随默认三种三态。 */
val previewExcludeApps: List<RuleExcludeAppRow> = listOf(
    RuleExcludeAppRow(appId = "com.tencent.mm", appName = "微信", state = TriState.ENABLED),
    RuleExcludeAppRow(appId = "com.tencent.mobileqq", appName = "QQ", state = TriState.DISABLED),
    RuleExcludeAppRow(appId = "com.taobao.taobao", appName = "淘宝", state = TriState.DEFAULT),
    RuleExcludeAppRow(appId = "com.android.settings", appName = "设置", state = TriState.DEFAULT),
)

/** 页面排除样本，覆盖已勾选与未勾选两种分支。 */
val previewExcludePages: List<RuleExcludePageRow> = listOf(
    RuleExcludePageRow(appId = "com.tencent.mm", activityId = "com.tencent.mm.ui.LauncherUI", checked = true),
    RuleExcludePageRow(appId = "com.tencent.mm", activityId = "com.tencent.mm.plugin.sns.ui.SnsTimeLineUI", checked = false),
    RuleExcludePageRow(appId = "com.taobao.taobao", activityId = "com.taobao.tao.TBMainActivity", checked = true),
)

/** 有排除配置的规则组状态。 */
val previewGroupExcludePopulated: RuleGroupExcludeUiState = RuleGroupExcludeUiState(
    title = "跳过启动广告",
    isGlobal = false,
    apps = previewExcludeApps,
    pages = previewExcludePages,
)

/** 全局规则组且无排除配置的状态。 */
val previewGroupExcludeEmpty: RuleGroupExcludeUiState = RuleGroupExcludeUiState(
    title = "全局规则",
    isGlobal = true,
)

/**
 * 规则组排除项预览参数提供者。
 *
 * 覆盖应用级排除与全局无排除两种状态。
 *
 * @author Joker.X
 */
class RuleGroupExcludeUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleGroupExcludeUiState> {

    /** 有排除配置与无排除配置两组稳定输入。 */
    override val values: Sequence<RuleGroupExcludeUiState>
        get() = sequenceOf(
            previewGroupExcludePopulated,
            previewGroupExcludeEmpty,
        )
}
