package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.component.SubsPanelEmpty
import com.joker.defthand.feature.rule.impl.component.SubsPanelHint
import com.joker.defthand.feature.rule.impl.state.RuleNodeInspectorUiState
import com.joker.defthand.feature.rule.impl.preview.RuleNodeInspectorUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleNodeInspectorViewModel
import com.joker.defthand.core.accessibility.NodeTreeEntry
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 节点检查页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleNodeInspectorRoute(
    viewModel: RuleNodeInspectorViewModel = hiltViewModel(),
) {
    // 无障碍连接状态与当前页面的节点树。
    val uiState by viewModel.uiState.collectAsState()

    RuleNodeInspectorScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
    )
}

/**
 * 节点检查页面骨架
 *
 * 展示当前活动窗口的节点树，按层级缩进，用于排查选择器未命中的原因。
 *
 * @param uiState 页面状态
 * @param onRefresh 重新采集回调
 * @author Joker.X
 */
@Composable
fun RuleNodeInspectorScreen(
    uiState: RuleNodeInspectorUiState = RuleNodeInspectorUiState(),
    onRefresh: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_settings_node_inspector),
        onBackClick = { navigateBack() },
        // 顶部栏右侧提供重新采集入口
        topBarActions = {
            AppIconButton(onClick = onRefresh) {
                CommonIcon(
                    painter = painterResource(RuleRes.drawable.ic_tabler_refresh),
                    contentDescription = stringResource(RuleRes.string.rule_node_inspector_refresh),
                )
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleNodeInspectorContent(
            contentPadding = paddingValues,
            uiState = uiState,
        )
    }
}

/**
 * 节点检查页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @author Joker.X
 */
@Composable
private fun RuleNodeInspectorContent(
    contentPadding: PaddingValues,
    uiState: RuleNodeInspectorUiState,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (!uiState.available) {
            item(key = "node-inspector-unavailable") {
                SubsPanelEmpty(messageResId = RuleRes.string.rule_node_inspector_unavailable)
            }
            return@MiuixPageLazyColumn
        }
        if (uiState.rows.isEmpty()) {
            item(key = "node-inspector-empty") {
                SubsPanelEmpty(messageResId = RuleRes.string.rule_node_inspector_empty)
            }
            return@MiuixPageLazyColumn
        }
        item(key = "node-inspector-count") {
            SubsPanelHint(
                text = stringResource(RuleRes.string.rule_node_inspector_count, uiState.rows.size)
            )
        }
        // 每个节点作为独立列表项，保留 LazyColumn 回收效果
        itemsIndexed(uiState.rows, key = { index, _ -> "node-$index" }) { _, row ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RuleNodeItem(row = row)
            }
        }
    }
}

/**
 * 单个节点条目
 *
 * 主标题为节点类名，副标题为文本、内容描述、资源 ID 与范围；可点击节点以主题色标记。
 *
 * @param row 节点数据
 * @author Joker.X
 */
@Composable
private fun RuleNodeItem(row: NodeTreeEntry) {
    // 层级缩进让父子关系可见，最大缩进受页面宽度限制
    val indent = (row.depth * INDENT_STEP_DP).coerceAtMost(MAX_INDENT_DP).dp
    AppColumn(
        modifier = Modifier.padding(
            start = SpacePaddingMedium + indent,
            end = SpacePaddingMedium,
            top = SpacePaddingMedium,
            bottom = SpacePaddingMedium,
        )
    ) {
        AppRow {
            AppText(
                text = row.className.substringAfterLast('.').ifBlank { row.className },
                level = AppTextLevel.SECONDARY,
                color = if (row.clickable) AppColors.primary else AppColors.onSurfaceContainer,
            )
        }
        SpaceVerticalXSmall()
        AppText(
            text = row.detail(),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
}

/**
 * 拼接节点副标题。
 *
 * @return 节点属性摘要
 * @author Joker.X
 */
private fun NodeTreeEntry.detail(): String = buildList {
    text?.let { add("text=$it") }
    contentDescription?.let { add("desc=$it") }
    viewId?.let { add("id=$it") }
    add(bounds)
}.joinToString(" · ")

/** 每层节点的缩进步长。 */
private const val INDENT_STEP_DP = 8

/** 节点缩进的最大步长，避免深层节点把内容挤出屏幕。 */
private const val MAX_INDENT_DP = 48

/**
 * 节点检查页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleNodeInspectorPreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleNodeInspectorUiStatePreviewParameterProvider::class) uiState: RuleNodeInspectorUiState,
) {
    AppTheme {
        RuleNodeInspectorScreen(uiState = uiState)
    }
}

/**
 * 节点检查页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleNodeInspectorPreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleNodeInspectorUiStatePreviewParameterProvider::class) uiState: RuleNodeInspectorUiState,
) {
    AppTheme(darkTheme = true) {
        RuleNodeInspectorScreen(uiState = uiState)
    }
}
