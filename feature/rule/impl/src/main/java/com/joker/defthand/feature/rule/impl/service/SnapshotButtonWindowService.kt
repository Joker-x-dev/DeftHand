package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import androidx.compose.runtime.Composable
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.feature.rule.impl.RuleSnapshotCapture
import com.joker.defthand.feature.rule.api.model.runtimeOptions
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.feature.rule.impl.component.SnapshotButtonWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照按钮悬浮窗服务。
 *
 * 在其他应用上层展示一枚圆形按钮，单击采集当前页面快照，长按关闭按钮。
 * 采集前临时隐藏全部悬浮窗，避免把按钮本身拍进快照。
 *
 * @author Joker.X
 */
class SnapshotButtonWindowService : BaseWindowService(POSITION_KEY) {
    /**
     * 处理当前窗口启动失败。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常并停止服务
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        RuleOverlayController.onWindowFailure(RuleWindow.SNAPSHOT, error)


    /**
     * 点击按钮时隐藏全部悬浮窗并采集当前页面快照。
     *
     * @author Joker.X
     */
    override fun onClickView() {
        if (WindowRuntime.contentHiddenFlow.value || !RuleSettingsState.storeFlow.value.runtimeOptions.enableSnapshotButton) return
        val capture = RuleSnapshotCapture.capture
        if (capture == null) {
            RuleToast.show(getString(RuleRes.string.rule_snapshot_service_unavailable))
            return
        }
        serviceScope.launch {
            WindowRuntime.withContentHidden { capture() }
        }
    }

    /**
     * 长按关闭按钮。
     *
     * @author Joker.X
     */
    override fun onLongClickView() {
        RuleSettingsState.updateSettings { it.copy(enableSnapshotButton = false) }
    }

    @Composable
    /**
     * 绘制快照按钮。
     *
     * @author Joker.X
     */
    override fun ComposeContent() = AppFloatingHost {
        SnapshotButtonWindow()
    }

    init {
        usePresence(isRunning)
        onCreated {
            RuleToast.show(getString(RuleRes.string.rule_snapshot_button_enabled_toast))
        }
    }

    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RuleRes.string.rule_snapshot_button_channel)

    override fun notificationText(): String? = getString(RuleRes.string.rule_snapshot_button_channel_desc)

    companion object {
        private const val POSITION_KEY = "snapshot_button"
        private const val CHANNEL_ID = "rule_snapshot_button"
        private const val NOTIFICATION_ID = 1010

        private val runningFlow = MutableStateFlow(false)

        /** 快照按钮服务是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
