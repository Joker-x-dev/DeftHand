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
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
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
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSubsGlobalTabViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅全局规则标签页路由入口
 *
 * @param subscriptionId 订阅 ID
 * @param subscription 订阅数据，为空时展示空态
 * @param contentPadding 页面安全区边距
 * @param viewModel 标签页 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSubsGlobalTabRoute(
    subscriptionId: Long?,
    subscription: RawSubscription?,
    contentPadding: PaddingValues,
    viewModel: RuleSubsGlobalTabViewModel = hiltViewModel<
        RuleSubsGlobalTabViewModel,
        RuleSubsGlobalTabViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(subscriptionId)
        },
    ),
) {
    // 列表缺省状态由 ViewModel 常驻，返回页面不会重复进入加载态。
    val listState by viewModel.listState.collectAsState()
    // 全局规则组用户配置，null 表示未配置。
    val globalGroupConfigs by viewModel.globalGroupConfigs.collectAsState()

    RuleSubsGlobalTabScreen(
        listState = listState,
        subscription = subscription,
        globalGroupConfigs = globalGroupConfigs,
        contentPadding = contentPadding,
        onToggleGlobalGroup = viewModel::onToggleGlobalGroup,
    )
}

/**
 * 订阅全局规则标签页界面
 *
 * @param listState 列表缺省状态
 * @param subscription 订阅数据，为空时展示空态
 * @param globalGroupConfigs 全局规则组用户配置
 * @param contentPadding 页面安全区边距
 * @param onToggleGlobalGroup 全局规则组启用切换回调
 * @author Joker.X
 */
@Composable
fun RuleSubsGlobalTabScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    subscription: RawSubscription? = null,
    globalGroupConfigs: Map<Int, Boolean?> = emptyMap(),
    contentPadding: PaddingValues = PaddingValues(),
    onToggleGlobalGroup: (Int, Boolean) -> Unit = { _, _ -> },
) {
    val groups = subscription?.globalGroups.orEmpty()
    BaseDbListView(
        uiState = listState,
        customEmpty = {
            EmptyData(
                message = RuleRes.string.rule_subs_detail_empty_global,
                subtitle = null,
            )
        },
    ) {
        MiuixPageLazyColumn(
            contentPadding = contentPadding,
            bottomSafeArea = false,
        ) {
            items(groups, key = { it.key }) { group ->
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppSwitchPreference(
                        title = group.name,
                        summary = stringResource(RuleRes.string.rule_subs_detail_group_rules, group.rules.size),
                        checked = RuleGroupPolicy.getGlobalGroupSwitchChecked(
                            group = group,
                            configEnable = globalGroupConfigs[group.key],
                        ),
                        onCheckedChange = { enable -> onToggleGlobalGroup(group.key, enable) },
                    )
                }
            }
        }
    }
}

/**
 * 订阅全局规则标签页浅色预览
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun RuleSubsGlobalTabPreview(
    // 订阅样本覆盖完整规则内容与空订阅两种形态。
    @PreviewParameter(RuleSubsPreviewParameterProvider::class) subscription: RawSubscription,
) {
    AppTheme {
        RuleSubsGlobalTabScreen(subscription = subscription)
    }
}

/**
 * 订阅全局规则标签页深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RuleSubsGlobalTabPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleSubsGlobalTabScreen(listState = BaseDbListUiState.Empty)
    }
}
