package com.joker.defthand.feature.rule.impl.service

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.rule.api.model.TopActivity
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.impl.component.ActivityOverlayWindow
import com.joker.defthand.feature.rule.impl.runtime.engine.ActivityInspection
import com.joker.defthand.feature.rule.impl.runtime.engine.topActivityFlow
import com.joker.defthand.feature.rule.impl.runtime.engine.uiAutomationFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * 界面服务悬浮窗服务。
 *
 * 在其他应用上层展示当前顶层应用的包名与界面名，便于核对规则作用的目标页面；
 * 支持一键复制，文本随界面切换实时刷新。
 *
 * @author Joker.X
 */
class ActivityOverlayWindowService : BaseWindowService(POSITION_KEY) {
    /**
     * 处理当前窗口启动失败。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常并停止服务
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        RuleOverlayController.onWindowFailure(RuleWindow.ACTIVITY, error)


    /** 按规则运行状态选择界面来源，断连时清除旧界面。 */
    private val visibleActivities = ActivityInspection.observe(
        RuleSettingsState.storeFlow.map { it.enableAutomator },
        combine(RuleAccessibilityService.isRunning, uiAutomationFlow) { active, automation -> active || automation != null },
        topActivityFlow,
    )

    /** 最小化时保留顶层界面监听。 */
    private var minimized by mutableStateOf(false)

    /** 仅胶囊接收整窗点击。 */
    override fun isViewClickEnabled(): Boolean = minimized

    /** 恢复界面详情。 */
    override fun onClickView() {
        minimized = false
    }

    /**
     * 绘制当前顶层应用与界面名。
     *
     * @author Joker.X
     */
    @Composable
    override fun ComposeContent() = AppFloatingHost {
        val a11yRunning by RuleAccessibilityService.isRunning.collectAsState()
        val automation by uiAutomationFlow.collectAsState()
        val top by visibleActivities.collectAsState(initial = TopActivity())
        val hasAuth = a11yRunning || automation != null
        ActivityOverlayWindow(
            minimized = minimized,
            hasAuth = hasAuth,
            appId = top.appId,
            shortActivityId = top.shortActivityId,
            onMinimize = { minimized = true },
            onClose = {
                RuleSettingsState.updateSettings { it.copy(enableActivityService = false) }
            },
        )
    }

    init {
        usePresence(runningFlow)
    }


    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RuleRes.string.rule_activity_service_channel)

    companion object {
        private const val POSITION_KEY = "activity_service"
        private const val CHANNEL_ID = "rule_activity_service"
        private const val NOTIFICATION_ID = 1011

        /** 服务生命周期维护的运行标记。 */
        private val runningFlow = MutableStateFlow(false)

        /** 界面服务是否正在运行。 */
        val isRunning: StateFlow<Boolean> = runningFlow.asStateFlow()
    }
}
