package com.joker.defthand.feature.rule.impl.service

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yEventLogBuffer
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry
import com.joker.defthand.feature.rule.impl.runtime.engine.uiAutomationFlow
import com.joker.defthand.feature.rule.api.model.LiveEvent
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.feature.rule.impl.component.EventOverlayWindow
import kotlinx.coroutines.flow.MutableStateFlow
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 事件服务悬浮窗实时保留的最大事件条数。 */
private const val MAX_LIVE_EVENTS = 200

/**
 * 事件服务悬浮窗服务。
 *
 * 在其他应用上层滚动展示无障碍服务实时收到的事件，用于回溯界面切换与弹窗时序；
 * 可最小化为小图标，收起后点击恢复。事件同时按「记录事件」开关决定是否落库。
 *
 * @author Joker.X
 */
class EventOverlayWindowService : BaseWindowService(POSITION_KEY) {

    private var minimized by mutableStateOf(false)

    private val liveEvents = MutableStateFlow<List<LiveEvent>>(emptyList())

    private var eventId = 0L

    private val eventListener: (RuleA11yEventLogEntry) -> Unit = { entry ->
        // 同一毫秒可能产生多条同应用事件，时间戳无法保证唯一，因此使用自增 id 作为列表键。
        val live = LiveEvent(id = ++eventId, log = entry)
        liveEvents.value = (liveEvents.value + live).takeLast(MAX_LIVE_EVENTS)
    }

    /**
     * 仅最小化状态下响应点击，用于恢复展开。
     *
     * @author Joker.X
     */
    override fun isViewClickEnabled(): Boolean = minimized

    /**
     * 点击最小化图标时恢复展开。
     *
     * @author Joker.X
     */
    override fun onClickView() {
        minimized = false
    }

    @Composable
    /**
     * 绘制事件列表或最小化图标。
     *
     * @author Joker.X
     */
    override fun ComposeContent() {
        val a11yRunning by RuleAccessibilityService.isRunning.collectAsState()
        val automation by uiAutomationFlow.collectAsState()
        val events by liveEvents.collectAsState()
        EventOverlayWindow(
            events = events,
            minimized = minimized,
            title = stringResource(
                if (a11yRunning || automation != null) {
                    RuleRes.string.rule_event_service
                } else {
                    RuleRes.string.rule_event_service_no_permission
                },
            ),
            onMinimize = { minimized = true },
            titleSlot = { title, onMinimize -> ClosableTitle(title = title, onMinimizeRequest = onMinimize) },
        )
    }

    init {
        usePresence(isRunning)
        onCreated {
            A11yEventLogBuffer.addListener(eventListener)
        }
        onDestroyed {
            A11yEventLogBuffer.removeListener(eventListener)
            liveEvents.value = emptyList()
        }
    }


    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RuleRes.string.rule_event_service_channel)

    companion object {
        private const val POSITION_KEY = "event_service"
        private const val CHANNEL_ID = "rule_event_service"
        private const val NOTIFICATION_ID = 1012

        private val runningFlow = MutableStateFlow(false)

        /** 事件服务是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
