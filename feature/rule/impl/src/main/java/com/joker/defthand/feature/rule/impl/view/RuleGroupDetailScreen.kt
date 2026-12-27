package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.rule.api.model.RuleRow
import com.joker.defthand.feature.rule.impl.state.RuleGroupDetailUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleGroupDetailViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组详情页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleGroupDetailRoute(
    navKey: RuleRoutes.RuleGroupDetail,
    viewModel: RuleGroupDetailViewModel = hiltViewModel<
        RuleGroupDetailViewModel,
        RuleGroupDetailViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 规则组归属、启用状态与规则列表。
    val uiState by viewModel.uiState.collectAsState()
    // 缺省状态：订阅未就绪时加载中，规则组不存在时为空数据。
    val listState by viewModel.listState.collectAsState()

    RuleGroupDetailScreen(
        uiState = uiState,
        listState = listState,
        onToggleGroup = viewModel::onToggleGroup,
        onOpenExclude = viewModel::onOpenExclude,
    )
}

/**
 * 规则组详情页面骨架
 *
 * 顶部为规则组名称与归属，内容为规则组开关与规则列表；单条规则不单独开关，
 * 由规则组的启用状态统一决定。
 *
 * @param uiState 页面状态
 * @param listState 页面缺省状态
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenExclude 排除配置入口回调
 * @author Joker.X
 */
@Composable
fun RuleGroupDetailScreen(
    uiState: RuleGroupDetailUiState = RuleGroupDetailUiState(),
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    onToggleGroup: (Boolean) -> Unit = {},
    onOpenExclude: () -> Unit = {},
) {
    AppScaffold(
        titleText = uiState.title.ifEmpty { stringResource(RuleRes.string.rule_group_detail_title) },
        subtitle = uiState.owner,
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 订阅正文未就绪时展示加载态，规则组不存在时展示空态，避免渲染出「规则 0 条」的误导页面
        BaseDbListView(
            uiState = listState,
            customEmpty = {
                EmptyData(
                    message = RuleRes.string.rule_group_detail_missing,
                    subtitle = null,
                )
            },
        ) {
            RuleGroupDetailScreenContent(
                contentPadding = paddingValues,
                uiState = uiState,
                onToggleGroup = onToggleGroup,
                onOpenExclude = onOpenExclude,
            )
        }
    }
}

/**
 * 规则组详情页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenExclude 排除配置入口回调
 * @author Joker.X
 */
@Composable
private fun RuleGroupDetailScreenContent(
    contentPadding: PaddingValues,
    uiState: RuleGroupDetailUiState,
    onToggleGroup: (Boolean) -> Unit,
    onOpenExclude: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
            item(key = "group-enable") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppSwitchPreference(
                        title = stringResource(RuleRes.string.rule_group_detail_enable),
                        summary = uiState.desc,
                        checked = uiState.checked,
                        onCheckedChange = onToggleGroup,
                    )
                }
            }
            item(key = "group-exclude") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppArrowPreference(
                        title = stringResource(RuleRes.string.rule_group_exclude_title),
                        containerTransform = true,
                        onClick = onOpenExclude,
                    )
                }
            }
            item(key = "group-rules-heading") {
                SectionHeading(
                    titleText = stringResource(
                        RuleRes.string.rule_group_detail_rules,
                        uiState.rules.size,
                    ),
                )
            }
            uiState.rules.forEachIndexed { index, rule ->
                item(key = "group-rule-$index") {
                    RuleItem(rule = rule)
                }
            }
    }
}

/**
 * 单条规则条目
 *
 * 选择器以等宽字体展示，便于对照规则作者给出的书写形式。
 *
 * @param rule 规则数据
 * @author Joker.X
 */
@Composable
private fun RuleItem(rule: RuleRow) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppText(
            text = rule.name,
            level = AppTextLevel.SECONDARY,
            modifier = Modifier.padding(
                start = SpacePaddingLarge,
                end = SpacePaddingLarge,
                top = SpacePaddingMedium,
            ),
        )
        rule.action?.let { action ->
            AppText(
                text = action,
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpacePaddingLarge),
            )
        }
        rule.selectors.forEach { selector ->
            AppText(
                text = selector,
                style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                color = AppColors.onSurfaceContainerVariant,
                modifier = Modifier.padding(
                    start = SpacePaddingLarge,
                    end = SpacePaddingLarge,
                    top = SpaceVerticalXSmall,
                ),
            )
        }
        SpaceVerticalMedium()
    }
}

/**
 * 规则组详情页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleGroupDetailPreview() {
    AppTheme {
        RuleGroupDetailScreen(
            uiState = RuleGroupDetailUiState(
                title = "更新提示-关闭更新弹窗",
                desc = "自动点击不更新",
                owner = "示例应用",
                checked = true,
                rules = listOf(
                    RuleRow(
                        name = "关闭更新弹窗",
                        action = "click",
                        selectors = listOf("[text=\"暂不更新\"]", "[id=\"update_close\"]"),
                    ),
                ),
            ),
        )
    }
}

/**
 * 规则组详情页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleGroupDetailPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleGroupDetailScreen(
            uiState = RuleGroupDetailUiState(
                title = "全局规则",
                owner = "全局",
                rules = emptyList(),
            ),
        )
    }
}
