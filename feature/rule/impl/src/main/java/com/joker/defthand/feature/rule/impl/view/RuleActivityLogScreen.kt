package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.feature.rule.api.model.RuleActivityLogRow
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.foundation.util.time.TimeUtils
import com.joker.defthand.feature.rule.impl.viewmodel.RuleActivityLogViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 界面日志页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleActivityLogRoute(
    viewModel: RuleActivityLogViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 界面切换记录，按时间倒序。
    val records by viewModel.listData.collectAsState()
    // 对话框文案在组合期解析，保证随配置变化更新。
    val clearText = stringResource(RuleRes.string.rule_activity_log_clear)
    val clearSummary = stringResource(RuleRes.string.rule_activity_log_clear_summary)
    val cancelText = stringResource(CoreRes.string.action_cancel)

    RuleActivityLogScreen(
        listState = listState,
        records = records,
        loggingEnabled = viewModel.loggingEnabled.collectAsState().value,
        onToggleLogging = viewModel::onToggleLogging,
        onRetry = viewModel::retryRequest,
        onClearAll = {
            // 清空不可恢复，先让用户确认一次。
            AppDialogState.confirm(
                title = clearText,
                summary = clearSummary,
                confirmText = clearText,
                cancelText = cancelText,
                onConfirm = viewModel::onClearAll,
            )
        },
    )
}

/**
 * 界面日志页面骨架
 *
 * @param listState 列表加载状态
 * @param records 界面切换记录列表
 * @param loggingEnabled 是否正在记录界面切换日志
 * @param onRetry 重试回调
 * @param onToggleLogging 记录开关切换回调
 * @param onClearAll 清空记录回调
 * @author Joker.X
 */
@Composable
fun RuleActivityLogScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    records: List<RuleActivityLogRow> = emptyList(),
    loggingEnabled: Boolean = true,
    onRetry: () -> Unit = {},
    onToggleLogging: () -> Unit = {},
    onClearAll: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_activity_log_title),
        onBackClick = { navigateBack() },
        topBarActions = {
            if (records.isNotEmpty()) {
                AppIconButton(onClick = onClearAll) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = stringResource(RuleRes.string.rule_activity_log_clear),
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 列表铺满内容区并自行消费 Scaffold 内边距，内容才会滚动到顶部栏下方并触发模糊；
        // 记录开关作为首个列表项，缺省状态下由 customLoading / customEmpty 保持可见
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
            customLoading = {
                ActivityLogStatePlaceholder(paddingValues, loggingEnabled, onToggleLogging) {
                    PageLoading()
                }
            },
            customEmpty = {
                ActivityLogStatePlaceholder(paddingValues, loggingEnabled, onToggleLogging) {
                    EmptyData(onRetryClick = onRetry)
                }
            },
        ) {
            RuleActivityLogContent(
                contentPadding = paddingValues,
                loggingEnabled = loggingEnabled,
                onToggleLogging = onToggleLogging,
                records = records,
            )
        }
    }
}

/**
 * 界面日志页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param loggingEnabled 是否正在记录界面切换日志
 * @param onToggleLogging 记录开关切换回调
 * @param records 界面切换记录列表
 * @author Joker.X
 */
@Composable
private fun RuleActivityLogContent(
    contentPadding: PaddingValues,
    loggingEnabled: Boolean,
    onToggleLogging: () -> Unit,
    records: List<RuleActivityLogRow>,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "activity-log-switch") {
            ActivityLogSwitchCard(loggingEnabled, onToggleLogging)
        }
        // 每个记录作为独立列表项，保留 LazyColumn 回收效果
        items(records, key = { it.id }) { record ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = record.appName,
                    summary = record.activityId ?: stringResource(RuleRes.string.rule_activity_log_unknown),
                    endActions = {
                        AppText(
                            text = TimeUtils.formatDateTime(record.ctime),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceVariantSummary,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 界面日志页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleActivityLogPreview() {
    AppTheme {
        RuleActivityLogScreen(
            records = listOf(
                RuleActivityLogRow(
                    id = 1,
                    appId = "com.example.app",
                    appName = "示例应用",
                    activityId = "com.example.app.MainActivity",
                    ctime = System.currentTimeMillis(),
                ),
            ),
        )
    }
}

/**
 * 界面日志页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleActivityLogPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleActivityLogScreen(listState = BaseDbListUiState.Empty)
    }
}

/**
 * 界面切换日志记录开关卡片
 *
 * @param loggingEnabled 是否正在记录
 * @param onToggleLogging 开关切换回调
 * @author Joker.X
 */
@Composable
private fun ActivityLogSwitchCard(loggingEnabled: Boolean, onToggleLogging: () -> Unit) {
    // 横向留白由 MiuixPageLazyColumn 统一提供，这里不再叠加，保证与记录卡片左对齐
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppSwitchPreference(
            title = stringResource(RuleRes.string.rule_activity_log_enabled),
            summary = stringResource(RuleRes.string.rule_activity_log_enabled_summary),
            checked = loggingEnabled,
            onCheckedChange = { onToggleLogging() },
        )
    }
}

/**
 * 缺省状态下的开关与占位容器
 *
 * @param padding Scaffold 内容边距
 * @param loggingEnabled 是否正在记录
 * @param onToggleLogging 开关切换回调
 * @param stateContent 缺省状态内容
 * @author Joker.X
 */
@Composable
private fun ActivityLogStatePlaceholder(
    padding: PaddingValues,
    loggingEnabled: Boolean,
    onToggleLogging: () -> Unit,
    stateContent: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            // 缺省分支不走列表，横向留白需要自行补齐才能与记录卡片对齐
            .padding(horizontal = SpaceHorizontalMedium),
    ) {
        ActivityLogSwitchCard(loggingEnabled, onToggleLogging)
        stateContent()
    }
}
