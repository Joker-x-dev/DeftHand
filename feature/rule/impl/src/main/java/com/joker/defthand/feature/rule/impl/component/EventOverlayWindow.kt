package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.ShapeXSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowScrim
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.ui.component.floating.AppFloatingAction
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingButtonTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.rule.api.model.LiveEvent
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry
import com.joker.defthand.feature.rule.impl.R as WindowRes
import kotlinx.coroutines.launch

/** 事件服务悬浮窗列表高度。 */
private val EVENT_LIST_HEIGHT = 240.dp

/**
 * 事件服务悬浮窗内容。
 *
 * 展开态为可滚动的日志列表，并在用户暂停自动跟随时显示未读数量与回到底部按钮；
 * 最小化态渲染为事件计数胶囊，点击恢复。
 *
 * @param events 实时事件列表
 * @param minimized 是否处于最小化状态
 * @param hasAuth 是否已连接可用通道
 * @param onMinimize 最小化回调
 * @param onClose 关闭窗口
 * @param onClear 清除窗口缓冲区
 * @param onExpand 展开窗口
 * @param systemWindow 是否使用系统定位
 */
@Composable
fun EventOverlayWindow(
    events: List<LiveEvent>,
    minimized: Boolean,
    hasAuth: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onClear: () -> Unit,
    onExpand: () -> Unit = {},
    systemWindow: Boolean = true,
) {
    var frozen by remember { mutableStateOf<List<LiveEvent>?>(null) }
    val paused = frozen != null
    val visible = frozen ?: events
    val icon = CoreRes.drawable.ic_tabler_clock
    val listState = rememberLazyListState()
    var autoFollow by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val title = stringResource(
        if (hasAuth) RuleRes.string.rule_event_service else RuleRes.string.rule_event_service_no_permission,
    )
    WindowScrim(!minimized, inspecting = true, onDismiss = onMinimize)
    AppFloatingStage(
        !minimized, onExpand, systemWindow = systemWindow, dimWhenIdle = true, compactWidth = 76.dp,
        panelRadius = if (visible.isNotEmpty()) RadiusLarge else RadiusExtraLarge,
        compact = {
            RuleBadge(if (paused) CoreRes.drawable.ic_tabler_player_pause else icon, visible.size.toString())
        },
    ) {
        AppFloatingPanel(
            title, icon, stringResource(com.joker.defthand.core.service.R.string.service_rule_overlay_minimize),
            onCollapse = onMinimize, onClose = onClose, headerModifier = LocalWindowGesture.current,
            modifier = Modifier.width(340.dp), contentKey = Triple(paused, autoFollow, visible.isEmpty()),
        ) {
            if (visible.isEmpty()) {
                AppText(stringResource(WindowRes.string.impl_rule_window_empty), color = AppColors.onSurfaceSecondary)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(EVENT_LIST_HEIGHT),
                ) {
                    val pendingCount by remember(listState) {
                        derivedStateOf {
                            val layout = listState.layoutInfo
                            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                            (layout.totalItemsCount - last - 1).coerceAtLeast(0)
                        }
                    }
                    // 环形缓冲区满后条数不再增加，使用事件标识跟随新记录。
                    LaunchedEffect(listState, visible.lastOrNull()?.id, autoFollow) {
                        if (autoFollow && visible.isNotEmpty()) listState.scrollToItem(visible.lastIndex)
                    }
                    LaunchedEffect(listState) {
                        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                            if (scrolling) autoFollow = false else if (!listState.canScrollForward) autoFollow = true
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(visible, key = { it.id }) { event ->
                            Box(Modifier.fillMaxWidth().background(AppColors.surface, ShapeMedium).padding(SpacePaddingSmall)) {
                                EventLogRow(event.log)
                            }
                        }
                    }
                    if (!autoFollow && pendingCount > 0) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .width(IntrinsicSize.Min),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppText(
                                text = stringResource(RuleRes.string.rule_event_service_pending, pendingCount),
                                level = AppTextLevel.LABEL,
                                color = AppColors.onSurfaceSecondary,
                            )
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_arrow_down),
                                contentDescription = stringResource(RuleRes.string.rule_event_service_scroll_bottom),
                                modifier = Modifier
                                    .clip(ShapeXSmall)
                                    .clickable {
                                        autoFollow = true
                                    }
                                    .padding(2.dp),
                                size = 18.dp,
                                tint = AppColors.onSurfaceSecondary,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                AppFloatingButton(
                    stringResource(if (paused) WindowRes.string.impl_rule_window_resume else WindowRes.string.impl_rule_window_pause),
                    { frozen = if (paused) null else events.toList() }, Modifier.weight(1f),
                )
                AppFloatingButton(
                    stringResource(if (autoFollow) WindowRes.string.impl_rule_window_history else WindowRes.string.impl_rule_window_latest),
                    {
                        if (autoFollow) {
                            autoFollow = false
                            scope.launch { listState.scrollToItem(0) }
                        } else autoFollow = true
                    },
                    modifier = Modifier.weight(1.25f), enabled = visible.isNotEmpty(), tone = FloatingButtonTone.Secondary,
                )
                AppFloatingAction(CoreRes.drawable.ic_tabler_trash, stringResource(WindowRes.string.impl_rule_window_clear)) {
                    frozen = null
                    autoFollow = true
                    onClear()
                }
            }
        }
    }
}

/**
 * 单条事件行。
 *
 * 左侧为 2dp 竖条，顶部行为「时间 + 应用名」，其下依次为节点名称、内容描述与文本片段；
 * 窗口状态变化事件的节点名称使用主色强调。
 *
 * @param event 实时事件
 * @author Joker.X
 */
@Composable
private fun EventLogRow(event: RuleA11yEventLogEntry) {
    var parentHeight by remember { mutableStateOf(0) }
    // onSizeChanged 回调返回像素值，需按当前密度换算为 dp 再使用，否则会产生非法约束。
    val density = LocalDensity.current.density
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { parentHeight = it.height },
    ) {
        Box(
            modifier = Modifier
                .background(AppColors.onSurfaceSecondary)
                .width(2.dp)
                .height(if (parentHeight > 0) (parentHeight / density / 2).dp else 0.dp),
        )
        Box(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppText(
                    text = event.ctime.formatHmsMillis(),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceSecondary,
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .background(AppColors.onSurfaceSecondary)
                        .size(height = 8.dp, width = 1.dp),
                )
                EventAppName(appId = event.appId)
            }
            val name = event.fixedName
            if (name.isNotEmpty()) {
                AppText(
                    text = name,
                    level = AppTextLevel.LABEL,
                    color = if (event.isStateChanged) windowAccent() else AppColors.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            event.desc?.takeIf { it.isNotEmpty() }?.let { desc ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_info_circle),
                        contentDescription = null,
                        size = 14.dp,
                        tint = AppColors.onSurfaceSecondary,
                    )
                    AppText(
                        text = desc,
                        modifier = Modifier
                            .background(
                                color = AppColors.onSurface.copy(alpha = 0.08f),
                                shape = ShapeXSmall,
                            )
                            .padding(horizontal = 2.dp),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurface,
                    )
                }
            }
            if (event.text.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_files),
                        contentDescription = null,
                        size = 14.dp,
                        tint = AppColors.onSurfaceSecondary,
                    )
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        event.text.forEach { subText ->
                            AppText(
                                text = subText,
                                modifier = Modifier
                                    .background(
                                        color = AppColors.onSurface.copy(alpha = 0.08f),
                                        shape = ShapeXSmall,
                                    )
                                    .padding(horizontal = 2.dp),
                                level = AppTextLevel.LABEL,
                                color = AppColors.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 事件来源应用名称。
 *
 * 优先使用应用列表中的显示名称，未收录时回退到包名。
 *
 * @param appId 事件来源应用包名
 * @author Joker.X
 */
@Composable
private fun EventAppName(appId: String) {
    val appInfoMap by AppInfoRepository.appInfoMapFlow.collectAsState()
    val name = appInfoMap[appId]?.name ?: appId
    AppText(
        text = name,
        level = AppTextLevel.LABEL,
        color = AppColors.onSurface,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 将时间格式化为「时:分:秒 毫秒」。
 *
 * @return 格式化后的时间
 * @author Joker.X
 */
private fun Long.formatHmsMillis(): String {
    val calendar = java.util.Calendar.getInstance().apply { timeInMillis = this@formatHmsMillis }
    return buildString {
        append(calendar.get(java.util.Calendar.HOUR_OF_DAY).pad2())
        append(':')
        append(calendar.get(java.util.Calendar.MINUTE).pad2())
        append(':')
        append(calendar.get(java.util.Calendar.SECOND).pad2())
        append(' ')
        append(calendar.get(java.util.Calendar.MILLISECOND).toString().padStart(3, '0'))
    }
}

/**
 * 将整数补零为两位。
 *
 * @return 两位字符串
 * @author Joker.X
 */
private fun Int.pad2(): String = toString().padStart(2, '0')

/**
 * 事件服务预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun EventServicePreview() {
    AppTheme {
        EventOverlayWindow(
            events = previewEvents(),
            minimized = false,
            hasAuth = true,
            onMinimize = {},
            onClose = {}, onClear = {},
        )
    }
}

/**
 * 预览用静态事件数据。
 *
 * @return 事件列表
 * @author Joker.X
 */
fun previewEvents(): List<LiveEvent> = listOf(
    LiveEvent(
        id = 1L,
        log = RuleA11yEventLogEntry(
            eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            appId = "com.example.chat",
            className = "android.widget.FrameLayout",
            desc = null,
            text = emptyList(),
            ctime = System.currentTimeMillis(),
        ),
    ),
    LiveEvent(
        id = 2L,
        log = RuleA11yEventLogEntry(
            eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            appId = "com.example.chat",
            className = "android.widget.TextView",
            desc = "新消息",
            text = listOf("暂无相关内容", "去添加", "切换搜索引擎"),
            ctime = System.currentTimeMillis(),
        ),
    ),
)
