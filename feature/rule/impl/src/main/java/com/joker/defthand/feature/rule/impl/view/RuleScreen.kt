package com.joker.defthand.feature.rule.impl.view

import com.joker.defthand.feature.rule.impl.R as RuleImplRes
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.ui.component.animation.EnterAnimation
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.fab.ServiceToggleFab
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.component.RuleSubsManageItem
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.impl.viewmodel.RuleViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则模式路由入口。
 *
 * 订阅列表即模式首页：列表顶部不加页面标题，卡片直接顶到顶部栏下方；
 * 顶栏新增动作提供「新建订阅 / 导入订阅 / 从市场下载」三个入口，右下角悬浮按钮负责服务启停。
 *
 * @param subsViewModel 订阅列表 ViewModel
 * @param serviceViewModel 规则服务 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleRoute(
    topInset: Dp = 0.dp,
    viewModel: RuleViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 订阅条目，包含启用状态与规模统计。
    val subscriptions by viewModel.listData.collectAsState()
    // 进入列表时检查出的可更新订阅，仅在确有新版本时展示更新入口。
    val updatableVersions by viewModel.updatableVersions.collectAsState()
    // 规则服务运行态，驱动右下角悬浮按钮的图标与语义。
    val runtime by viewModel.runtime.collectAsState()

    RuleScreen(
        topInset = topInset,
        listState = listState,
        subscriptions = subscriptions,
        updatableVersions = updatableVersions,
        serviceEnabled = runtime.enabled,
        serviceBlocked = runtime.blockedWhileEnabled,
        onReconnect = viewModel::onReconnect,
        onRetry = viewModel::retryRequest,
        onOpenSubsDetail = viewModel::onOpenSubsDetail,
        onEditSubs = viewModel::onEditSubs,
        onShareSubs = viewModel::onShareSubs,
        onUpdateSubs = viewModel::onUpdateSubs,
        onDeleteSubs = viewModel::onDeleteSubs,
        onToggleEnable = viewModel::onToggleEnable,
        onServiceFabClick = viewModel::onServiceFabClick,
    )
}

/**
 * 规则模式骨架。
 *
 * 页面不提供大标题与返回入口，顶部栏由首页容器统一渲染；
 * 缺省状态由数据库列表容器处理，空态整宽入口复用新增订阅动作。
 *
 * @param listState 列表加载状态
 * @param subscriptions 订阅条目
 * @param updatableVersions 可更新订阅及目标版本
 * @param serviceEnabled 规则服务是否已启用
 * @param serviceBlocked 已启用但当前执行通道不可用
 * @param onReconnect 重新检查所选模式并恢复通道
 * @param onRetry 重试回调
 * @param onOpenSubsDetail 订阅详情入口回调
 * @param onEditSubs 编辑订阅回调
 * @param onShareSubs 分享订阅回调
 * @param onUpdateSubs 更新订阅回调
 * @param onDeleteSubs 删除订阅回调
 * @param onToggleEnable 启用状态切换回调
 * @param onServiceFabClick 服务启停回调
 * @author Joker.X
 */
@Composable
fun RuleScreen(
    topInset: Dp = 0.dp,
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    subscriptions: List<RuleSubsViewEntry> = emptyList(),
    updatableVersions: Map<Long, Int> = emptyMap(),
    serviceEnabled: Boolean = false,
    serviceBlocked: Boolean = false,
    onReconnect: () -> Unit = {},
    onRetry: () -> Unit = {},
    onOpenSubsDetail: (Long) -> Unit = {},
    onEditSubs: (Long) -> Unit = {},
    onShareSubs: (Long) -> Unit = {},
    onUpdateSubs: (Long) -> Unit = {},
    onDeleteSubs: (Long) -> Unit = {},
    onToggleEnable: (Long, Boolean) -> Unit = { _, _ -> },
    onServiceFabClick: () -> Unit = {},
) {
    AppScaffold(
        showBackIcon = false,
        useLargeTopBar = false,
        // 子页面无顶部栏，滚动联动由首页容器负责，避免与本页列表重复注册。
        nestedScrollInScaffold = false,
        // 顶部栏由首页容器提供；底部安全区由本页 Scaffold 处理。
        contentShouldConsumePadding = true,
        // 右下角悬浮按钮承载规则服务启停，开关状态只在这里表达。
        floatingActionButton = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                // 保留关闭入口，避免断连时只能等待自动恢复。
                if (serviceBlocked) {
                    AppTextButton(
                        text = stringResource(RuleImplRes.string.impl_rule_channel_retry),
                        onClick = onReconnect,
                        tone = AppTextButtonTone.FILLED,
                    )
                }
                ServiceToggleFab(
                    running = serviceEnabled,
                    startLabelResId = CoreRes.string.rule_home_service_start,
                    stopLabelResId = CoreRes.string.rule_home_service_stop,
                    onClick = onServiceFabClick,
                )
            }
        },
    ) { paddingValues ->
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
            customEmpty = {
                EmptyData(
                    message = RuleRes.string.rule_subs_empty,
                    subtitle = CoreRes.string.empty_mode_subtitle,
                    retryButtonText = RuleRes.string.empty_go_rule_market,
                    onRetryClick = { MarketNavigator.toHome(tab = MarketMode.RULE.value) },
                )
            },
        ) {
            RuleContent(
                // 顶部让出首页共用顶栏，系统状态栏与底部安全区由 Scaffold 提供。
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + topInset,
                    bottom = paddingValues.calculateBottomPadding(),
                ),
                subscriptions = subscriptions,
                updatableVersions = updatableVersions,
                onOpenSubsDetail = onOpenSubsDetail,
                onEditSubs = onEditSubs,
                onShareSubs = onShareSubs,
                onUpdateSubs = onUpdateSubs,
                onDeleteSubs = onDeleteSubs,
                onToggleEnable = onToggleEnable,
            )
        }
    }
}

/**
 * 规则模式根页面内容。
 *
 * 订阅卡片逐条排列，列表末尾给出订阅数、规则组数与今日触发次数的统计行。
 *
 * @param contentPadding 页面内容边距
 * @param subscriptions 订阅条目
 * @param updatableVersions 可更新订阅及目标版本
 * @param onOpenSubsDetail 订阅详情入口回调
 * @param onEditSubs 编辑订阅回调
 * @param onShareSubs 分享订阅回调
 * @param onUpdateSubs 更新订阅回调
 * @param onDeleteSubs 删除订阅回调
 * @param onToggleEnable 启用状态切换回调
 * @author Joker.X
 */
@Composable
private fun RuleContent(
    contentPadding: PaddingValues,
    subscriptions: List<RuleSubsViewEntry>,
    updatableVersions: Map<Long, Int>,
    onOpenSubsDetail: (Long) -> Unit,
    onEditSubs: (Long) -> Unit,
    onShareSubs: (Long) -> Unit,
    onUpdateSubs: (Long) -> Unit,
    onDeleteSubs: (Long) -> Unit,
    onToggleEnable: (Long, Boolean) -> Unit,
) {
    // 进入页面时整块内容淡入上浮，避免切换模式时硬切。
    EnterAnimation(modifier = Modifier.fillMaxSize()) {
        MiuixPageLazyColumn(contentPadding = contentPadding) {
            items(subscriptions, key = { it.subsItem.id }) { entry ->
                // 只有检查出新版本时才展示更新标记与更新操作，避免出现未知结果的入口。
                val targetVersion = updatableVersions[entry.subsItem.id]
                RuleSubsManageItem(
                    entry = entry,
                    onToggleEnable = onToggleEnable,
                    onClick = onOpenSubsDetail,
                    updateAvailable = targetVersion != null,
                    onEdit = onEditSubs,
                    onShare = onShareSubs,
                    onUpdate = if (targetVersion != null) onUpdateSubs else null,
                    onDelete = onDeleteSubs,
                )
            }
        }
    }
}

/**
 * 规则模式根页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleScreenPreview() {
    AppTheme {
        RuleScreen(serviceEnabled = true, serviceBlocked = true)
    }
}

/**
 * 规则模式根页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleScreen(serviceEnabled = true, serviceBlocked = true)
    }
}