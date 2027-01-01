package com.joker.defthand.feature.voicecontrol.impl.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import com.joker.defthand.core.service.BaseService
import com.joker.defthand.core.service.ServiceNotification
import com.joker.defthand.core.service.useStopReceiver
import com.joker.defthand.feature.voicecontrol.impl.R
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlSessionController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlSessionError
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlPermissions
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlSessionPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 语音操控会话服务入口。
 *
 * 持有前台通知与角色授权会话，提供从页面启动与停止的唯一入口；
 * 媒体、协议与动作由会话控制器持有，服务本身不保存会话状态。
 *
 * @author Joker.X
 */
class VoiceControlSessionService : BaseService() {

    /** 语音操控依赖入口。 */
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    internal interface VoiceControlEntryPoint {
        /** 获取语音会话控制器。 */
        fun sessionController(): VoiceControlSessionController
    }

    /** 当前是否持有前台通知。 */
    private var foreground = false

    init {
        useStopReceiver()
        onCreated {
            ServiceNotification.ensureChannel(
                channelId = CHANNEL_ID,
                name = getString(R.string.voicecontrol_session_channel),
                description = getString(R.string.voicecontrol_session_channel_desc),
                importance = android.app.NotificationManager.IMPORTANCE_LOW,
            )
        }
        onDestroyed {
            controller()?.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    /**
     * 拒绝未满足系统前台服务启动条件的请求。
     * @param error 服务创建或启动异常
     * @return 是否由语音服务接管清理
     */
    override fun onStartupFailure(error: RuntimeException): Boolean {
        controller()?.rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
        return true
    }

    /** 处理启动与停止动作。 */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!foreground && !startupFailed) {
                try {
                    startSession(intent)
                } catch (error: RuntimeException) {
                    handleStartupFailure(error)
                }
            }
            ACTION_STOP -> stopSession()
            else -> if (!foreground) stopSelf()
        }
        return START_NOT_STICKY
    }

    /** 启动会话并展示前台通知。 */
    private fun startSession(intent: Intent) {
        val controller = controller() ?: run { stopSelf(); return }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_OK)
        @Suppress("DEPRECATION")
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        }
        val pip = resultData == null
        if (resultCode != Activity.RESULT_OK || !controller.canStart(pip)) {
            controller.rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
            stopSelf()
            return
        }
        // 未取得屏幕采集授权时仅按麦克风类型启动前台服务；
        // Android 14 及以上以 mediaProjection 类型启动必须同时持有屏幕采集授权，小窗模式不申请该授权。
        val foregroundType = if (resultData != null) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        if (!foreground) {
            val notification = ServiceNotification.build(
                service = this,
                channelId = CHANNEL_ID,
                title = getString(R.string.voicecontrol_session_notification_title),
                text = getString(R.string.voicecontrol_session_notification_text),
                notificationId = NOTIFICATION_ID,
                serviceClass = VoiceControlSessionService::class.java,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    foregroundType,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
        }
        if (resultData != null) controller.onScreenCaptureResult(resultCode, resultData)
        controller.begin()
        // 正常结束、准备失败和撤权均释放前台服务，避免空会话残留通知。
        serviceScope.launch {
            controller.phase.first { it == VoiceControlSessionPhase.IDLE }
            stopSelf()
        }
        serviceScope.launch {
            val required = VoiceControlPermissions.required(pip)
            CapabilityState.observe(required).first { !it.isReady(required) }
            controller.stop()
            controller.rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
            stopSelf()
        }
    }

    /** 停止会话并移除通知。 */
    private fun stopSession() {
        controller()?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground = false
        stopSelf()
    }

    /** 解析会话控制器，组件未初始化时返回 null。 */
    private fun controller(): VoiceControlSessionController? = runCatching {
        EntryPointAccessors.fromApplication(applicationContext, VoiceControlEntryPoint::class.java)
            .sessionController()
    }.getOrNull()

    companion object {
        /** 启动动作。 */
        const val ACTION_START = "com.joker.defthand.action.VOICE_CONTROL_START"

        /** 停止动作。 */
        const val ACTION_STOP = "com.joker.defthand.action.VOICE_CONTROL_STOP"

        /** 屏幕采集授权结果请求码。 */
        const val REQUEST_SCREEN_CAPTURE = 44

        /** 屏幕采集授权结果码附加字段。 */
        private const val EXTRA_RESULT_CODE = "voice_control_result_code"

        /** 屏幕采集授权数据附加字段。 */
        private const val EXTRA_RESULT_DATA = "voice_control_result_data"

        /** 通知渠道标识。 */
        private const val CHANNEL_ID = "voice_control_session"

        /** 通知标识。 */
        private const val NOTIFICATION_ID = 21001

        /**
         * 启动语音会话。
         *
         * @param context 应用上下文
         * @param resultCode 屏幕采集授权结果码
         * @param resultData 屏幕采集授权数据
         * @return 系统是否接受启动请求
         */
        fun start(context: Context, resultCode: Int = Activity.RESULT_OK, resultData: Intent? = null): Boolean {
            val intent = Intent(context, VoiceControlSessionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                if (resultData != null) putExtra(EXTRA_RESULT_DATA, resultData)
            }
            return runCatching { context.startForegroundService(intent) != null }.getOrDefault(false)
        }

        /**
         * 停止语音会话。
         *
         * @param context 应用上下文
         */
        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, VoiceControlSessionService::class.java).apply { action = ACTION_STOP }) }
        }
    }
}
