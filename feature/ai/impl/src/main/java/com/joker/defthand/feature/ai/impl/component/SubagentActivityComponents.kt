package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentUsageSnapshot
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import kotlinx.coroutines.launch

/**
 * 子智能体交互回调集合。
 *
 * @param onOpen 打开某个子智能体的详情弹层
 * @param onStop 停止某个运行中的子智能体
 * @param loadFull 从会话存储读取完整步骤与汇报，读取失败或不可用时返回 null
 */
internal data class SubagentUiActions(
    val onOpen: (SubagentActivitySnapshot) -> Unit = {},
    val onStop: (SubagentActivitySnapshot) -> Unit = {},
    val loadFull: suspend (SubagentActivitySnapshot) -> SubagentActivitySnapshot? = { null },
)

/** 子智能体交互回调的局部提供者，时间线各层从同一入口读取，避免逐层透传参数。 */
internal val LocalSubagentUiActions = staticCompositionLocalOf { SubagentUiActions() }

/**
 * 从工具活动解析子智能体快照。
 *
 * 优先解码执行器写入命令字段的终态或实时快照；命令缺失或损坏时按工具活动状态构造最小快照。
 *
 * @param activity 工具活动
 * @return 子智能体快照，非子智能体工具时为 null
 */
internal fun subagentSnapshotOf(activity: AiToolActivity): SubagentActivitySnapshot? {
    if (activity.toolName != com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames.SUBAGENT) {
        return null
    }
    SubagentActivitySnapshot.decode(activity.command)?.let { snapshot -> return snapshot }
    val fallbackStatus = when (activity.state) {
        com.joker.defthand.feature.ai.impl.model.AiToolState.RUNNING,
        com.joker.defthand.feature.ai.impl.model.AiToolState.WAITING_APPROVAL,
        -> SubagentActivitySnapshot.STATUS_RUNNING

        com.joker.defthand.feature.ai.impl.model.AiToolState.FAILED -> SubagentActivitySnapshot.STATUS_FAILED
        com.joker.defthand.feature.ai.impl.model.AiToolState.UNKNOWN -> SubagentActivitySnapshot.STATUS_CANCELLED
        com.joker.defthand.feature.ai.impl.model.AiToolState.SUCCEEDED -> SubagentActivitySnapshot.STATUS_COMPLETED
    }
    return SubagentActivitySnapshot(
        subagentType = SubagentActivitySnapshot.DEFAULT_MODE_LABEL,
        description = activity.argsPreview.takeIf { it.isNotBlank() } ?: activity.summary.take(120),
        status = fallbackStatus,
        output = activity.rawResult.takeIf { it.isNotBlank() } ?: activity.summary,
    )
}

/**
 * 计算子智能体模式标签的本地化文本。
 *
 * @param snapshot 子智能体快照
 * @return 模式标签
 */
@Composable
internal fun subagentModeLabel(snapshot: SubagentActivitySnapshot): String = when {
    snapshot.forked && snapshot.readonly -> stringResource(ImplRes.string.ai_subagent_mode_fork_readonly)
    snapshot.forked -> stringResource(ImplRes.string.ai_subagent_mode_fork)
    snapshot.readonly -> stringResource(ImplRes.string.ai_subagent_mode_readonly)
    else -> stringResource(ImplRes.string.ai_subagent_mode_general)
}

/**
 * 计算子智能体状态标签的本地化文本。
 *
 * @param snapshot 子智能体快照
 * @return 状态标签，进行中带省略号
 */
@Composable
internal fun subagentStatusLabel(snapshot: SubagentActivitySnapshot): String = when (snapshot.status) {
    SubagentActivitySnapshot.STATUS_QUEUED -> stringResource(ImplRes.string.ai_subagent_status_queued)
    SubagentActivitySnapshot.STATUS_RUNNING -> stringResource(ImplRes.string.ai_subagent_status_running)
    SubagentActivitySnapshot.STATUS_COMPLETED -> stringResource(ImplRes.string.ai_subagent_status_completed)
    SubagentActivitySnapshot.STATUS_CANCELLED -> stringResource(ImplRes.string.ai_subagent_status_stopped)
    else -> stringResource(ImplRes.string.ai_subagent_status_incomplete)
}

/**
 * 子智能体失败状态的兜底原因文本。
 *
 * @param snapshot 子智能体快照
 * @return 失败原因
 */
@Composable
private fun subagentStatusDetail(snapshot: SubagentActivitySnapshot): String? = when (snapshot.status) {
    SubagentActivitySnapshot.STATUS_FAILED -> snapshot.error
        ?: stringResource(ImplRes.string.ai_subagent_status_incomplete)

    SubagentActivitySnapshot.STATUS_CANCELLED -> snapshot.error
        ?: stringResource(ImplRes.string.ai_subagent_status_stopped)

    else -> null
}

/**
 * 计算子智能体状态色。
 *
 * @param snapshot 子智能体快照
 * @return 状态色令牌
 */
@Composable
private fun subagentTint(snapshot: SubagentActivitySnapshot): Color = when (snapshot.status) {
    SubagentActivitySnapshot.STATUS_FAILED -> AppColors.error
    SubagentActivitySnapshot.STATUS_COMPLETED -> AppColors.success
    SubagentActivitySnapshot.STATUS_CANCELLED -> AppColors.onSurfaceVariantSummary
    SubagentActivitySnapshot.STATUS_QUEUED -> AppColors.onSurfaceVariantSummary
    else -> AppColors.primary
}

/**
 * 时间线中的单个子智能体节点卡片。
 *
 * 运行中显示当前动作与停止按钮，终态显示结果摘要与工具调用次数；点击卡片打开详情弹层。
 *
 * @param activity 子智能体工具活动
 * @param modifier 修饰符
 */
@Composable
internal fun SubagentActivityCard(
    activity: AiToolActivity,
    modifier: Modifier = Modifier,
) {
    val snapshot = subagentSnapshotOf(activity) ?: return
    val actions = LocalSubagentUiActions.current
    SubagentActivityCardContent(
        snapshot = snapshot,
        onOpen = { actions.onOpen(snapshot) },
        onStop = { actions.onStop(snapshot) },
        modifier = modifier,
    )
}

/**
 * 子智能体节点卡片内容，可直接用于预览与分组列表。
 *
 * @param snapshot 子智能体快照
 * @param onOpen 查看详情回调
 * @param onStop 停止回调
 * @param modifier 修饰符
 * @param showContainer 是否绘制独立卡片底色
 */
@Composable
internal fun SubagentActivityCardContent(
    snapshot: SubagentActivitySnapshot,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    showContainer: Boolean = true,
) {
    val tint = subagentTint(snapshot)
    val active = snapshot.isActive
    val detail = subagentStatusDetail(snapshot)
    val actionLine = when {
        detail != null -> detail
        snapshot.isActive -> snapshot.currentAction.takeIf { it.isNotBlank() } ?: when (snapshot.status) {
            SubagentActivitySnapshot.STATUS_QUEUED -> stringResource(ImplRes.string.ai_subagent_status_queued)
            else -> ""
        }
        snapshot.output.isNotBlank() -> snapshot.output.lineSequence().firstOrNull().orEmpty().take(120)
        else -> ""
    }
    val cardContent: @Composable () -> Unit = {
        SubagentActivityCardBody(
            snapshot = snapshot,
            active = active,
            tint = tint,
            detail = detail,
            actionLine = actionLine,
            onOpen = onOpen,
            onStop = onStop,
        )
    }
    if (showContainer) {
        // 时间线内的子智能体卡片与正文共用气泡水平边界，避免二次缩进挤压窄屏标题。
        AppCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = SpaceVerticalXSmall),
            cornerRadius = RadiusLarge,
            insideMargin = PaddingValues(SpacePaddingMedium),
        ) {
            cardContent()
        }
    } else {
        AppColumn(modifier = modifier.fillMaxWidth()) { cardContent() }
    }
}

/**
 * 子智能体节点卡片的正文内容。
 *
 * @param snapshot 子智能体快照
 * @param active 是否处于排队或运行中
 * @param tint 状态色令牌
 * @param detail 失败或停止说明
 * @param actionLine 当前动作或结果摘要
 * @param onOpen 查看详情回调
 * @param onStop 停止回调
 */
@Composable
private fun SubagentActivityCardBody(
    snapshot: SubagentActivitySnapshot,
    active: Boolean,
    tint: Color,
    detail: String?,
    actionLine: String,
    onOpen: () -> Unit,
    onStop: () -> Unit,
) {
    val statusTone = when (snapshot.status) {
        SubagentActivitySnapshot.STATUS_FAILED -> AppTagTone.DANGER
        SubagentActivitySnapshot.STATUS_COMPLETED -> AppTagTone.SUCCESS
        SubagentActivitySnapshot.STATUS_RUNNING -> AppTagTone.PRIMARY
        else -> AppTagTone.NEUTRAL
    }
    // 失败状态采用实底错误色与前景反色，保证深浅主题下标签文字保持高对比度。
    val failedStatus = snapshot.status == SubagentActivitySnapshot.STATUS_FAILED
    val statusContainer = if (failedStatus) AppColors.error else null
    val statusContent = if (failedStatus) AppColors.onError else null
    AppColumn {
        AppRow(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommonIcon(
                painter = painterResource(ImplRes.drawable.ic_tabler_ai_agent),
                contentDescription = null,
                size = SizeIconCompact,
                tint = tint,
            )
            HS()
            AppColumn(modifier = Modifier.weight(1f), fillMaxWidth = false) {
                AppText(
                    text = snapshot.description.ifBlank { snapshot.subagentId.ifBlank { stringResource(ImplRes.string.ai_subagent_title) } },
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AppText(
                    text = buildString {
                        append(subagentModeLabel(snapshot))
                        if (snapshot.toolStepCount > 0) {
                            append(" · ")
                            append(stringResource(ImplRes.string.ai_subagent_steps_executed, snapshot.toolStepCount))
                        }
                    },
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_chevron_right),
                contentDescription = stringResource(ImplRes.string.ai_subagent_view_details),
                size = SizeIconCompact,
                tint = AppColors.onSurfaceVariantSummary,
            )
        }
        if (active) {
            // 运行中状态与停止入口独占一行，当前动作另起一行占满宽度，窄屏下正文不再被按钮挤压。
            AppRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = SpaceHorizontalXLarge, top = SpaceVerticalSmall),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTag(
                    text = subagentStatusLabel(snapshot),
                    containerColor = statusContainer,
                    contentColor = statusContent,
                    tone = statusTone,
                )
                Spacer(modifier = Modifier.weight(1f))
                AppTextButton(
                    text = stringResource(ImplRes.string.ai_subagent_action_stop),
                    onClick = onStop,
                    tone = AppTextButtonTone.BORDERLESS,
                    modifier = Modifier.widthIn(min = SpaceHorizontalLarge),
                )
            }
            if (actionLine.isNotBlank()) {
                AppText(
                    text = actionLine,
                    level = AppTextLevel.CAPTION,
                    color = if (detail != null) AppColors.error else AppColors.onSurfaceVariantSummary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = SpaceHorizontalXLarge, end = SpaceHorizontalSmall),
                )
            }
        } else {
            // 终态保留一行状态标签与结果摘要，降低长列表中已结束过程的视觉占比。
            AppRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = SpaceHorizontalXLarge, top = SpaceVerticalSmall),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTag(
                    text = subagentStatusLabel(snapshot),
                    containerColor = statusContainer,
                    contentColor = statusContent,
                    tone = statusTone,
                )
                if (actionLine.isNotBlank()) {
                    AppText(
                        text = actionLine,
                        level = AppTextLevel.LABEL,
                        color = if (detail != null) AppColors.error else AppColors.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 连续并行子智能体调用的分组卡片。
 *
 * 任一同组调用仍在运行时默认展开并显示运行中数量，全部结束后默认收起为一行汇总。
 *
 * @param activities 连续的子智能体工具活动
 * @param modifier 修饰符
 */
@Composable
internal fun SubagentActivityGroupCard(
    activities: List<AiToolActivity>,
    modifier: Modifier = Modifier,
) {
    val snapshots = activities.mapNotNull { activity -> subagentSnapshotOf(activity) }
    if (snapshots.isEmpty()) return
    val actions = LocalSubagentUiActions.current
    val activeCount = snapshots.count { snapshot -> snapshot.isActive }
    var manualExpanded by remember(activities.firstOrNull()?.key) { mutableStateOf<Boolean?>(null) }
    val expanded = manualExpanded ?: (activeCount > 0)
    val title = if (activeCount > 0) {
        stringResource(ImplRes.string.ai_subagent_group_running, snapshots.size)
    } else {
        stringResource(ImplRes.string.ai_subagent_group_completed, snapshots.size)
    }
    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = SpaceVerticalXSmall),
        cornerRadius = RadiusLarge,
        insideMargin = PaddingValues(SpacePaddingMedium),
    ) {
        AppRow(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { manualExpanded = !expanded },
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommonIcon(
                painter = painterResource(ImplRes.drawable.ic_tabler_users),
                contentDescription = null,
                size = SizeIconCompact,
                tint = if (activeCount > 0) AppColors.primary else AppColors.onSurfaceVariantSummary,
            )
            AppText(
                text = title,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (activeCount > 0) {
                AppTag(
                    text = stringResource(ImplRes.string.ai_subagent_group_active_count, activeCount),
                    tone = AppTagTone.PRIMARY,
                )
            }
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_chevron_right),
                contentDescription = stringResource(
                    if (expanded) {
                        ImplRes.string.ai_chat_thinking_collapse
                    } else {
                        ImplRes.string.ai_chat_thinking_expand
                    },
                ),
                size = SizeIconCompact,
                tint = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.rotate(if (expanded) 90f else 0f),
            )
        }
        if (expanded) {
            AppColumn(
                modifier = Modifier.padding(top = SpaceVerticalSmall),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            ) {
                snapshots.forEach { snapshot ->
                    SubagentActivityCardContent(
                        snapshot = snapshot,
                        onOpen = { actions.onOpen(snapshot) },
                        onStop = { actions.onStop(snapshot) },
                        showContainer = false,
                    )
                }
            }
        }
    }
}

/**
 * 子智能体详情弹层入口。
 */
internal object SubagentDetailSheet {

    /**
     * 打开详情弹层；终态记录会从会话存储加载未折叠步骤与完整汇报，加载失败时展示已携带的最近快照。
     *
     * @param initial 点击时的时间线快照
     * @param loadFull 完整记录读取入口
     * @param onStop 停止回调
     */
    fun show(
        initial: SubagentActivitySnapshot,
        loadFull: suspend (SubagentActivitySnapshot) -> SubagentActivitySnapshot?,
        onStop: (SubagentActivitySnapshot) -> Unit,
    ) {
        AppBottomSheetState.showContent(
            content = {
                SubagentDetailsSheetContent(
                    initial = initial,
                    loadFull = loadFull,
                    onStop = onStop,
                )
            },
            title = AppBottomSheetState.resolveString(ImplRes.string.ai_subagent_details_title),
            onDismissRequest = { AppBottomSheetState.hide() },
            options = AppSheetOptions(insideMargin = DpSize.Zero),
        )
    }
}

/**
 * 详情弹层内容：加载完整记录并展示当前状态。
 *
 * @param initial 初始快照
 * @param loadFull 完整记录读取入口
 * @param onStop 停止回调
 */
@Composable
private fun SubagentDetailsSheetContent(
    initial: SubagentActivitySnapshot,
    loadFull: suspend (SubagentActivitySnapshot) -> SubagentActivitySnapshot?,
    onStop: (SubagentActivitySnapshot) -> Unit,
) {
    var snapshot by remember(initial) { mutableStateOf(initial) }
    var loading by remember(initial) { mutableStateOf(!initial.isActive) }
    var fullLoaded by remember(initial) { mutableStateOf(false) }
    var stopRequested by remember(initial) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(initial.subagentId, initial.status) {
        if (initial.isActive) {
            loading = false
        } else {
            val full = runCatching { loadFull(initial) }.getOrNull()
            if (full != null && full.subagentId == initial.subagentId) {
                snapshot = full
                fullLoaded = true
            }
            loading = false
        }
    }
    SubagentDetailsContent(
        snapshot = snapshot,
        loadingFull = loading,
        partial = !fullLoaded && !loading && initial.omittedSteps > 0,
        stopRequested = stopRequested,
        onStop = {
            scope.launch {
                onStop(snapshot)
                stopRequested = true
                // 停止请求受理后同步刷新本地快照，令按钮立即进入已请求状态。
                snapshot = snapshot.copy(currentAction = "")
            }
        },
    )
}

/**
 * 子智能体详情内容。
 *
 * 依次展示标题与运行状态、任务指令、步骤明细、实时输出或汇报摘要与用量；
 * 运行中且未请求停止时提供单实例停止入口。
 *
 * @param snapshot 子智能体活动快照
 * @param modifier 修饰符
 * @param loadingFull 是否正在加载完整记录
 * @param partial 是否仅显示折叠后的最近步骤
 * @param stopRequested 是否已发出停止请求
 * @param onStop 停止回调
 */
@Composable
internal fun SubagentDetailsContent(
    snapshot: SubagentActivitySnapshot,
    modifier: Modifier = Modifier,
    loadingFull: Boolean = false,
    partial: Boolean = false,
    stopRequested: Boolean = false,
    onStop: () -> Unit = {},
) {
    val tint = subagentTint(snapshot)
    AppColumn(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = SpaceHorizontalMedium,
                end = SpaceHorizontalMedium,
                bottom = sheetBottomSpace() + SpaceVerticalMedium,
            ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
            AppText(
                text = snapshot.description.ifBlank { snapshot.subagentId.ifBlank { stringResource(ImplRes.string.ai_subagent_title) } },
                level = AppTextLevel.SUBTITLE,
                color = AppColors.onSurface,
            )
            // 模式、标识与模型合并为可换行的一行元信息，避免窄屏被三个固定子项挤出边界。
            AppText(
                text = buildString {
                    append(subagentModeLabel(snapshot))
                    if (snapshot.subagentId.isNotBlank()) append(" · " + snapshot.subagentId)
                    if (snapshot.model.isNotBlank()) append(" · " + snapshot.model)
                },
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val failedStatus = !stopRequested && snapshot.status == SubagentActivitySnapshot.STATUS_FAILED
                AppTag(
                    text = if (stopRequested) {
                        stringResource(ImplRes.string.ai_subagent_stop_requested)
                    } else {
                        subagentStatusLabel(snapshot)
                    },
                    containerColor = if (failedStatus) AppColors.error else null,
                    contentColor = if (failedStatus) AppColors.onError else null,
                    tone = when {
                        stopRequested -> AppTagTone.NEUTRAL
                        failedStatus -> AppTagTone.DANGER
                        snapshot.status == SubagentActivitySnapshot.STATUS_COMPLETED -> AppTagTone.SUCCESS
                        snapshot.status == SubagentActivitySnapshot.STATUS_RUNNING -> AppTagTone.PRIMARY
                        else -> AppTagTone.NEUTRAL
                    },
                )
                if (snapshot.isActive && !stopRequested) {
                    AppTextButton(
                        text = stringResource(ImplRes.string.ai_subagent_action_stop),
                        onClick = onStop,
                        tone = AppTextButtonTone.FILLED,
                        modifier = Modifier.widthIn(min = SpaceHorizontalLarge),
                    )
                }
            }
        }
        val subtitle = when {
            snapshot.isActive -> snapshot.currentAction
            snapshot.status != SubagentActivitySnapshot.STATUS_COMPLETED -> subagentStatusDetail(snapshot).orEmpty()
            else -> ""
        }
        if (subtitle.isNotBlank()) {
            AppText(
                text = subtitle,
                level = AppTextLevel.CAPTION,
                color = if (snapshot.status == SubagentActivitySnapshot.STATUS_FAILED) AppColors.error else AppColors.onSurfaceVariantSummary,
            )
        }
        if (loadingFull) {
            AppText(
                text = stringResource(ImplRes.string.ai_subagent_details_loading),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
        if (partial) {
            AppText(
                text = stringResource(ImplRes.string.ai_subagent_details_partial),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
        if (snapshot.prompt.isNotBlank()) {
            SubagentDetailSection(
                label = stringResource(
                    if (snapshot.resumed) {
                        ImplRes.string.ai_subagent_prompt_resumed_label
                    } else {
                        ImplRes.string.ai_subagent_prompt_label
                    },
                ),
                body = snapshot.prompt,
            )
        }
        if (snapshot.steps.isNotEmpty()) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                if (snapshot.omittedSteps > 0) {
                    AppText(
                        text = stringResource(ImplRes.string.ai_subagent_omitted_steps, snapshot.omittedSteps),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
                snapshot.steps.forEach { step -> SubagentStepRow(step = step) }
            }
        }
        val outputText = snapshot.output.trim()
        if (outputText.isNotEmpty()) {
            SubagentDetailSection(
                label = stringResource(
                    if (snapshot.isActive) {
                        ImplRes.string.ai_subagent_output_streaming_label
                    } else {
                        ImplRes.string.ai_subagent_output_summary_label
                    },
                ),
                body = outputText,
            )
        } else if (!snapshot.isActive && snapshot.error.isNullOrBlank() && snapshot.status == SubagentActivitySnapshot.STATUS_COMPLETED) {
            AppText(
                text = stringResource(ImplRes.string.ai_subagent_status_completed),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
        snapshot.usage?.let { usage -> SubagentUsageRow(usage = usage) }
    }
}

/**
 * 详情弹层的分段文本块。
 *
 * @param label 分段标题
 * @param body 分段正文
 */
@Composable
private fun SubagentDetailSection(label: String, body: String) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
        AppText(
            text = label,
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
        AppCard(
            cornerRadius = RadiusMedium,
            insideMargin = PaddingValues(SpacePaddingMedium),
        ) {
            AppText(
                text = body,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurface,
            )
        }
    }
}

/**
 * 子智能体单个步骤明细行。
 *
 * @param step 步骤快照
 */
@Composable
private fun SubagentStepRow(step: SubagentStepSnapshot) {
    val isTool = step.kind == SubagentStepSnapshot.KIND_TOOL
    val running = step.status == SubagentStepSnapshot.STATUS_RUNNING
    val failed = step.status == SubagentStepSnapshot.STATUS_FAILED
    val tint = when {
        failed -> AppColors.error
        running -> AppColors.primary
        else -> AppColors.success
    }
    AppColumn(modifier = Modifier.fillMaxWidth()) {
        AppRow(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            CommonIcon(
                painter = painterResource(
                    if (isTool) ImplRes.drawable.ic_tabler_tool else ImplRes.drawable.ic_tabler_bulb,
                ),
                contentDescription = null,
                size = SizeIconInline,
                tint = tint,
            )
            HS()
            AppText(
                text = ToolAnswerLabels.render(step.title).ifBlank {
                    if (isTool) AiToolDisplay.name(step.toolName).ifBlank { stringResource(ImplRes.string.ai_subagent_step_fallback) }
                    else stringResource(ImplRes.string.ai_subagent_step_fallback)
                },
                level = AppTextLevel.CAPTION,
                color = if (failed) AppColors.error else AppColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (step.detail.isNotBlank()) {
            AppCard(
                modifier = Modifier.padding(start = SpaceHorizontalXLarge, top = SpaceVerticalXSmall),
                cornerRadius = RadiusSmall,
                insideMargin = PaddingValues(SpacePaddingMedium),
            ) {
                AppText(
                    text = ToolAnswerLabels.render(step.detail),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                    style = if (isTool) AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace) else null,
                    maxLines = 16,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 子智能体累计用量行。
 *
 * @param usage 用量快照
 */
@Composable
private fun SubagentUsageRow(usage: SubagentUsageSnapshot) {
    AppRow(verticalAlignment = Alignment.CenterVertically) {
        AppText(
            text = stringResource(ImplRes.string.ai_subagent_usage_input, formatTokenCount(usage.inputTokens)),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
        if (usage.cachedTokens > 0) {
            AppText(
                text = " · " + stringResource(ImplRes.string.ai_subagent_usage_cached, formatTokenCount(usage.cachedTokens)),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
        AppText(
            text = " · " + stringResource(ImplRes.string.ai_subagent_usage_output, formatTokenCount(usage.outputTokens)),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 把 Token 数格式化为紧凑展示文本。
 *
 * @param tokens Token 数
 * @return 紧凑文本
 */
private fun formatTokenCount(tokens: Long): String = when {
    tokens >= 1_000_000 -> formatTenth(tokens, 100_000L, "M")
    tokens >= 1_000 -> formatTenth(tokens, 100L, "k")
    else -> tokens.toString()
}

/**
 * 按一位小数格式化 Token 数量。
 *
 * @param tokens Token 数
 * @param unit 一位小数对应的单位基数
 * @param suffix 单位后缀
 * @return 紧凑文本
 */
private fun formatTenth(tokens: Long, unit: Long, suffix: String): String {
    val tenths = tokens / unit
    val whole = tenths / 10
    val fraction = tenths % 10
    return if (fraction == 0L) whole.toString() + suffix else whole.toString() + "." + fraction + suffix
}

/**
 * 子智能体节点卡片浅色与深色预览，覆盖运行中、排队、完成、失败与只读/派生模式。
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentActivityCardPreview() {
    AppTheme {
        AppColumn(modifier = Modifier.padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalMedium)) {
            SubagentActivityCardContent(
                snapshot = previewSubagentSnapshot(status = SubagentActivitySnapshot.STATUS_RUNNING, currentAction = "读取构建配置并梳理依赖…"),
                onOpen = {},
                onStop = {},
            )
            SubagentActivityCardContent(
                snapshot = previewSubagentSnapshot(
                    status = SubagentActivitySnapshot.STATUS_QUEUED,
                    readonly = true,
                    currentAction = "排队等待前面的子智能体释放并发名额…",
                ),
                onOpen = {},
                onStop = {},
            )
            SubagentActivityCardContent(
                snapshot = previewSubagentSnapshot(status = SubagentActivitySnapshot.STATUS_COMPLETED, forked = true),
                onOpen = {},
                onStop = {},
            )
            SubagentActivityCardContent(
                snapshot = previewSubagentSnapshot(status = SubagentActivitySnapshot.STATUS_FAILED, error = "模型服务暂时不可用"),
                onOpen = {},
                onStop = {},
            )
        }
    }
}

/**
 * 并行子智能体分组卡片预览。
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentActivityGroupPreview() {
    AppTheme {
        AppColumn(modifier = Modifier.padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalMedium)) {
            SubagentActivityGroupCard(
                activities = listOf(
                    previewSubagentActivity("sub-1", previewSubagentSnapshot(subagentId = "agent-1", status = SubagentActivitySnapshot.STATUS_RUNNING, description = "检索崩溃日志")),
                    previewSubagentActivity("sub-2", previewSubagentSnapshot(subagentId = "agent-2", status = SubagentActivitySnapshot.STATUS_COMPLETED, description = "梳理构建配置")),
                ),
            )
        }
    }
}

/**
 * 子智能体详情内容预览，覆盖运行中、完成与失败三种状态。
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentDetailsContentPreview() {
    AppTheme {
        AppColumn(modifier = Modifier.padding(horizontal = SpaceHorizontalMedium)) {
            SubagentDetailsContent(
                snapshot = previewSubagentSnapshot(status = SubagentActivitySnapshot.STATUS_COMPLETED, forked = true),
                onStop = {},
            )
        }
    }
}

/**
 * 时间线并行子智能体分组预览：两个连续子智能体调用合并为一个分组节点。
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentTraceGroupPreview() {
    AppTheme {
        AppColumn(modifier = Modifier.padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalMedium)) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalSubagentUiActions provides SubagentUiActions(),
            ) {
                ChatTraceStepList(
                    entries = emptyList(),
                    tools = listOf(
                        previewSubagentActivity(
                            "sub-0",
                            previewSubagentSnapshot(
                                subagentId = "agent-1",
                                status = SubagentActivitySnapshot.STATUS_RUNNING,
                                description = "检索崩溃日志",
                                currentAction = "正在检索日志中的异常堆栈…",
                            ),
                        ),
                        previewSubagentActivity(
                            "sub-1",
                            previewSubagentSnapshot(
                                subagentId = "agent-2",
                                status = SubagentActivitySnapshot.STATUS_COMPLETED,
                                description = "梳理构建配置",
                                readonly = true,
                            ),
                        ),
                    ),
                    onOpenDetails = {},
                )
            }
        }
    }
}

/**
 * 运行中子智能体详情预览：展示实时动作、进行中步骤与停止入口。
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentDetailsRunningPreview() {
    AppTheme {
        SubagentDetailsContent(
            snapshot = previewSubagentSnapshot(
                status = SubagentActivitySnapshot.STATUS_RUNNING,
                readonly = true,
                currentAction = "正在读取构建配置并分析依赖…",
            ).copy(
                steps = listOf(
                    SubagentStepSnapshot(
                        id = "thinking-1-0",
                        kind = SubagentStepSnapshot.KIND_THINKING,
                        title = "思考",
                        detail = "先确认失败任务来自哪一项依赖声明。",
                        status = SubagentStepSnapshot.STATUS_SUCCESS,
                    ),
                    SubagentStepSnapshot(
                        id = "tool-1-call-1",
                        kind = SubagentStepSnapshot.KIND_TOOL,
                        title = "read_file build.gradle.kts",
                        detail = "正在读取…",
                        status = SubagentStepSnapshot.STATUS_RUNNING,
                        toolName = "read_file",
                    ),
                ),
                output = "已定位到两项配置差异，正在整理最小修改方案…",
            ),
            onStop = {},
        )
    }
}

/**
 * 构造预览用子智能体快照。
 *
 * @param subagentId 子智能体标识
 * @param status 状态
 * @param description 任务标题
 * @param readonly 是否只读
 * @param forked 是否继承历史
 * @param currentAction 当前动作
 * @param error 失败原因
 * @return 预览快照
 */
private fun previewSubagentSnapshot(
    subagentId: String = "agent-1",
    status: String = SubagentActivitySnapshot.STATUS_COMPLETED,
    description: String = "修复构建脚本",
    readonly: Boolean = false,
    forked: Boolean = false,
    currentAction: String = "",
    error: String? = null,
): SubagentActivitySnapshot = SubagentActivitySnapshot(
    subagentId = subagentId,
    subagentType = SubagentActivitySnapshot.modeLabel(readonly, forked),
    description = description,
    prompt = "检查项目构建脚本并定位失败任务，给出最小修复方案。",
    model = "deepseek-chat",
    readonly = readonly,
    forked = forked,
    status = status,
    currentAction = currentAction,
    steps = listOf(
        SubagentStepSnapshot(
            id = "thinking-1-0",
            kind = SubagentStepSnapshot.KIND_THINKING,
            title = "思考",
            detail = "先查看构建脚本入口，再核对依赖声明。",
            status = SubagentStepSnapshot.STATUS_SUCCESS,
        ),
        SubagentStepSnapshot(
            id = "tool-1-call-1",
            kind = SubagentStepSnapshot.KIND_TOOL,
            title = "read_file build.gradle.kts",
            detail = "读取到 42 行构建脚本",
            status = SubagentStepSnapshot.STATUS_SUCCESS,
            toolName = "read_file",
        ),
    ),
    output = "定位到任务依赖声明缺失，建议在 app 模块补充对应依赖。",
    error = error,
    usage = SubagentUsageSnapshot(inputTokens = 12_400, cachedTokens = 8_000, outputTokens = 1_260),
    totalToolSteps = 3,
    parentRunId = "preview-run",
    parentToolCallId = "preview-call",
    sessionScopeKey = "preview-scope",
)

/**
 * 构造预览用工具活动。
 *
 * @param key 活动键
 * @param snapshot 子智能体快照
 * @return 工具活动
 */
private fun previewSubagentActivity(key: String, snapshot: SubagentActivitySnapshot): AiToolActivity =
    AiToolActivity(
        key = key,
        toolName = com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames.SUBAGENT,
        summary = snapshot.output,
        state = com.joker.defthand.feature.ai.impl.model.AiToolState.RUNNING,
        command = snapshot.encode(),
        order = 0,
    )
