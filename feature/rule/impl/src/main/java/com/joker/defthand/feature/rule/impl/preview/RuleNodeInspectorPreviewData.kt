package com.joker.defthand.feature.rule.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.impl.state.RuleNodeInspectorUiState
import com.joker.defthand.core.accessibility.NodeTreeEntry

/**
 * 节点检查预览数据。
 *
 * 节点检查页默认「无障碍未连接 + 空节点树」，直接以默认值预览只会显示未连接提示，
 * 因此在此提供一段带层级、文本与可点击分支的节点树，并保留未连接状态。
 *
 * @author Joker.X
 */

/** 节点树样本，覆盖容器、可点击节点、带文本节点与无描述节点。 */
val previewNodeTreeRows: List<NodeTreeEntry> = listOf(
    NodeTreeEntry(
        depth = 0,
        className = "android.widget.FrameLayout",
        text = null,
        contentDescription = null,
        viewId = "com.tencent.mm:id/root",
        bounds = "[0,0][1080,2340]",
        clickable = false,
    ),
    NodeTreeEntry(
        depth = 1,
        className = "android.widget.ImageView",
        text = null,
        contentDescription = "跳过",
        viewId = "com.tencent.mm:id/skip",
        bounds = "[880,120][1040,240]",
        clickable = true,
    ),
    NodeTreeEntry(
        depth = 1,
        className = "android.widget.TextView",
        text = "3 秒后进入应用",
        contentDescription = null,
        viewId = "com.tencent.mm:id/countdown",
        bounds = "[60,150][520,220]",
        clickable = false,
    ),
    NodeTreeEntry(
        depth = 2,
        className = "androidx.recyclerview.widget.RecyclerView",
        text = null,
        contentDescription = null,
        viewId = null,
        bounds = "[0,240][1080,2340]",
        clickable = true,
    ),
)

/** 无障碍已连接、已读取到节点树的状态。 */
val previewNodeInspectorAvailable: RuleNodeInspectorUiState = RuleNodeInspectorUiState(
    available = true,
    rows = previewNodeTreeRows,
)

/** 无障碍未连接的状态。 */
val previewNodeInspectorUnavailable: RuleNodeInspectorUiState = RuleNodeInspectorUiState()

/**
 * 节点检查预览参数提供者。
 *
 * @author Joker.X
 */
class RuleNodeInspectorUiStatePreviewParameterProvider :
    PreviewParameterProvider<RuleNodeInspectorUiState> {

    /** 已连接与未连接两组稳定输入。 */
    override val values: Sequence<RuleNodeInspectorUiState>
        get() = sequenceOf(
            previewNodeInspectorAvailable,
            previewNodeInspectorUnavailable,
        )
}
