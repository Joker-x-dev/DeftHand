package com.joker.defthand.feature.ai.impl.runtime.chat

import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 本机感知偏好，时间戳限制首次开启前的历史回溯。
 * @property enabled 后台关注
 * @property sources 本机多源感知
 * @property notify 重要进展通知
 * @property excluded 不参与感知的应用
 * @property pendingAlert 尚未送达的重要进展提醒
 * @property since 已处理到的时间
 */
@Serializable
internal data class MindSettings(
    val enabled: Boolean = false,
    val sources: Boolean = false,
    val notify: Boolean = false,
    val excluded: Set<String> = setOf(
        "android", "com.android.providers.downloads", "com.android.systemui", "com.baidu.input",
        "com.google.android.inputmethod.latin", "com.sohu.inputmethod.sogouoem",
    ),
    val since: Long = 0,
    val pendingAlert: Boolean = false,
) {
    companion object {
        /** @param text 每行一个应用包名
         * @return 去重列表，包含非法名称时返回空引用
         */
        fun packages(text: String): Set<String>? {
            val names = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val pattern = Regex("[A-Za-z][A-Za-z0-9_]*(?:[.][A-Za-z][A-Za-z0-9_]*)*")
            return names.takeIf { it.size <= 256 && it.all { name -> name.length <= 255 && pattern.matches(name) } }
        }
    }
}

/**
 * 感知设置和调度共享同一开关。独立键不参与文档枚举。
 * @param context 应用上下文
 * @param store 本地存储
 */
@Singleton
internal class MindSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AgentMemoryStore,
) {
    /** 系统调度器。 */
    private val scheduler = context.getSystemService(JobScheduler::class.java)!!
    /** 最近一次成功保存的偏好。 */
    private val current = MutableStateFlow(runCatching {
        store.read(KEY)?.let { Json.decodeFromString<MindSettings>(it) }
    }.getOrNull() ?: MindSettings())
    /** 面板与服务共享状态。 */
    val settings = current.asStateFlow()

    init {
        // 应用更新或系统清理调度记录后，恢复已获授权的周期任务。
        if (current.value.enabled && scheduler.getPendingJob(PERIODIC) == null) {
            runCatching { schedule(periodic = true) }
        }
    }

    /** @param change 设置变换
     * @return 保存与调度是否成功
     */
    @Synchronized
    fun update(change: (MindSettings) -> MindSettings): Boolean {
        val old = current.value
        val changed = change(old)
        val requested = if (changed.enabled && changed.notify) changed else changed.copy(pendingAlert = false)
        val next = if (requested.enabled && !old.enabled) requested.copy(since = System.currentTimeMillis()) else requested
        return runCatching {
            if (next.enabled && !old.enabled) check(schedule(periodic = true))
            store.write(KEY, Json.encodeToString(next))
            current.value = next
            if (!next.enabled) {
                scheduler.cancel(PERIODIC)
                scheduler.cancel(AFTER_CHAT)
            }
            if (!next.enabled || !next.notify) context.getSystemService(NotificationManager::class.java)?.cancel(ALERT)
        }.onFailure {
            if (!old.enabled) scheduler.cancel(PERIODIC)
        }.isSuccess
    }

    /** 会话完成后合并相邻轮次，避免为每条消息启动常驻服务。 */
    @Synchronized
    fun afterChat() {
        if (current.value.enabled) runCatching { schedule(periodic = false) }
    }

    /** @param periodic 是否为设备空闲任务
     * @return 系统是否接受任务
     */
    private fun schedule(periodic: Boolean): Boolean {
        val job = JobInfo.Builder(if (periodic) PERIODIC else AFTER_CHAT, ComponentName(context, MindJobService::class.java))
        if (periodic) job.setPeriodic(60 * 60_000L).setRequiresDeviceIdle(true).setPersisted(true)
        else job.setMinimumLatency(15_000L)
        return scheduler.schedule(job.build()) == JobScheduler.RESULT_SUCCESS
    }

    companion object {
        private const val KEY = "mind-preferences-v1"
        private const val PERIODIC = 6714301
        private const val AFTER_CHAT = 6714302
        const val ALERT = 6714303
    }
}
