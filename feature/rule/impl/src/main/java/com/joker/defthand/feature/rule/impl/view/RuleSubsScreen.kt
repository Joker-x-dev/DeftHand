package com.joker.defthand.feature.rule.impl.view

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.feature.rule.api.file.SubscriptionMimeTypes
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.feature.rule.api.preview.RuleSubsListPreviewParameterProvider
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.impl.component.RuleSubsManageItem
import com.joker.defthand.feature.rule.impl.viewmodel.RuleViewModel
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 订阅文件类型，用于文件选择器过滤。 */
/**
 * 订阅列表页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSubsRoute(
    viewModel: RuleViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 订阅列表，来自本地订阅文件与订阅索引。
    val subscriptions by viewModel.listData.collectAsState()
    // 批量更新进行状态，检查与应用期间禁用顶部入口。

    // 进入列表时自动检查出的可更新订阅：仅在确有新版本时展示更新入口。
    val updatableVersions by viewModel.updatableVersions.collectAsState()
    // 文件选择器：选中后把文件地址交给 ViewModel 解析入库。
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        viewModel.onImportSubs(uri)
    }
    RuleSubsScreen(
        listState = listState,
        subscriptions = subscriptions,
        onRetry = viewModel::retryRequest,
        onOpenSubsDetail = viewModel::onOpenSubsDetail,
        onEditSubs = viewModel::onEditSubs,
        onShareSubs = viewModel::onShareSubs,
        onUpdateSubs = viewModel::onUpdateSubs,
        onDeleteSubs = viewModel::onDeleteSubs,
        onToggleEnable = viewModel::onToggleEnable,
        onCreateSubs = viewModel::onCreateSubs,
        onImportSubs = { importLauncher.launch(SubscriptionMimeTypes) },

        updatableVersions = updatableVersions,
    )
}

/**
 * 订阅列表页面骨架
 *
 * @param listState 列表加载状态
 * @param subscriptions 订阅列表，包含启用状态
 * @param onRetry 重试回调
 * @param onOpenSubsDetail 订阅详情入口回调
 * @param onEditSubs 订阅编辑入口回调
 * @param onShareSubs 分享或上传订阅回调
 * @param onUpdateSubs 检查并应用订阅更新回调
 * @param onDeleteSubs 删除订阅回调
 * @param onToggleEnable 订阅启用状态切换回调
 * @param onCreateSubs 新建订阅入口回调
 * @param onImportSubs 导入订阅入口回调

 * @author Joker.X
 */
@Composable
fun RuleSubsScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    subscriptions: List<RuleSubsViewEntry> = emptyList(),
    onRetry: () -> Unit = {},
    onOpenSubsDetail: (Long) -> Unit = {},
    onEditSubs: (Long) -> Unit = {},
    onShareSubs: (Long) -> Unit = {},
    onUpdateSubs: (Long) -> Unit = {},
    onDeleteSubs: (Long) -> Unit = {},
    onToggleEnable: (Long, Boolean) -> Unit = { _, _ -> },
    onCreateSubs: () -> Unit = {},
    onImportSubs: () -> Unit = {},

    updatableVersions: Map<Long, Int> = emptyMap(),
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_subs_title),
        onBackClick = { navigateBack() },
        // 顶部栏右上角承载批量更新与订阅新增入口：批量更新是独立动作，新增入口展开后提供新建、导入与市场下载。
        topBarActions = {
            RuleSubsAddMenu(
                onCreateSubs = onCreateSubs,
                onImportSubs = onImportSubs,
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理，空态保留订阅专属文案
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
            customEmpty = {
                EmptyData(
                    message = RuleRes.string.rule_subs_empty,
                    subtitle = RuleRes.string.rule_subs_empty_summary,
                    onRetryClick = onRetry,
                )
            },
        ) {
            RuleSubsContent(
                contentPadding = paddingValues,
                subscriptions = subscriptions,
                onOpenSubsDetail = onOpenSubsDetail,
                onEditSubs = onEditSubs,
                onShareSubs = onShareSubs,
                onUpdateSubs = onUpdateSubs,
                onDeleteSubs = onDeleteSubs,
                onToggleEnable = onToggleEnable,
                updatableVersions = updatableVersions,
            )
        }
    }
}


/**
 * 订阅列表右上角新增菜单
 *
 * @param onCreateSubs 新建订阅回调
 * @param onImportSubs 导入订阅回调
 * @author Joker.X
 */
@Composable
private fun RuleSubsAddMenu(
    onCreateSubs: () -> Unit,
    onImportSubs: () -> Unit,
) {
    // 各动作自行负责后续跳转，菜单本身不持有页面状态。
    val entry = AppDropdownGroup(
        items = listOf(
            AppDropdownItem(
                text = stringResource(CoreRes.string.rule_subs_action_create),
                icon = { iconModifier ->
                    AppMenuIcon(CoreRes.drawable.ic_tabler_plus, iconModifier)
                },
                onClick = onCreateSubs,
            ),
            AppDropdownItem(
                text = stringResource(CoreRes.string.rule_subs_action_import),
                icon = { iconModifier ->
                    AppMenuIcon(CoreRes.drawable.ic_tabler_cloud_upload, iconModifier)
                },
                onClick = onImportSubs,
            ),

        ),
    )
    AppIconDropdownMenu(group = entry) {
        // 加号图标表达新增订阅入口。
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_plus),
            contentDescription = stringResource(CoreRes.string.rule_subs_action_add),
        )
    }
}

/**
 * 订阅列表页面内容
 *
 * @param contentPadding 页面内容边距
 * @param subscriptions 订阅列表，包含启用状态
 * @param onOpenSubsDetail 订阅详情入口回调
 * @param onToggleEnable 订阅启用状态切换回调
 * @author Joker.X
 */
@Composable
private fun RuleSubsContent(
    contentPadding: PaddingValues,
    subscriptions: List<RuleSubsViewEntry>,
    onOpenSubsDetail: (Long) -> Unit = {},
    onEditSubs: (Long) -> Unit = {},
    onShareSubs: (Long) -> Unit = {},
    onUpdateSubs: (Long) -> Unit = {},
    onDeleteSubs: (Long) -> Unit = {},
    onToggleEnable: (Long, Boolean) -> Unit = { _, _ -> },
    updatableVersions: Map<Long, Int> = emptyMap(),
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        items(subscriptions, key = { it.subsItem.id }) { entry ->
            // 卡片主体进入订阅详情，订阅级操作收进滑动菜单，不占用行尾空间。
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

/**
 * 订阅列表页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSubsPreview(
    // 订阅列表输入覆盖正常列表与空列表两种状态。
    @PreviewParameter(RuleSubsListPreviewParameterProvider::class) subscriptions: List<RuleSubsViewEntry>,
) {
    AppTheme {
        RuleSubsScreen(subscriptions = subscriptions)
    }
}

/**
 * 订阅列表页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSubsPreviewDark(
    // 订阅列表输入覆盖正常列表与空列表两种状态。
    @PreviewParameter(RuleSubsListPreviewParameterProvider::class) subscriptions: List<RuleSubsViewEntry>,
) {
    AppTheme(darkTheme = true) {
        RuleSubsScreen(subscriptions = subscriptions)
    }
}