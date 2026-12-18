package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/**
 * 敏感分级的调用确认。
 *
 * 每次敏感调用都通过高优先级通知请求手机主人确认，提供拒绝、仅本次允许与十分钟内允许同类调用三个动作；
 * 超时、通知不可用或服务停止均视为拒绝，不执行工具。
 *
 * @author Joker.X
 */
internal object McpServerConfirmation {

    /** 确认结果。 */
    enum class Outcome {
        /** 用户允许本次调用。 */
        ALLOWED,
        /** 用户拒绝、超时或确认被撤销。 */
        DENIED,
        /** 通知不可用，无法请求确认。 */
        UNAVAILABLE,
    }

    /** 通知动作对应的内部决定。 */
    private enum class Decision { ALLOW, DENY, ALLOW_TIER }

    /** 确认通知渠道标识。 */
    private const val CHANNEL = "defthand_mcp_confirm"
    /** 每次确认的等待秒数。 */
    private const val TIMEOUT_SECONDS = 30L
    /** 同类调用临时授权的有效毫秒数。 */
    private const val TIER_GRANT_MS = 10 * 60 * 1000L
    /** 确认通知标识基数。 */
    private const val NOTIFICATION_ID_BASE = 22_000
    /** 确认动作广播。 */
    internal const val ACTION_DECIDE = "com.joker.defthand.action.MCP_CONFIRM_DECIDE"
    /** 请求标识附加字段。 */
    internal const val EXTRA_REQUEST_ID = "request_id"
    /** 决定附加字段。 */
    internal const val EXTRA_DECISION = "decision"

    /** 确认请求序号。 */
    private val requestIds = AtomicInteger()

    /** 等待用户决定的确认请求。 */
    private val pending = ConcurrentHashMap<Int, CompletableFuture<Decision>>()

    /** 各分级临时授权到期时间，基于单调时钟。 */
    private val tierGrants = ConcurrentHashMap<McpExposureTier, Long>()

    /**
     * 在通知上请求确认一次敏感调用。
     *
     * @param context 应用上下文
     * @param clientName 客户端名称
     * @param toolName 工具名
     * @param tier 工具所属分级
     * @return 确认结果
     */
    fun request(context: Context, clientName: String, toolName: String, tier: McpExposureTier): Outcome {
        val now = SystemClock.elapsedRealtime()
        // 十分钟内已允许同类调用时直接放行
        if ((tierGrants[tier] ?: 0L) > now) return Outcome.ALLOWED
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return Outcome.UNAVAILABLE
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.mcp_host_confirm_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val requestId = requestIds.incrementAndGet()
        val notificationId = NOTIFICATION_ID_BASE + (requestId % 1000)
        val future = CompletableFuture<Decision>()
        pending[requestId] = future
        try {
            /** 构造确认通知动作。 */
            fun action(label: Int, decision: Decision) = Notification.Action.Builder(
                null,
                context.getString(label),
                PendingIntent.getBroadcast(
                    context,
                    requestId * 4 + decision.ordinal,
                    Intent(context, McpServerActionReceiver::class.java)
                        .setAction(ACTION_DECIDE)
                        .putExtra(EXTRA_REQUEST_ID, requestId)
                        .putExtra(EXTRA_DECISION, decision.name),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            ).build()
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(CoreRes.drawable.ic_logo)
                .setContentTitle(context.getString(R.string.mcp_host_confirm_title, clientName, toolName))
                .setContentText(
                    context.getString(
                        R.string.mcp_host_confirm_text,
                        context.getString(tierTitleRes(tier)),
                        TIMEOUT_SECONDS,
                    ),
                )
                .setCategory(Notification.CATEGORY_REMINDER)
                .setOngoing(true)
                .setTimeoutAfter(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS))
                .addAction(action(R.string.mcp_host_confirm_deny, Decision.DENY))
                .addAction(action(R.string.mcp_host_confirm_allow_tier, Decision.ALLOW_TIER))
                .addAction(action(R.string.mcp_host_confirm_allow, Decision.ALLOW))
                .build()
            manager.notify(notificationId, notification)
            val decision = try {
                future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                // 超时未确认按拒绝处理
                Decision.DENY
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                Decision.DENY
            }
            return when (decision) {
                Decision.ALLOW -> Outcome.ALLOWED
                Decision.ALLOW_TIER -> {
                    tierGrants[tier] = SystemClock.elapsedRealtime() + TIER_GRANT_MS
                    Outcome.ALLOWED
                }
                Decision.DENY -> Outcome.DENIED
            }
        } finally {
            pending.remove(requestId)
            manager.cancel(notificationId)
        }
    }

    /**
     * 是否存在等待用户确认的请求。
     *
     * @return 存在未完成确认时为 true
     */
    fun hasPending(): Boolean = pending.isNotEmpty()

    /**
     * 处理用户在通知上的决定。
     *
     * @param requestId 确认请求标识
     * @param decision 决定名称，未知取值按拒绝处理
     */
    fun resolve(requestId: Int, decision: String?) {
        val parsed = Decision.entries.firstOrNull { it.name == decision } ?: Decision.DENY
        pending[requestId]?.complete(parsed)
    }

    /** 服务停止、令牌重新生成或配置切换时撤销全部临时授权并拒绝等待中的确认。 */
    fun reset() {
        tierGrants.clear()
        pending.values.forEach { it.complete(Decision.DENY) }
    }

    /**
     * 获取分级名称的字符串资源。
     *
     * @param tier 工具所属分级
     * @return 分级名称资源标识
     */
    fun tierTitleRes(tier: McpExposureTier): Int = when (tier) {
        McpExposureTier.BASIC -> R.string.mcp_tier_basic
        McpExposureTier.DEVICE_CONTROL -> R.string.mcp_tier_device_control
        McpExposureTier.SCREEN -> R.string.mcp_tier_screen
        McpExposureTier.PERSONAL -> R.string.mcp_tier_personal
        McpExposureTier.CREDENTIALS -> R.string.mcp_tier_credentials
        McpExposureTier.SYSTEM_MODIFY -> R.string.mcp_tier_system_modify
        McpExposureTier.TERMINAL -> R.string.mcp_tier_terminal
        McpExposureTier.WEB -> R.string.mcp_tier_web
    }
}

/**
 * 本地 MCP 服务通知动作的接收端。
 *
 * 只响应本应用通过 PendingIntent 发出的确认决定与停止服务动作；组件未导出，其他应用无法触发。
 *
 * @author Joker.X
 */
internal class McpServerActionReceiver : BroadcastReceiver() {

    /** 分发确认决定或停止服务动作。 */
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            McpServerConfirmation.ACTION_DECIDE -> McpServerConfirmation.resolve(
                intent.getIntExtra(McpServerConfirmation.EXTRA_REQUEST_ID, -1),
                intent.getStringExtra(McpServerConfirmation.EXTRA_DECISION),
            )
            McpServerHost.ACTION_STOP -> McpServerHost.disable(context)
        }
    }
}
