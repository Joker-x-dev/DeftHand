package com.joker.defthand.feature.ai.impl.service

import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.service.startForegroundServiceNotification
import com.joker.defthand.core.service.window.BaseWindowService
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.impl.component.AiPipWindow
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.runtime.display.AiPipUiState
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunOverlayBridge
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 小窗悬浮窗服务。
 *
 * 承载虚拟屏画面：窗口由系统窗口管理器持有，不随页面生命周期消失，
 * 因此用户回到桌面或切到其他应用后小窗仍在。任务结束由 [AiDisplaySession] 驱动停止。
 *
 * @author Joker.X
 */
class AiPipWindowService : BaseWindowService(POSITION_KEY) {

    init {
        onCreated {
            startForegroundServiceNotification(
                channelId = CHANNEL_ID,
                title = getString(R.string.ai_pip_notification_title),
                text = getString(R.string.ai_pip_notification_text),
                notificationId = NOTIFICATION_ID,
            )
        }
    }

    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(R.string.ai_pip_notification_title)

    override fun notificationText(): String = getString(R.string.ai_pip_notification_text)

    /** 应用在前台时同样显示，符合「应用内也能看到小窗」的预期。 */
    override fun shouldHideWhenForeground(): Boolean = false

    /** 标题区域点击用于展开控制条；画面区域的点击在内容内自行消费，不会走到这里。 */
    override fun isViewClickEnabled(): Boolean = true

    override fun onClickView() {
        AiPipUiState.toggleBar()
    }

    /** 小窗不抢焦点，避免把正在使用的主屏应用切走。 */
    override fun isWindowFocusable(): Boolean = false

    @Composable
    override fun ComposeContent() {
        val bridge = AiOverlayController.bridge
            ?: return AiPipWindowNoOpContent()
        AiPipWindow(
            onClose = {
                // 关闭小窗等价于结束当前任务：先请求停止，再释放画面与窗口。
                bridge.requestStop()
                appScope.launch { AiDisplaySession.release() }
                stopSelf()
            },
            // 会话先一步释放时窗口自行退出，不留空白悬浮窗。
            onSessionLost = { stopSelf() },
        )
    }

    companion object {

        /** 窗口位置持久化标识。 */
        private const val POSITION_KEY = "ai_pip"

        /** 通知渠道标识。 */
        private const val CHANNEL_ID = "ai_pip_window"

        /** 通知标识。 */
        private const val NOTIFICATION_ID = 20021

        /**
         * 启动小窗。
         *
         * 悬浮窗权限在特权连接后由 AppOps 自动放开；仍缺失时跳过启动，
         * 由任务侧按「无小窗」继续执行，不做强制失败。
         *
         * @author Joker.X
         */
        fun start() {
            val context = AppRuntimeContext.application
            runCatching {
                if (Settings.canDrawOverlays(context)) {
                    context.startForegroundService(Intent(context, AiPipWindowService::class.java))
                } else {
                    AppLogger.d("未授予悬浮窗权限，跳过小窗启动")
                }
            }.onFailure { AppLogger.d("启动小窗服务失败", it) }
        }

        /**
         * 停止小窗。
         *
         * @author Joker.X
         */
        fun stop() {
            val context = AppRuntimeContext.application
            runCatching { context.stopService(Intent(context, AiPipWindowService::class.java)) }
                .onFailure { AppLogger.d("停止小窗服务失败", it) }
        }
    }
}

/**
 * 桥梁未就绪时的空内容占位，避免服务崩溃。
 *
 * @author Joker.X
 */
@Composable
private fun AiPipWindowNoOpContent() {
    // 空内容：桥梁初始化前不显示小窗
}
