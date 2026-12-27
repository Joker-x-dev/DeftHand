package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.feature.rule.api.preview.RuleSubsPreviewParameterProvider
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.component.SubsPanelHint
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSubsCategoryTabViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅规则类别标签页路由入口
 *
 * @param subscriptionId 订阅 ID
 * @param subscription 订阅数据，为空时展示空态
 * @param contentPadding 页面安全区边距
 * @param viewModel 标签页 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSubsCategoryTabRoute(
    subscriptionId: Long?,
    subscription: RawSubscription?,
    contentPadding: PaddingValues,
    viewModel: RuleSubsCategoryTabViewModel = hiltViewModel<
        RuleSubsCategoryTabViewModel,
        RuleSubsCategoryTabViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(subscriptionId)
        },
    ),
) {
    // 列表缺省状态由 ViewModel 常驻，返回页面不会重复进入加载态。
    val listState by viewModel.listState.collectAsState()
    // 类别用户配置，null 表示未配置。
    val categoryConfigs by viewModel.categoryConfigs.collectAsState()

    RuleSubsCategoryTabScreen(
        listState = listState,
        subscription = subscription,
        categoryConfigs = categoryConfigs,
        contentPadding = contentPadding,
        onToggleCategory = viewModel::onToggleCategory,
        onOpenCategory = viewModel::onOpenCategory,
    )
}

/**
 * 订阅规则类别标签页界面
 *
 * 类别开关是该订阅启用规则组的主要入口：打开类别会同时启用该类别下的所有规则组。
 *
 * @param listState 列表缺省状态
 * @param subscription 订阅数据，为空时展示空态
 * @param categoryConfigs 类别用户配置
 * @param contentPadding 页面安全区边距
 * @param onToggleCategory 类别启用切换回调
 * @param onOpenCategory 打开类别规则组列表回调
 * @author Joker.X
 */
@Composable
fun RuleSubsCategoryTabScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    subscription: RawSubscription? = null,
    categoryConfigs: Map<Int, Boolean?> = emptyMap(),
    contentPadding: PaddingValues = PaddingValues(),
    onToggleCategory: (Int, Boolean) -> Unit = { _, _ -> },
    onOpenCategory: (Int) -> Unit = {},
) {
    val current = subscription
    val categories = current?.categories.orEmpty()
    BaseDbListView(
        uiState = listState,
        customEmpty = {
            EmptyData(
                message = RuleRes.string.rule_subs_detail_empty_category,
                subtitle = null,
            )
        },
    ) {
        // 缺省状态为成功时订阅数据必然已加载
        if (current != null) {
            MiuixPageLazyColumn(
                contentPadding = contentPadding,
                bottomSafeArea = false,
            ) {
                /*item(key = "category-hint") {
                    SubsPanelHint(text = stringResource(RuleRes.string.rule_subs_category_hint))
                }*/
                items(categories.size, key = { index -> categories[index].key }) { index ->
                    val category = categories[index]
                    val apps = current.getCategoryApps(category.key)
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        // 左侧整行进入类别规则组列表，右侧开关独立控制类别启用状态，两者之间由竖分隔线隔开。
                        AppSwitchWithDividerPreference(
                            title = category.name,
                            checked = RuleGroupPolicy.getCategorySwitchChecked(
                                subscription = current,
                                category = category,
                                configEnable = categoryConfigs[category.key],
                            ),
                            onCheckedChange = { enable -> onToggleCategory(category.key, enable) },
                            containerTransform = true,
                            onClick = { onOpenCategory(category.key) },
                            summary = stringResource(
                                RuleRes.string.rule_subs_category_summary,
                                apps.size,
                                apps.sumOf { it.groups.size },
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 订阅规则类别标签页浅色预览
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun RuleSubsCategoryTabPreview(
    // 订阅样本覆盖完整规则内容与空订阅两种形态。
    @PreviewParameter(RuleSubsPreviewParameterProvider::class) subscription: RawSubscription,
) {
    AppTheme {
        RuleSubsCategoryTabScreen(subscription = subscription)
    }
}

/**
 * 订阅规则类别标签页深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RuleSubsCategoryTabPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleSubsCategoryTabScreen(listState = BaseDbListUiState.Empty)
    }
}
