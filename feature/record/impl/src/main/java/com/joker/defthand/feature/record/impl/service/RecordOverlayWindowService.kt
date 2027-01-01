package com.joker.defthand.feature.record.impl.service

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.record.impl.component.RecordOverlayWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 录制悬浮球与面板窗口服务。
 *
 * 以悬浮球与宏管理面板两种形态切换：默认展示悬浮球，点击展开面板，通过面板最小化按钮收起。
 * 面板内可管理分类、新建宏、修改选中宏的基本信息、回放设置与按键外观。
 *
 * @author Joker.X
 */
class RecordOverlayWindowService : BaseWindowService(POSITION_KEY) {
    /**
     * 回收启动失败的服务并同步对应录制状态。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        handleRecordWindowFailure(RecordWindowFailure.CONTROL, error)


    /** 面板是否展开，未展开时展示悬浮球。 */
    private var expanded by mutableStateOf(false)

    /**
     * 切换面板展开状态并同步到全局状态。
     *
     * 宏按键窗口据此避让，避免展开面板时被按键遮挡。
     *
     * @param value 是否展开
     * @author Joker.X
     */
    private fun applyExpanded(value: Boolean) {
        expanded = value
        RecordMacroState.setPanelExpanded(value)
    }

    /** 录制期间保留操作条，确保进入应用后仍能停止录制。 */
    override fun shouldHideWhenForeground(): Boolean = RecordMacroState.recordingFlow.value == null

    /**
     * 点击悬浮球时展开面板。
     *
     * @author Joker.X
     */
    override fun onClickView() {
        if (!expanded) applyExpanded(true)
    }

    /**
     * 长按悬浮球时不处理，避免误展开。
     *
     * @author Joker.X
     */
    override fun onLongClickView() = Unit

    /**
     * 绘制悬浮球或面板。
     *
     * @author Joker.X
     */
    @Composable
    override fun ComposeContent() = AppFloatingHost {
        RecordOverlayWindow(
            expanded = expanded,
            onMinimizeToggle = ::applyExpanded,
            onRequestFocus = ::setWindowFocusable,
            onExit = { RecordMacroState.setServiceEnabled(false) },
        )
    }

    init {
        usePresence(isRunning)
        onCreated {
            serviceScope.launch {
                RecordMacroState.recordingFlow.map { it != null }.distinctUntilChanged().collect {
                    applyForegroundVisibility()
                }
            }
        }
        onDestroyed {
            // 控制窗口销毁时结束会话，避免采集失去停止入口。
            if (RecordMacroState.recordingFlow.value != null) RecordMacroState.interruptRecording()
            RecordMacroState.setPanelExpanded(false)
        }
    }

    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RecordRes.string.record_overlay_channel)

    override fun notificationText(): String? = getString(RecordRes.string.record_overlay_channel_desc)

    companion object {
        private const val POSITION_KEY = "record_overlay"
        private const val CHANNEL_ID = "record_overlay"
        private const val NOTIFICATION_ID = 1020

        private val runningFlow = MutableStateFlow(false)

        /** 录制悬浮窗是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
