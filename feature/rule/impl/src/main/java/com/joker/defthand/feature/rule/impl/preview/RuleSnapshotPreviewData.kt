package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotDetailUiState
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotSettingsUiState

/**
 * 快照详情与快照设置预览数据。
 *
 * 快照详情默认没有选中快照，直接以默认值预览只会显示空态；快照设置默认全部开关关闭，
 * 无法验证开启后的布局。因此在此提供一份带节点树的快照样本与一组已开启的设置状态。
 *
 * @author Joker.X
 */

/** 快照样本，含节点数与节点树文本。 */
val previewSnapshotRow: RuleSnapshotRow = RuleSnapshotRow(
    id = 42L,
    ctime = 1_760_000_000_000L,
    appId = "com.tencent.mm",
    appName = "微信",
    activityId = "com.tencent.mm.ui.LauncherUI",
    nodeCount = 37,
    content = """
        FrameLayout [0,0][1080,2340]
          ImageView id=skip desc=跳过 [880,120][1040,240]
          TextView text=3 秒后进入应用 [60,150][520,220]
          RecyclerView [0,240][1080,2340]
    """.trimIndent(),
    imagePath = null,
)

/** 已选中快照的详情状态。 */
val previewSnapshotDetailPopulated: RuleSnapshotDetailUiState = RuleSnapshotDetailUiState(
    snapshot = previewSnapshotRow,
)

/** 未选中任何快照的详情状态。 */
val previewSnapshotDetailEmpty: RuleSnapshotDetailUiState = RuleSnapshotDetailUiState()

/** 已开启音量触发、截图触发与自动导出的设置状态。 */
val previewSnapshotSettingsEnabled: RuleSnapshotSettingsUiState = RuleSnapshotSettingsUiState(
    volumeTrigger = true,
    screenshotTrigger = true,
    hideStatusBar = true,
    saveToast = true,
    autoExport = true,
    targetAppId = "com.tencent.mm",
    eventSelector = "[text*=\"跳过\"]",
)

/** 全部开关关闭的设置状态。 */
val previewSnapshotSettingsDisabled: RuleSnapshotSettingsUiState = RuleSnapshotSettingsUiState()

/**
 * 快照详情预览参数提供者。
 *
 * @author Joker.X
 */
class RuleSnapshotDetailUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleSnapshotDetailUiState> {

    /** 有选中快照与无选中快照两组稳定输入。 */
    override val values: Sequence<RuleSnapshotDetailUiState>
        get() = sequenceOf(
            previewSnapshotDetailPopulated,
            previewSnapshotDetailEmpty,
        )
}

/**
 * 快照设置预览参数提供者。
 *
 * @author Joker.X
 */
class RuleSnapshotSettingsUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleSnapshotSettingsUiState> {

    /** 均已开启与均未开启两组稳定输入。 */
    override val values: Sequence<RuleSnapshotSettingsUiState>
        get() = sequenceOf(
            previewSnapshotSettingsEnabled,
            previewSnapshotSettingsDisabled,
        )
}
