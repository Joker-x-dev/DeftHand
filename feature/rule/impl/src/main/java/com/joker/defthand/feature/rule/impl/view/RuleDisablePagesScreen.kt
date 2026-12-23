package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppButtonPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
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
    // 标题气泡文案需要在组合期解析，不能放在 LazyColumn 的非组合作用域内
    val disabledHint = stringResource(RuleRes.string.rule_disable_pages_hint, uiState.disabled.size)
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 禁用与候选两个分组：分组标题与首条页面卡片合并为一个懒加载项，说明收进标题信息气泡
        val disabledHeading: @Composable () -> Unit = {
            AppPreferenceCategory(
                title = stringResource(RuleRes.string.rule_disable_pages_disabled_section),
                endWidget = {
                    AppInfoTooltip(text = disabledHint, showArrow = false, compact = true)
                },
            )
        }
        if (uiState.disabled.isEmpty()) {
            animatedPageItem(key = "disable-pages-disabled-empty") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    disabledHeading()
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_disable_pages_disabled_empty),
                            titleColor = AppColors.onSurfaceContainerVariant,
                        )
                    }
                }
            }
        } else {
            uiState.disabled.forEachIndexed { index, row ->
                animatedPageItem(key = "disable-page-disabled-${row.appId}-${row.activityId}") {
                    AppColumn(
                        modifier = if (index == uiState.disabled.lastIndex) {
                            Modifier.padding(bottom = SpaceVerticalXSmall)
                        } else {
                            Modifier
                        },
                    ) {
                        if (index == 0) {
                            disabledHeading()
                        }
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            RulePageRow(
                                row = row,
                                actionTextResId = RuleRes.string.rule_disable_pages_remove,
                                onAction = { onTogglePage(row.appId, row.activityId) },
                            )
                        }
                    }
                }
            }
        }
        val candidatesHeading: @Composable () -> Unit = {
            AppPreferenceCategory(title = stringResource(RuleRes.string.rule_disable_pages_candidates_section))
        }
        if (uiState.candidates.isEmpty()) {
            animatedPageItem(key = "disable-pages-candidates-empty") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    candidatesHeading()
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppBasicComponent(
                            title = stringResource(RuleRes.string.rule_disable_pages_candidates_empty),
                            titleColor = AppColors.onSurfaceContainerVariant,
                        )
                    }
                }
            }
        } else {
            uiState.candidates.forEachIndexed { index, row ->
                animatedPageItem(key = "disable-page-candidate-${row.appId}-${row.activityId}") {
                    AppColumn(
                        modifier = if (index == uiState.candidates.lastIndex) {
                            Modifier.padding(bottom = SpaceVerticalXSmall)
                        } else {
                            Modifier
                        },
                    ) {
                        if (index == 0) {
                            candidatesHeading()
                        }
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
    AppButtonPreference(
        title = row.activityId.substringAfterLast('.'),
        summary = "${row.appName} · ${row.activityId}",
        buttonText = stringResource(actionTextResId),
        onButtonClick = onAction,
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
