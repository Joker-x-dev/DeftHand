package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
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
import com.joker.defthand.feature.rule.api.model.TriggerRecordRow
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.foundation.util.time.TimeUtils
import com.joker.defthand.feature.rule.api.preview.TriggerRecordPreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleTriggerViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 触发记录页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleTriggerRoute(
    viewModel: RuleTriggerViewModel = hiltViewModel(),
) {
    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 触发记录，按时间倒序。
    val records by viewModel.listData.collectAsState()
    // 对话框文案在组合期解析，保证随配置变化更新。
    val clearText = stringResource(RuleRes.string.rule_trigger_clear)
    val clearSummary = stringResource(RuleRes.string.rule_trigger_clear_summary)
    val cancelText = stringResource(CoreRes.string.action_cancel)

    RuleTriggerScreen(
        listState = listState,
        records = records,
        onRetry = viewModel::retryRequest,
        // 点击记录进入该应用的规则组配置页，并定位到触发的那条规则组
        onOpenRecord = { record ->
            RuleNavigator.toRuleAppConfig(
                appId = record.appId,
                focusSubsId = record.subsId,
                focusGroupKey = record.groupKey,
                focusGlobal = record.global,
            )
        },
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
 * 触发记录页面骨架
 *
 * @param listState 列表加载状态
 * @param records 触发记录列表
 * @param onRetry 重试回调
 * @param onOpenRecord 记录条目点击回调
 * @param onClearAll 清空记录回调
 * @author Joker.X
 */
@Composable
fun RuleTriggerScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    records: List<TriggerRecordRow> = emptyList(),
    onRetry: () -> Unit = {},
    onOpenRecord: (TriggerRecordRow) -> Unit = {},
    onClearAll: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_trigger_title),
        onBackClick = { navigateBack() },
        // 有记录时才提供清空入口。
        topBarActions = {
            if (records.isNotEmpty()) {
                AppIconButton(onClick = onClearAll) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = stringResource(RuleRes.string.rule_trigger_clear),
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理，成功分支交给内容层。
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
        ) {
            RuleTriggerContent(
                contentPadding = paddingValues,
                records = records,
                onOpenRecord = onOpenRecord,
            )
        }
    }
}

/**
 * 触发记录页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param records 触发记录列表
 * @param onOpenRecord 记录条目点击回调
 * @author Joker.X
 */
@Composable
private fun RuleTriggerContent(
    contentPadding: PaddingValues,
    records: List<TriggerRecordRow>,
    onOpenRecord: (TriggerRecordRow) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 每个记录作为独立列表项，保留 LazyColumn 回收效果
        items(records, key = { it.id }) { record ->
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = record.groupName,
                    summary = listOfNotNull(record.appName, record.ruleName)
                        .joinToString(" · "),
                    containerTransform = true,
                    onClick = { onOpenRecord(record) },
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
 * 触发记录页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleTriggerPreview(
    // 记录列表覆盖多条、单条与空列表三种输入，并由列表内容驱动成功态与空态分支。
    @PreviewParameter(TriggerRecordPreviewParameterProvider::class) records: List<TriggerRecordRow>,
) {
    AppTheme {
        RuleTriggerScreen(
            listState = if (records.isEmpty()) BaseDbListUiState.Empty else BaseDbListUiState.Success,
            records = records,
        )
    }
}

/**
 * 触发记录页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleTriggerPreviewDark(
    // 记录列表覆盖多条、单条与空列表三种输入，并由列表内容驱动成功态与空态分支。
    @PreviewParameter(TriggerRecordPreviewParameterProvider::class) records: List<TriggerRecordRow>,
) {
    AppTheme(darkTheme = true) {
        RuleTriggerScreen(
            listState = if (records.isEmpty()) BaseDbListUiState.Empty else BaseDbListUiState.Success,
            records = records,
        )
    }
}
