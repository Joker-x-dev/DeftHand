package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** 使用事件查询结果，区分未授权、系统未就绪和有效的空记录。 */
internal sealed interface AgentUsageRead {
    /** 缺少使用情况访问权。 */
    data object Denied : AgentUsageRead

    /** 系统服务暂不可用。 */
    data object Unavailable : AgentUsageRead

    /**
     * 经授权读取的事件。
     * @param events 按时间排列的前后台变化
     */
    data class Granted(val events: List<AgentUsageEvent>) : AgentUsageRead
}

/** 仅查询本次调用指定时间窗口的应用使用事件。 */
internal fun interface AgentUsageSource {
    /**
     * 获取时间窗口内的前后台事件。
     * @param sinceMillis 起始时间戳
     * @return 事件或授权阻塞原因
     */
    suspend fun read(sinceMillis: Long): AgentUsageRead
}

/**
 * 通过应用已获的使用情况访问权读取事件，不需要高级服务。
 * @param context 应用上下文
 */
internal class AndroidAgentUsageSource(private val context: Context) : AgentUsageSource {
    /**
     * 仅保留需要的包名、时间与事件类型。
     * @param sinceMillis 起始时间戳
     * @return 授权仍有效时的查询结果
     */
    @Suppress("DEPRECATION")
    override suspend fun read(sinceMillis: Long): AgentUsageRead = withContext(Dispatchers.IO) {
        if (!CapabilityState.systemGranted(context, Capability.USAGE)) return@withContext AgentUsageRead.Denied
        val manager = context.getSystemService(UsageStatsManager::class.java)
            ?: return@withContext AgentUsageRead.Unavailable
        try {
            val stream = manager.queryEvents(sinceMillis, System.currentTimeMillis())
                ?: return@withContext AgentUsageRead.Unavailable
            val event = UsageEvents.Event()
            val entries = mutableListOf<AgentUsageEvent>()
            while (stream.getNextEvent(event)) {
                ensureActive()
                // 旧版前后台常量与新版恢复、暂停事件共用数值。
                val type = when {
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND -> "ACTIVITY_RESUMED"
                    event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND -> "ACTIVITY_PAUSED"
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        event.eventType == UsageEvents.Event.ACTIVITY_STOPPED -> "ACTIVITY_STOPPED"
                    else -> continue
                }
                entries += AgentUsageEvent(event.packageName ?: continue, event.timeStamp, type)
            }
            if (CapabilityState.systemGranted(context, Capability.USAGE)) {
                AgentUsageRead.Granted(entries)
            } else {
                AgentUsageRead.Denied
            }
        } catch (_: SecurityException) {
            AgentUsageRead.Denied
        }
    }
}
