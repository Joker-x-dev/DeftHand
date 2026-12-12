package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.rule.impl.component.SubsPanelEmpty
import com.joker.defthand.feature.rule.impl.component.SubsPanelHint
import com.joker.defthand.feature.rule.api.model.RuleDisabledPageRow
import com.joker.defthand.feature.rule.impl.state.RuleDisablePagesUiState
import com.joker.defthand.feature.rule.impl.preview.RuleDisablePagesUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleDisablePagesViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 按页面禁用页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleDisablePagesRoute(
    viewModel: RuleDisablePagesViewModel = hiltViewModel(),
) {
    // 已禁用页面与来自界面日志的候选页面。
    val uiState by viewModel.uiState.collectAsState()

    RuleDisablePagesScreen(
        uiState = uiState,
        onTogglePage = viewModel::onTogglePage,
    )
}

/**
 * 按页面禁用页面骨架
 *
 * 按「应用 + 界面」维度关闭规则执行。候选页面取自界面日志，用户先在目标页面停留一次，
 * 该页面即可出现在候选列表中，避免手工输入完整类名。
 *
 * @param uiState 页面状态
 * @param onTogglePage 页面禁用切换回调，参数为应用包名与界面类名
 * @author Joker.X
 */
@Composable
fun RuleDisablePagesScreen(
    uiState: RuleDisablePagesUiState = RuleDisablePagesUiState(),
    onTogglePage: (String, String) -> Unit = { _, _ -> },
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_settings_disable_pages),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleDisablePagesContent(
            contentPadding = paddingValues,
            uiState = uiState,
            onTogglePage = onTogglePage,
        )
    }
}

/**
 * 按页面禁用页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onTogglePage 页面禁用切换回调
 * @author Joker.X
 */
@Composable
private fun RuleDisablePagesContent(
    contentPadding: PaddingValues,
    uiState: RuleDisablePagesUiState,
    onTogglePage: (String, String) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "disable-pages-hint") {
            SubsPanelHint(
                text = stringResource(RuleRes.string.rule_disable_pages_hint, uiState.disabled.size)
            )
        }
        item(key = "disable-pages-disabled-header") {
            SectionHeading(titleResId = RuleRes.string.rule_disable_pages_disabled_section)
            if (uiState.disabled.isEmpty()) {
                SubsPanelEmpty(messageResId = RuleRes.string.rule_disable_pages_disabled_empty)
            }
        }
        // 每个页面作为独立列表项，保留 LazyColumn 回收效果
        items(uiState.disabled, key = { "${it.appId}-${it.activityId}" }) { row ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RulePageRow(
                    row = row,
                    actionTextResId = RuleRes.string.rule_disable_pages_remove,
                    onAction = { onTogglePage(row.appId, row.activityId) },
                )
            }
        }
        item(key = "disable-pages-candidates-header") {
            SectionHeading(titleResId = RuleRes.string.rule_disable_pages_candidates_section)
            if (uiState.candidates.isEmpty()) {
                SubsPanelEmpty(messageResId = RuleRes.string.rule_disable_pages_candidates_empty)
            }
        }
        items(uiState.candidates, key = { "${it.appId}-${it.activityId}" }) { row ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RulePageRow(
                    row = row,
                    actionTextResId = RuleRes.string.rule_disable_pages_add,
                    onAction = { onTogglePage(row.appId, row.activityId) },
                )
            }
        }
    }
}

/**
 * 页面禁用条目
 *
 * 主标题为界面简称，副标题为「应用名 · 完整类名」，右侧为添加或移除操作。
 *
 * @param row 页面数据
 * @param actionTextResId 操作文案资源 ID
 * @param onAction 操作回调
 * @author Joker.X
 */
@Composable
private fun RulePageRow(
    row: RuleDisabledPageRow,
    actionTextResId: Int,
    onAction: () -> Unit,
) {
    AppBasicComponent(
        title = row.activityId.substringAfterLast('.'),
        summary = "${row.appName} · ${row.activityId}",
        endActions = {
            AppTextButton(
                text = stringResource(actionTextResId),
                onClick = onAction,
                tone = AppTextButtonTone.FILLED,
            )
        },
    )
}

/**
 * 按页面禁用页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleDisablePagesPreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleDisablePagesUiStatePreviewParameterProvider::class) uiState: RuleDisablePagesUiState,
) {
    AppTheme {
        RuleDisablePagesScreen(uiState = uiState)
    }
}

/**
 * 按页面禁用页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleDisablePagesPreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleDisablePagesUiStatePreviewParameterProvider::class) uiState: RuleDisablePagesUiState,
) {
    AppTheme(darkTheme = true) {
        RuleDisablePagesScreen(uiState = uiState)
    }
}
