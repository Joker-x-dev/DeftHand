package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleDisabledPageRow
import com.joker.defthand.feature.rule.impl.state.RuleDisablePagesUiState

/**
 * 禁用页面预览数据。
 *
 * 页面默认状态没有已禁用页面与候选页面，直接以默认值预览只会显示两个空列表，
 * 因此在此提供一组已禁用页面与一组候选页面，覆盖列表与空态两种输入。
 *
 * @author Joker.X
 */

/** 已禁用页面样本。 */
val previewDisabledPages: List<RuleDisabledPageRow> = listOf(
    RuleDisabledPageRow(appId = "com.tencent.mm", appName = "微信", activityId = "com.tencent.mm.ui.LauncherUI"),
    RuleDisabledPageRow(appId = "com.tencent.mm", appName = "微信", activityId = "com.tencent.mm.plugin.sns.ui.SnsTimeLineUI"),
    RuleDisabledPageRow(appId = "com.taobao.taobao", appName = "淘宝", activityId = "com.taobao.tao.TBMainActivity"),
    RuleDisabledPageRow(appId = "com.autonavi.minimap", appName = "高德地图", activityId = "com.autonavi.amap.app.MainMapActivity"),
)

/** 可添加为禁用页面的候选样本。 */
val previewDisabledPageCandidates: List<RuleDisabledPageRow> = listOf(
    RuleDisabledPageRow(appId = "com.tencent.mobileqq", appName = "QQ", activityId = "com.tencent.mobileqq.activity.SplashActivity"),
    RuleDisabledPageRow(appId = "com.xingin.xhs", appName = "小红书", activityId = "com.xingin.xhs.index.v2.IndexActivityV2"),
)

/** 已配置禁用页面的状态。 */
val previewDisablePagesPopulated: RuleDisablePagesUiState = RuleDisablePagesUiState(
    disabled = previewDisabledPages,
    candidates = previewDisabledPageCandidates,
)

/** 未配置任何禁用页面的状态。 */
val previewDisablePagesEmpty: RuleDisablePagesUiState = RuleDisablePagesUiState()

/**
 * 禁用页面预览参数提供者。
 *
 * @author Joker.X
 */
class RuleDisablePagesUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleDisablePagesUiState> {

    /** 已配置与未配置两组稳定输入。 */
    override val values: Sequence<RuleDisablePagesUiState>
        get() = sequenceOf(
            previewDisablePagesPopulated,
            previewDisablePagesEmpty,
        )
}
