package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.AppIconSize
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.base.AppListPermissionEffect
import com.joker.defthand.feature.rule.api.preview.RuleAppPreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.feature.rule.impl.state.RuleSubsAppTabUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSubsAppTabViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅应用规则标签页路由入口
 *
 * 供订阅编辑页直接复用；订阅详情页需要把排序与筛选入口放到顶部栏，另在其自身路由中托管。
 *
 * @param subscriptionId 订阅 ID
 * @param contentPadding 页面安全区边距
 * @param viewModel 标签页 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSubsAppTabRoute(
    subscriptionId: Long?,
    contentPadding: PaddingValues,
    viewModel: RuleSubsAppTabViewModel = hiltViewModel<
        RuleSubsAppTabViewModel,
        RuleSubsAppTabViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(subscriptionId) },
    ),
) {
    // 应用列表被 ROM 或权限限制时引导授权，否则页面会因应用列表为空而整体失效。
    AppListPermissionEffect()

    // 过滤排序后的应用行与当前排序、筛选条件。
    val uiState by viewModel.uiState.collectAsState()
    // 列表缺省状态由 ViewModel 常驻，返回页面不会重复进入加载态。
    val listState by viewModel.listState.collectAsState()

    RuleSubsAppTabScreen(
        listState = listState,
        uiState = uiState,
        contentPadding = contentPadding,
        onToggleApp = viewModel::onToggleApp,
        onOpenApp = viewModel::onOpenApp,
    )
}

/**
 * 订阅应用规则标签页界面
 *
 * 展示订阅内的应用，排序与筛选由调用方提供的顶部工具栏控制，与应用列表页保持一致；
 * 每行左侧展示应用图标并可点进入规则组列表，右侧开关独立控制该应用的总启用状态。
 *
 * @param uiState 标签页状态，包含过滤排序后的应用行
 * @param listState 列表缺省状态
 * @param contentPadding 页面安全区边距
 * @param onToggleApp 应用启用切换回调
 * @param onOpenApp 打开应用规则组列表回调
 * @author Joker.X
 */
@Composable
fun RuleSubsAppTabScreen(
    uiState: RuleSubsAppTabUiState = RuleSubsAppTabUiState(),
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    contentPadding: PaddingValues = PaddingValues(),
    onToggleApp: (String, Boolean) -> Unit = { _, _ -> },
    onOpenApp: (String) -> Unit = {},
) {
    BaseDbListView(
        uiState = listState,
        customEmpty = {
            EmptyData(
                message = RuleRes.string.rule_subs_detail_empty_app,
                subtitle = null,
            )
        },
    ) {
        MiuixPageLazyColumn(
            contentPadding = contentPadding,
            bottomSafeArea = false,
        ) {
            // 每个应用作为独立列表项，保留 LazyColumn 回收效果
            items(uiState.rows, key = { it.appId }) { row ->
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    RuleSubsAppItem(
                        row = row,
                        onToggle = { enable -> onToggleApp(row.appId, enable) },
                        onClick = { onOpenApp(row.appId) },
                    )
                }
            }
        }
    }
}

/**
 * 订阅应用规则条目
 *
 * 应用开关是该应用的总开关，关闭后其下全部规则组都不生效。
 *
 * @param row 应用数据
 * @param onToggle 启用状态切换回调
 * @param onClick 行点击回调，进入该应用的规则组列表
 * @author Joker.X
 */
@Composable
private fun RuleSubsAppItem(
    row: RuleAppRow,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    // 左侧整行进入该应用的规则组列表，右侧开关独立控制应用总开关，两者之间由竖分隔线隔开。
    AppSwitchWithDividerPreference(
        title = row.name,
        checked = row.checked,
        onCheckedChange = onToggle,
        containerTransform = true,
        onClick = onClick,
        summary = stringResource(RuleRes.string.rule_subs_detail_app_groups, row.totalGroups),
        startAction = {
            AppIcon(
                name = row.name,
                icon = rememberAppIconByPackage(row.appId),
                size = AppIconSize.SMALL,
            )
        },
    )
}

/**
 * 订阅应用规则标签页浅色预览
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun RuleSubsAppTabPreview(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme {
        RuleSubsAppTabScreen(uiState = RuleSubsAppTabUiState(rows = rows))
    }
}

/**
 * 订阅应用规则标签页深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RuleSubsAppTabPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleSubsAppTabScreen(listState = BaseDbListUiState.Empty)
    }
}
