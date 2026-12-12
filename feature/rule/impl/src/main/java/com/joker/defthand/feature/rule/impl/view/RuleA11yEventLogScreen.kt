package com.joker.defthand.feature.rule.impl.view

import android.view.accessibility.AccessibilityEvent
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
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogRow
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.foundation.util.time.TimeUtils
import com.joker.defthand.feature.rule.impl.viewmodel.RuleA11yEventLogViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 无障碍事件日志页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleA11yEventLogRoute(
    viewModel: RuleA11yEventLogViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 事件记录，按时间倒序。
    val records by viewModel.listData.collectAsState()
    // 事件记录开关是否开启。
    val loggingEnabled by viewModel.loggingEnabled.collectAsState()
    // 清空不可恢复，对话框文案在组合期解析。
    val clearText = stringResource(RuleRes.string.rule_a11y_event_log_clear)
    val clearSummary = stringResource(RuleRes.string.rule_a11y_event_log_clear_summary)
    val cancelText = stringResource(CoreRes.string.action_cancel)

    RuleA11yEventLogScreen(
        listState = listState,
        records = records,
        loggingEnabled = loggingEnabled,
        onRetry = viewModel::retryRequest,
        onToggleLogging = viewModel::onToggleLogging,
        onClearAll = {
            AppDialogState.confirm(
                title = clearText,
                summary = clearSummary,
                confirmText = clearText,
                cancelText = cancelText,
                onConfirm = viewModel::onClear,
            )
        },
    )
}

/**
 * 无障碍事件日志页面骨架
 *
 * 顶部提供清空入口；内容区固定展示记录开关，其下为事件列表，缺省状态由数据库列表容器统一处理。
 *
 * @param listState 列表加载状态
 * @param records 事件记录列表
 * @param loggingEnabled 事件记录开关是否开启
 * @param onRetry 重试回调
 * @param onToggleLogging 记录开关回调
 * @param onClearAll 清空记录回调
 * @author Joker.X
 */
@Composable
fun RuleA11yEventLogScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    records: List<RuleA11yEventLogRow> = emptyList(),
    loggingEnabled: Boolean = false,
    onRetry: () -> Unit = {},
    onToggleLogging: () -> Unit = {},
    onClearAll: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_a11y_event_log_title),
        subtitle = stringResource(RuleRes.string.rule_a11y_event_log_subtitle),
        onBackClick = { navigateBack() },
        topBarActions = {
            if (records.isNotEmpty()) {
                AppIconButton(onClick = onClearAll) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = stringResource(RuleRes.string.rule_a11y_event_log_clear),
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
                A11yEventLogStatePlaceholder(paddingValues, loggingEnabled, onToggleLogging) {
                    PageLoading()
                }
            },
            customEmpty = {
                A11yEventLogStatePlaceholder(paddingValues, loggingEnabled, onToggleLogging) {
                    EmptyData(onRetryClick = onRetry)
                }
            },
        ) {
            RuleA11yEventLogContent(
                contentPadding = paddingValues,
                loggingEnabled = loggingEnabled,
                onToggleLogging = onToggleLogging,
                records = records,
            )
        }
    }
}

/**
 * 记录开关卡片
 *
 * @param loggingEnabled 是否正在记录
 * @param onToggleLogging 开关切换回调
 * @author Joker.X
 */
@Composable
private fun A11yEventLogSwitchCard(loggingEnabled: Boolean, onToggleLogging: () -> Unit) {
    // 横向留白由 MiuixPageLazyColumn 统一提供，这里不再叠加，保证与记录卡片左对齐
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppSwitchPreference(
            title = stringResource(RuleRes.string.rule_a11y_event_log_enabled),
            summary = stringResource(RuleRes.string.rule_a11y_event_log_enabled_summary),
            checked = loggingEnabled,
            onCheckedChange = { onToggleLogging() },
        )
    }
}

/**
 * 缺省状态下的开关与占位容器
 *
 * 记录开关在加载中与空数据下都要保持可用，因此先按 Scaffold 内边距摆放开关，
 * 再在其下方渲染对应的缺省内容。
 *
 * @param padding Scaffold 内容边距
 * @param loggingEnabled 是否正在记录
 * @param onToggleLogging 开关切换回调
 * @param stateContent 缺省状态内容
 * @author Joker.X
 */
@Composable
private fun A11yEventLogStatePlaceholder(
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
        A11yEventLogSwitchCard(loggingEnabled, onToggleLogging)
        stateContent()
    }
}

/**
 * 无障碍事件日志页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param loggingEnabled 是否正在记录
 * @param onToggleLogging 开关切换回调
 * @param records 事件记录列表
 * @author Joker.X
 */
@Composable
private fun RuleA11yEventLogContent(
    contentPadding: PaddingValues,
    loggingEnabled: Boolean,
    onToggleLogging: () -> Unit,
    records: List<RuleA11yEventLogRow>,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "a11y-event-log-switch") {
            A11yEventLogSwitchCard(loggingEnabled, onToggleLogging)
        }
        // 每条事件作为独立列表项，保留 LazyColumn 回收效果
        items(records, key = { it.id }) { record ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                RuleA11yEventLogItem(record = record)
            }
        }
    }
}

/**
 * 单条事件记录
 *
 * 主标题为事件类型，副标题为应用、类名与文本，右侧为时间。
 *
 * @param record 事件记录
 * @author Joker.X
 */
@Composable
private fun RuleA11yEventLogItem(record: RuleA11yEventLogRow) {
    AppBasicComponent(
        // 去掉统一前缀，避免事件名过长导致标题折行
        title = AccessibilityEvent.eventTypeToString(record.eventType).removePrefix("TYPE_"),
        summary = buildString {
            append(record.appName)
            record.className?.substringAfterLast('.')?.let { append(" · ").append(it) }
            record.text?.let { append(" · ").append(it) }
        },
        endActions = {
            AppText(
                text = TimeUtils.formatDateTime(record.ctime),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
            )
        },
    )
}

/**
 * 无障碍事件日志页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleA11yEventLogPreview() {
    AppTheme {
        RuleA11yEventLogScreen(
            records = listOf(
                RuleA11yEventLogRow(
                    id = 1,
                    eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                    appName = "设置",
                    className = "android.widget.FrameLayout",
                    text = "通知",
                    ctime = System.currentTimeMillis(),
                ),
            ),
            loggingEnabled = true,
        )
    }
}

/**
 * 无障碍事件日志页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleA11yEventLogPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleA11yEventLogScreen(listState = BaseDbListUiState.Loading)
    }
}
