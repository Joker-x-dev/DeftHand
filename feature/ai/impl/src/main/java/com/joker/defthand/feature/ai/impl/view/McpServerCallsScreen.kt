package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.preview.McpServerHostPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import com.joker.defthand.feature.ai.impl.state.McpServerCallsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServerCallsViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 本地 MCP 服务调用记录页路由入口。
 *
 * 收集页面阶段与最近 24 小时调用记录；回到页面时重新读取记录，使时间窗口随当前时间刷新。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun McpServerCallsRoute(
    viewModel: McpServerCallsViewModel = hiltViewModel(),
) {
    // 页面阶段：加载中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 最近 24 小时内的调用记录，按时间倒序。
    val calls by viewModel.calls.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    McpServerCallsScreen(
        uiState = uiState,
        calls = calls,
        onRetry = viewModel::retry,
    )
}

/**
 * 本地 MCP 服务调用记录页骨架。
 *
 * 阶段分支由 [uiState] 驱动；空记录列表属于就绪阶段，由内容区展示最近 24 小时无调用的说明。
 *
 * @param uiState 页面阶段
 * @param calls 最近 24 小时内的调用记录
 * @param nowMs 当前时间毫秒数，用于相对日期展示
 * @param onRetry 读取失败后的重试回调
 * @author Joker.X
 */
@Composable
internal fun McpServerCallsScreen(
    uiState: McpServerCallsUiState = McpServerCallsUiState.Loading,
    calls: List<McpServerCallRecord> = emptyList(),
    nowMs: Long = System.currentTimeMillis(),
    onRetry: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.mcp_host_calls),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            McpServerCallsUiState.Loading -> PageLoading()
            McpServerCallsUiState.Error -> EmptyError(onRetryClick = onRetry)
            McpServerCallsUiState.Success -> McpServerCallsContent(
                contentPadding = paddingValues,
                calls = calls,
                nowMs = nowMs,
            )
        }
    }
}

/**
 * 本地 MCP 服务调用记录页内容。
 *
 * 每条记录只展示工具名、发生时间、客户端名称、结果与耗时；记录为空时展示空态行。
 *
 * @param contentPadding 页面安全区边距
 * @param calls 最近 24 小时内的调用记录
 * @param nowMs 当前时间毫秒数
 * @author Joker.X
 */
@Composable
private fun McpServerCallsContent(
    contentPadding: PaddingValues,
    calls: List<McpServerCallRecord>,
    nowMs: Long,
) {
    val okLabel = stringResource(AiImplRes.string.mcp_host_call_ok)
    val errorLabel = stringResource(AiImplRes.string.mcp_host_call_error)
    val rowKeys = remember(calls) { mcpCallRowKeys(calls) }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (calls.isEmpty()) {
            animatedPageItem(key = "mcp-calls-empty") {
                AppCard {
                    AppBasicComponent(title = stringResource(AiImplRes.string.mcp_host_calls_empty))
                }
            }
        } else {
            // 记录按可见范围组合，避免一次格式化整天的调用时间和摘要。
            itemsIndexed(calls, key = { index, _ -> rowKeys[index] }) { _, call ->
                AppCard(modifier = Modifier.animateItem()) {
                    AppBasicComponent(
                        title = call.toolName,
                        summary = stringResource(
                            AiImplRes.string.mcp_host_call_summary,
                            formatCallTimestamp(call.atEpochMs, nowMs),
                            call.clientName,
                            if (call.ok) okLabel else call.code ?: errorLabel,
                            call.durationMs.toInt(),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 同内容调用按出现次数区分，插入其他调用时保留原有行状态。
 * @param calls 按展示顺序排列的调用记录
 * @return 与记录一一对应的可保存行键
 */
internal fun mcpCallRowKeys(calls: List<McpServerCallRecord>): List<String> {
    val occurrences = mutableMapOf<McpServerCallRecord, Int>()
    return calls.map { call ->
        val ordinal = occurrences[call] ?: 0
        occurrences[call] = ordinal + 1
        // 对可变长度字段编码长度，避免名称或错误码包含分隔符时发生冲突。
        with(call) {
            "$atEpochMs:$durationMs:$ok:${toolName.length}:$toolName:${clientName.length}:$clientName:" +
                "${code?.length}:$code:$ordinal"
        }
    }
}

/**
 * 按当前时间格式化调用时间：当天与昨天使用相对日期，其余使用月日与时分。
 *
 * @param epochMs 调用时间毫秒数
 * @param nowMs 当前时间毫秒数
 * @return 展示文本
 */
@Composable
private fun formatCallTimestamp(epochMs: Long, nowMs: Long): String {
    val zone = ZoneId.systemDefault()
    val nowDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val target = Instant.ofEpochMilli(epochMs).atZone(zone)
    val time = target.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (target.toLocalDate()) {
        nowDate -> stringResource(AiImplRes.string.mcp_host_calls_time_today, time)
        nowDate.minusDays(1) -> stringResource(AiImplRes.string.mcp_host_calls_time_yesterday, time)
        else -> stringResource(
            AiImplRes.string.mcp_host_calls_time_date,
            target.monthValue,
            target.dayOfMonth,
            time,
        )
    }
}

/** 调用记录页浅色预览：成功与被拒绝两条记录，覆盖手机、折叠屏与平板。 */
@ScreenPreviewMultiDevice
@Composable
private fun McpServerCallsScreenPreview() {
    AppTheme {
        McpServerCallsScreen(
            uiState = McpServerCallsUiState.Success,
            calls = McpServerHostPreviewData.recentCalls,
            nowMs = McpServerHostPreviewData.NOW_MS,
        )
    }
}

/** 调用记录页深色预览：成功与被拒绝两条记录，覆盖手机、折叠屏与平板。 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun McpServerCallsScreenDarkPreview() {
    AppTheme(darkTheme = true) {
        McpServerCallsScreen(
            uiState = McpServerCallsUiState.Success,
            calls = McpServerHostPreviewData.recentCalls,
            nowMs = McpServerHostPreviewData.NOW_MS,
        )
    }
}

/** 调用记录页浅色预览：最近 24 小时没有调用。 */
@ScreenPreview
@Composable
private fun McpServerCallsScreenEmptyPreview() {
    AppTheme {
        McpServerCallsScreen(
            uiState = McpServerCallsUiState.Success,
            calls = emptyList(),
            nowMs = McpServerHostPreviewData.NOW_MS,
        )
    }
}

/** 调用记录页深色预览：最近 24 小时没有调用。 */
@ScreenPreviewDark
@Composable
private fun McpServerCallsScreenEmptyDarkPreview() {
    AppTheme(darkTheme = true) {
        McpServerCallsScreen(
            uiState = McpServerCallsUiState.Success,
            calls = emptyList(),
            nowMs = McpServerHostPreviewData.NOW_MS,
        )
    }
}

/** 调用记录页浅色预览：加载中阶段。 */
@ScreenPreview
@Composable
private fun McpServerCallsScreenLoadingPreview() {
    AppTheme {
        McpServerCallsScreen(uiState = McpServerCallsUiState.Loading)
    }
}

/** 调用记录页浅色预览：读取失败阶段。 */
@ScreenPreview
@Composable
private fun McpServerCallsScreenErrorPreview() {
    AppTheme {
        McpServerCallsScreen(uiState = McpServerCallsUiState.Error)
    }
}
