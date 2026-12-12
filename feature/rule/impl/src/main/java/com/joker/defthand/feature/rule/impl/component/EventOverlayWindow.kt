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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.ShapeXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry
import com.joker.defthand.feature.rule.api.model.LiveEvent
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 事件服务悬浮窗列表高度。 */
private val EVENT_LIST_HEIGHT = 300.dp

/** 事件服务悬浮窗内容宽度。 */
private val EVENT_WINDOW_WIDTH = 256.dp

/**
 * 事件服务悬浮窗内容。
 *
 * 展开态为可滚动的日志列表，并在用户暂停自动跟随时显示未读数量与回到底部按钮；
 * 最小化态渲染为方形图标，点击恢复。
 *
 * @param events 实时事件列表
 * @param minimized 是否处于最小化状态
 * @param title 标题文本
 * @param onMinimize 最小化回调
 * @param titleSlot 标题栏内容槽，由服务提供以复用关闭标题栏
 * @author Joker.X
 */
@Composable
fun EventOverlayWindow(
    events: List<LiveEvent>,
    minimized: Boolean,
    title: String,
    onMinimize: () -> Unit,
    titleSlot: @Composable (String, (() -> Unit)?) -> Unit,
) {
    if (minimized) {
        // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
        Card(
            modifier = Modifier
                .size(40.dp)
                .then(LocalWindowGesture.current),
            cornerRadius = 20.dp,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(
                color = WindowPalette.card,
                contentColor = WindowPalette.onSurface,
            ),
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CommonIcon(
                    painter = painterResource(RuleRes.drawable.ic_tabler_chevron_up),
                    contentDescription = stringResource(RuleRes.string.rule_event_service_restore),
                    modifier = Modifier.clip(ShapeSmall),
                    size = 20.dp,
                    tint = WindowPalette.onSurface,
                )
            }
        }
        // 最小化态不可点击内容，展开由服务层触摸回调触发
        return
    }
    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
    Card(
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(SpacePaddingSmall),
        colors = CardDefaults.defaultColors(color = WindowPalette.surface),
    ) {
        Column(modifier = Modifier.width(EVENT_WINDOW_WIDTH)) {
            titleSlot(title, onMinimize)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EVENT_LIST_HEIGHT),
            ) {
                val listState = rememberLazyListState()
                var autoFollow by remember { mutableStateOf(true) }
                var pendingCount by remember { mutableStateOf(0) }
                // 用户手势滚动时暂停自动跟随并计未读；恢复跟随后滚到最新一条。
                LaunchedEffect(listState, events.size, autoFollow) {
                    if (autoFollow) {
                        if (events.isNotEmpty()) listState.scrollToItem(events.lastIndex)
                        pendingCount = 0
                    }
                }
                LaunchedEffect(listState) {
                    snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                        if (scrolling) {
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            autoFollow = lastVisible >= events.lastIndex - 1
                            pendingCount = (events.size - 1 - lastVisible).coerceAtLeast(0)
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(events, key = { it.id }) { event ->
                        EventLogRow(event.log)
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
                            color = WindowPalette.onSurfaceSecondary,
                        )
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_arrow_down),
                            contentDescription = stringResource(RuleRes.string.rule_event_service_scroll_bottom),
                            modifier = Modifier
                                .clip(ShapeXSmall)
                                .clickable {
                                    autoFollow = true
                                    pendingCount = 0
                                }
                                .padding(2.dp),
                            size = 18.dp,
                            tint = WindowPalette.onSurfaceSecondary,
                        )
                    }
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
                .background(WindowPalette.onSurfaceSecondary)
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
                    color = WindowPalette.onSurfaceSecondary,
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .background(WindowPalette.onSurfaceSecondary)
                        .size(height = 8.dp, width = 1.dp),
                )
                EventAppName(appId = event.appId)
            }
            val name = event.fixedName
            if (name.isNotEmpty()) {
                AppText(
                    text = name,
                    level = AppTextLevel.LABEL,
                    color = if (event.isStateChanged) windowAccent() else WindowPalette.onSurface,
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
                        tint = WindowPalette.onSurfaceSecondary,
                    )
                    AppText(
                        text = desc,
                        modifier = Modifier
                            .background(
                                color = WindowPalette.card,
                                shape = ShapeXSmall,
                            )
                            .padding(horizontal = 2.dp),
                        level = AppTextLevel.LABEL,
                        color = WindowPalette.onSurface,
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
                        tint = WindowPalette.onSurfaceSecondary,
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
                                        color = WindowPalette.card,
                                        shape = ShapeXSmall,
                                    )
                                    .padding(horizontal = 2.dp),
                                level = AppTextLevel.LABEL,
                                color = WindowPalette.onSurface,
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
        color = WindowPalette.onSurface,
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
 * 事件服务浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun EventServicePreviewDark() {
    AppTheme(darkTheme = true) {
        EventOverlayWindow(
            events = previewEvents(),
            minimized = false,
            title = stringResource(RuleRes.string.rule_event_service),
            onMinimize = {},
            titleSlot = { title, _ -> AppText(text = title, level = AppTextLevel.LABEL) },
        )
    }
}

/**
 * 预览用静态事件数据。
 *
 * @return 事件列表
 * @author Joker.X
 */
private fun previewEvents(): List<LiveEvent> = listOf(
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
