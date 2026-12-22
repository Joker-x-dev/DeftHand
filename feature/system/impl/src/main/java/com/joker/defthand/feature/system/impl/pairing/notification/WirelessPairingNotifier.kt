package com.joker.defthand.feature.system.impl.pairing.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.joker.defthand.core.automation.privilege.adb.AdbMdnsDiscovery
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.pairing.PairingAppLauncher
import com.joker.defthand.feature.system.impl.pairing.PairingChannelHealth
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingStatus
import com.joker.defthand.feature.system.impl.pairing.effectiveStatus
import com.joker.defthand.feature.system.impl.pairing.session.WirelessPairingCodeReceiver
import com.joker.defthand.feature.system.impl.pairing.session.WirelessPairingService

/**
 * 无线调试配对通知。
 *
 * 配对码输入通知携带 RemoteInput，用户停留在系统配对弹窗时可直接在通知栏输入配对码；
 * 配对会话通知以前台服务低优先级常驻，避免切换到系统设置后进程被冻结。
 *
 * @author Joker.X
 */
internal object WirelessPairingNotifier {

    /** 配对通知渠道标识。 */
    private const val CHANNEL_ID = "pairing_code"

    /** 配对会话常驻通知渠道。 */
    const val CHANNEL_ALIVE = "wireless_pairing_alive"

    /** 配对通知标识。 */
    private const val NOTIFY_ID = 4401

    /** 配对会话常驻通知标识。 */
    const val NOTIFY_ALIVE_ID = 4602

    /** RemoteInput 配对码结果键。 */
    const val KEY_CODE = "pairing_code"

    /** 配对端口附加参数键。 */
    const val EXTRA_PORT = "pairing_port"

    /** 完成通知展示时长。 */
    private const val DONE_TIMEOUT_MILLIS = 8_000L

    /** 配对码输入通知有效时长。 */
    private const val INPUT_TIMEOUT_MILLIS = 10 * 60_000L

    /** 静音预通知分组。 */
    private const val QUIET_GROUP = "pairing_quiet"

    /** 通知内容跳转请求码。 */
    private const val REQUEST_CODE_CONTENT = 4610

    /** 配对码回复广播请求码。 */
    private const val REQUEST_CODE_REPLY = 4611

    /** 取消配对操作请求码。 */
    private const val REQUEST_CODE_CANCEL = 4612

    /** 自动读取配对码的宽限时长。 */
    private const val AUTO_READ_GRACE_MILLIS = 5_000L

    /** 未输入配对码时的重复提醒间隔。 */
    private val REALERT_MILLIS = longArrayOf(8_000L, 20_000L, 40_000L)

    /**
     * 配对通知内容。
     *
     * @author Joker.X
     */
    sealed interface PairingNotice {

        /**
         * 等待输入配对码。
         *
         * @param port 已发现的配对端口，未知时为空
         * @param error 上一次配对失败原因，无错误时为空
         * @param quiet 静音预通知，首次展示不响铃
         */
        data class EnterCode(
            val port: Int?,
            val error: String? = null,
            val quiet: Boolean = false,
        ) : PairingNotice

        /** 正在配对或连接。 */
        data object Working : PairingNotice

        /** 配对并连接成功。 */
        data object Done : PairingNotice

        /**
         * 需要用户处理的问题。
         *
         * @param title 问题标题
         */
        data class Problem(val title: String) : PairingNotice

        companion object {

            /**
             * 根据配对状态与发现结果生成通知内容。
             *
             * @param context 上下文
             * @param status 当前配对状态
             * @param discovery 配对服务发现状态
             * @return 通知内容
             */
            fun of(
                context: Context,
                status: WirelessPairingStatus,
                discovery: AdbMdnsDiscovery,
            ): PairingNotice = when (status) {
                WirelessPairingStatus.NotPaired -> EnterCode(
                    port = discovery.portOrNull(),
                    quiet = true,
                )

                WirelessPairingStatus.Pairing,
                WirelessPairingStatus.Connecting,
                -> Working

                WirelessPairingStatus.Running -> Done

                is WirelessPairingStatus.Failed -> when {
                    status.duringPairing -> EnterCode(
                        port = discovery.portOrNull(),
                        error = status.message.ifBlank {
                            context.getString(SystemRes.string.notify_retry_text)
                        },
                    )

                    status.repairable && discovery.portOrNull() != null -> EnterCode(
                        port = discovery.portOrNull(),
                    )

                    else -> Problem(
                        status.message.ifBlank {
                            context.getString(SystemRes.string.notify_failed_title)
                        },
                    )
                }
            }

            /**
             * 生成状态流对应的通知内容与是否结束观察。
             *
             * @param context 上下文
             * @param status 当前配对状态
             * @param discovery 配对服务发现状态
             * @param repairing 是否处于重新配对流程
             * @param submitted 是否已提交配对码
             * @return 通知内容与是否结束观察
             */
            fun follow(
                context: Context,
                status: WirelessPairingStatus,
                discovery: AdbMdnsDiscovery,
                repairing: Boolean,
                submitted: Boolean,
            ): Pair<PairingNotice?, Boolean> {
                if (submitted) return Working to false
                val effective = effectiveStatus(status, repairing)
                val terminal = status is WirelessPairingStatus.Running && !repairing
                return of(context, effective, discovery) to terminal
            }

            /**
             * 计算首次展示通知前的等待时长。
             *
             * 无障碍可用时延迟展示输入通知，为自动读取配对码留出时间。
             *
             * @param notice 通知内容
             * @param autoRead 无障碍是否可用
             * @return 等待时长
             */
            fun delayBefore(notice: PairingNotice, autoRead: Boolean): Long =
                if (notice is EnterCode && autoRead && !notice.quiet) {
                    AUTO_READ_GRACE_MILLIS
                } else {
                    0L
                }

            /**
             * 计算下一次重复提醒的等待时长。
             *
             * @param notice 通知内容
             * @param sent 已发送的提醒次数
             * @return 等待时长，无需提醒时为空
             */
            fun realertAfter(notice: PairingNotice, sent: Int): Long? =
                if (notice is EnterCode && !notice.quiet) {
                    REALERT_MILLIS.getOrNull(sent)
                } else {
                    null
                }
        }
    }

    /**
     * 确保配对通知渠道与常驻通知渠道存在。
     *
     * 仅在渠道缺失时创建，不覆盖用户对已有渠道的调整。
     *
     * @param context 上下文
     * @author Joker.X
     */
    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(SystemRes.string.notify_channel_pairing_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(SystemRes.string.notify_channel_pairing_desc)
                enableVibration(true)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
        ensureAliveChannel(context)
    }

    /**
     * 读取配对通知渠道当前健康状态。
     *
     * 渠道尚未创建时按正常处理，不触发渠道创建或修改。
     *
     * @param context 上下文
     * @return 渠道健康状态
     * @author Joker.X
     */
    fun channelHealth(context: Context): PairingChannelHealth {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return PairingChannelHealth.Ready
        val channel = manager.getNotificationChannel(CHANNEL_ID)
            ?: return PairingChannelHealth.Ready
        return when {
            channel.importance == NotificationManager.IMPORTANCE_NONE -> PairingChannelHealth.Off
            channel.importance >= NotificationManager.IMPORTANCE_HIGH -> PairingChannelHealth.Ready
            else -> PairingChannelHealth.Lowered
        }
    }

    /**
     * 创建配对会话常驻通知渠道。
     *
     * @param context 上下文
     * @author Joker.X
     */
    private fun ensureAliveChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ALIVE) == null) {
            val channel = NotificationChannel(
                CHANNEL_ALIVE,
                context.getString(SystemRes.string.notify_channel_alive_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(
                    SystemRes.string.notify_channel_alive_desc,
                )
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * 展示配对通知。
     *
     * @param context 上下文
     * @param notice 通知内容
     * @author Joker.X
     */
    fun show(context: Context, notice: PairingNotice) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannels(context)
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setCategory(Notification.CATEGORY_STATUS)
        PairingAppLauncher.pendingIntent(context, REQUEST_CODE_CONTENT)?.let(builder::setContentIntent)
        when (notice) {
            is PairingNotice.EnterCode -> {
                val text = notice.error ?: context.getString(
                    SystemRes.string.notify_input_text,
                )
                builder
                    .setContentTitle(
                        context.getString(SystemRes.string.notify_input_title),
                    )
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(text))
                    .setOngoing(true)
                    .setOnlyAlertOnce(false)
                    .setShowWhen(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setTimeoutAfter(INPUT_TIMEOUT_MILLIS)
                    .addAction(buildReplyAction(context, notice.port))
                notice.port?.let { port ->
                    builder.setSubText(
                        context.getString(
                            SystemRes.string.notify_window_found,
                            port,
                        ),
                    )
                }
                if (notice.quiet) {
                    builder
                        .setOnlyAlertOnce(true)
                        .setGroup(QUIET_GROUP)
                        .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
                }
            }

            PairingNotice.Working -> {
                builder
                    .setContentTitle(
                        context.getString(SystemRes.string.notify_working_title),
                    )
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setProgress(0, 0, true)
            }

            PairingNotice.Done -> {
                builder
                    .setContentTitle(
                        context.getString(SystemRes.string.notify_done_title),
                    )
                    .setContentText(
                        context.getString(SystemRes.string.notify_done_text),
                    )
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setTimeoutAfter(DONE_TIMEOUT_MILLIS)
            }

            is PairingNotice.Problem -> {
                builder
                    .setContentTitle(notice.title)
                    .setContentText(
                        context.getString(SystemRes.string.notify_problem_text),
                    )
                    .setAutoCancel(true)
                    .setShowWhen(false)
            }
        }
        runCatching { manager.notify(NOTIFY_ID, builder.build()) }
            .onFailure { AppLogger.d("展示无线调试配对通知失败", it) }
    }

    /**
     * 移除配对通知。
     *
     * @param context 上下文
     * @author Joker.X
     */
    fun cancel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(NOTIFY_ID) }
    }

    /**
     * 构建配对会话常驻通知。
     *
     * @param context 上下文
     * @return 常驻通知
     * @author Joker.X
     */
    fun aliveNotification(context: Context): Notification {
        ensureChannels(context)
        val cancelIntent = Intent(context, WirelessPairingService::class.java)
            .setAction(WirelessPairingService.ACTION_CANCEL)
        val cancelPendingIntent = PendingIntent.getService(
            context,
            REQUEST_CODE_CANCEL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelAction = Notification.Action.Builder(
            null,
            context.getString(SystemRes.string.notify_action_cancel),
            cancelPendingIntent,
        ).build()
        val builder = Notification.Builder(context, CHANNEL_ALIVE)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(context.getString(SystemRes.string.notify_alive_title))
            .setContentText(context.getString(SystemRes.string.notify_alive_text))
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(cancelAction)
        PairingAppLauncher.pendingIntent(context, REQUEST_CODE_CONTENT)?.let(builder::setContentIntent)
        return builder.build()
    }

    /**
     * 构造通知设置跳转意图。
     *
     * 渠道已创建时直达配对通知渠道设置页，否则进入应用通知设置页。
     *
     * @param context 上下文
     * @return 通知设置页跳转意图
     * @author Joker.X
     */
    fun notificationSettingsIntent(context: Context): Intent {
        val manager = context.getSystemService(NotificationManager::class.java)
        val hasChannel = manager?.getNotificationChannel(CHANNEL_ID) != null
        return if (hasChannel) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }

    /**
     * 构建配对码回复动作。
     *
     * @param context 上下文
     * @param port 配对端口
     * @return 通知动作
     * @author Joker.X
     */
    private fun buildReplyAction(context: Context, port: Int?): Notification.Action {
        val replyIntent = Intent(context, WirelessPairingCodeReceiver::class.java).apply {
            port?.let { putExtra(EXTRA_PORT, it) }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REPLY,
            replyIntent,
            flags,
        )
        val remoteInput = RemoteInput.Builder(KEY_CODE)
            .setLabel(context.getString(SystemRes.string.notify_input_label))
            .setAllowFreeFormInput(true)
            .build()
        val actionBuilder = Notification.Action.Builder(
            null,
            context.getString(SystemRes.string.notify_action_input),
            replyPendingIntent,
        ).addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            actionBuilder.setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            actionBuilder.setAuthenticationRequired(false)
        }
        return actionBuilder.build()
    }

}

/**
 * 读取发现端口。
 *
 * @return 已发现服务的端口，其他状态返回空
 * @author Joker.X
 */
private fun AdbMdnsDiscovery.portOrNull(): Int? = (this as? AdbMdnsDiscovery.Found)?.port
