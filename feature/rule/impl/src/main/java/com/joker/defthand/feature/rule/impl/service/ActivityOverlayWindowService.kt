package com.joker.defthand.feature.rule.impl.service

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.impl.runtime.engine.currentTopActivity
import com.joker.defthand.feature.rule.impl.runtime.engine.topActivityFlow
import com.joker.defthand.feature.rule.impl.runtime.engine.uiAutomationFlow
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.feature.rule.impl.component.ActivityOverlayWindow
import kotlinx.coroutines.flow.MutableStateFlow
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 界面服务悬浮窗服务。
 *
 * 在其他应用上层展示当前顶层应用的包名与界面名，便于核对规则作用的目标页面；
 * 支持一键复制，文本随界面切换实时刷新。
 *
 * @author Joker.X
 */
class ActivityOverlayWindowService : BaseWindowService(POSITION_KEY) {

    @Composable
    /**
     * 绘制当前顶层应用与界面名。
     *
     * @author Joker.X
     */
    override fun ComposeContent() {
        val a11yRunning by RuleAccessibilityService.isRunning.collectAsState()
        val automation by uiAutomationFlow.collectAsState()
        val top by topActivityFlow.collectAsState(initial = currentTopActivity)
        val hasAuth = a11yRunning || automation != null
        ActivityOverlayWindow(
            hasAuth = hasAuth,
            appId = top.appId,
            shortActivityId = top.shortActivityId,
            title = stringResource(
                if (hasAuth) RuleRes.string.rule_activity_service else RuleRes.string.rule_activity_service_no_permission,
            ),
            titleSlot = { title -> ClosableTitle(title = title) },
        )
    }

    init {
        usePresence(isRunning)
    }


    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RuleRes.string.rule_activity_service_channel)

    companion object {
        private const val POSITION_KEY = "activity_service"
        private const val CHANNEL_ID = "rule_activity_service"
        private const val NOTIFICATION_ID = 1011

        private val runningFlow = MutableStateFlow(false)

        /** 界面服务是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
