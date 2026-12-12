package com.joker.defthand.feature.record.impl.service

import android.graphics.Rect
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.feature.record.impl.component.RecordOverlayWindow
import com.joker.defthand.feature.record.api.state.RecordMacroState
import kotlinx.coroutines.flow.MutableStateFlow
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 录制悬浮球与面板窗口服务。
 *
 * 以悬浮球与宏管理面板两种形态切换：默认展示悬浮球，点击展开面板，长按或面板最小化按钮收起。
 * 面板内可管理分类、新建宏、修改选中宏的基本信息、回放设置与按键外观。
 *
 * @author Joker.X
 */
class RecordOverlayWindowService : BaseWindowService(POSITION_KEY) {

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


    /**
     * 上报悬浮球与面板区域，录制时排除自家界面上的点击。
     *
     * 区域直接从内容布局回调取得：面板与悬浮球互为切换，尺寸变化必然伴随一次布局回调，
     * 因此不会像按窗口尺寸上报那样残留展开时的旧区域。
     *
     * @param bounds 内容在屏幕上的显示区域
     * @author Joker.X
     */
    private fun reportBounds(bounds: Rect) {
        WindowBoundsRegistry.update(POSITION_KEY, bounds)
    }

    /**
     * 内容尺寸与窗口尺寸不一致，改为按内容布局上报自家区域。
     *
     * @return 始终为 false
     * @author Joker.X
     */
    override fun usesWindowBoundsReport(): Boolean = false

    /**
     * 点击悬浮球时展开面板。
     *
     * @author Joker.X
     */
    override fun onClickView() {
        applyExpanded(true)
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
    override fun ComposeContent() {
        // 宿主窗口本身，用于把内容在窗口内的位置换算为屏幕坐标
        val hostView = LocalView.current
        Box(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val location = IntArray(2)
                runCatching { hostView.getLocationOnScreen(location) }
                reportBounds(
                    Rect(
                        location[0] + bounds.left.toInt(),
                        location[1] + bounds.top.toInt(),
                        location[0] + bounds.right.toInt(),
                        location[1] + bounds.bottom.toInt(),
                    ),
                )
            },
        ) {
            RecordOverlayWindow(
                expanded = expanded,
                onMinimizeToggle = { applyExpanded(it) },
                onRequestFocus = { setWindowFocusable(it) },
                onExit = { stopSelf() },
            )
        }
    }

    init {
        usePresence(isRunning)
        onDestroyed {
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
