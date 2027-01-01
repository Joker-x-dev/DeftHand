package com.joker.defthand.feature.record.impl.service

import androidx.compose.runtime.Composable
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.feature.record.impl.component.RecordMacroButtonWindow
import kotlinx.coroutines.flow.MutableStateFlow
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 宏悬浮按键窗口服务。
 *
 * 每个已启用的宏各渲染一个按键，按宏标识独立拖动并保存位置；点击按键即回放对应宏。
 * 仅在存在已启用宏时运行。
 *
 * @author Joker.X
 */
class RecordMacroButtonWindowService : BaseWindowService(POSITION_KEY) {
    /**
     * 回收启动失败的服务并同步对应录制状态。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        handleRecordWindowFailure(RecordWindowFailure.BUTTONS, error)


    /**
     * 按键自身处理点击，窗口层不响应点击。
     *
     * @return 始终为 false
     * @author Joker.X
     */
    override fun isViewClickEnabled(): Boolean = false

    /**
     * 宏按键位于悬浮球与录制条下方，避免默认位置相互遮挡。
     *
     * @return 槽位序号
     * @author Joker.X
     */
    override fun defaultPositionSlot(): Int = 2

    /**
     * 管理宏快捷键窗口。
     *
     * @author Joker.X
     */
    @Composable
    override fun ComposeContent() {
        RecordMacroButtonWindow()
    }

    init {
        usePresence(isRunning)
    }


    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RecordRes.string.record_macro_button_channel)

    override fun notificationText(): String? = getString(RecordRes.string.record_macro_button_channel_desc)

    companion object {
        private const val POSITION_KEY = "record_macro_button"
        private const val CHANNEL_ID = "record_macro_button"
        private const val NOTIFICATION_ID = 1021

        private val runningFlow = MutableStateFlow(false)

        /** 宏悬浮按键是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
