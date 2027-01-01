package com.joker.defthand.feature.ai.impl.runtime.chat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.ContentUris
import android.provider.CalendarContract
import java.time.LocalDate
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentNotificationEntry
import androidx.core.app.NotificationCompat
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.impl.R
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScope
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryWriteResult
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentNotificationRead
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentNotificationRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.MindMarkdownStructuredCodec as Codec
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 对话结束和设备空闲时执行离线整理。通知、日历内容不发往模型。 */
@AndroidEntryPoint
internal class MindJobService : JobService() {
    /** 持久化任务配置。 */
    @Inject lateinit var preferences: MindSettingsRepository
    /** 最近会话索引。 */
    @Inject lateinit var chats: AiConversationRepository
    /** 会话原始消息。 */
    @Inject lateinit var messages: AiConversationMessageRepository
    /** 共享文档存储。 */
    @Inject lateinit var memory: AgentMemoryRepository
    /** 只读的当前通知快照。 */
    @Inject lateinit var notifications: AgentNotificationRepository

    /** 两类调度共用串行提交锁。 */
    private val mutex = Mutex()
    /** 随系统服务销毁终止所有任务。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** 任务 ID 对应的执行协程。 */
    private val jobs = mutableMapOf<Int, Job>()

    /** @param params 系统任务参数
     * @return 是否异步完成
     */
    override fun onStartJob(params: JobParameters): Boolean {
        jobs[params.jobId] = scope.launch {
            val retry = try {
                withContext(Dispatchers.IO) { mutex.withLock { collectSignals() } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                preferences.settings.value.enabled
            }
            jobs.remove(params.jobId)
            jobFinished(params, retry)
        }
        return true
    }

    /** @param params 被停止的任务
     * @return 总开关关闭后不再调度
     */
    override fun onStopJob(params: JobParameters): Boolean {
        jobs.remove(params.jobId)?.cancel()
        return preferences.settings.value.enabled
    }

    /** 回收运行中的读取任务。 */
    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** @return 本批提交后是否需要继续调度剩余消息 */
    private suspend fun collectSignals(): Boolean {
        val settings = preferences.settings.value
        if (!settings.enabled) return false
        val now = System.currentTimeMillis()
        val focus = memory.scoped(AgentMemoryScope.Focus)
        val snapshot = focus.snapshot()
        // 会话更新时间不能代替消息时间，跨会话按消息时间选择最早一批。
        var candidates = emptyList<Pair<Long, String>>()
        for (chat in chats.listConversations()) {
            if (chat.parentConversationId != null || chat.updatedAt < settings.since) continue
            val incoming = messages.messages(chat.id).asSequence()
                .filter { it.type == AiMessageTypes.USER && it.createdAt > settings.since && it.createdAt <= now }
                .map { it.createdAt to it.content.trim() }
                .filter { MindPulse.eligible(it.second) }
            candidates = MindSignals.batch(candidates + incoming)
        }
        val follow = candidates.map { it.second }.distinct()
        val through = if (candidates.size >= MindSignals.BATCH_SIZE) candidates.last().first else now
        val updates = mutableSetOf<String>()
        // 本机信号仅保留日期和类型，原文不写入长期记忆。
        val date = LocalDate.now()
        val important = mutableSetOf<String>()
        val sources = settings.sources && sourcesAllowed()
        if (sources) {
            val entries = notifications.currentNotifications(null, 80) as? AgentNotificationRead.Granted
            if (entries != null && MindSignals.changed(entries.notifications, settings, packageName, through)) {
                important += "$date " + getString(R.string.mind_signal_change)
            }
            if (calendarConflict(now)) {
                important += "$date " + getString(R.string.mind_signal_conflict)
            }
            if (memory.briefNames().take(20).any { slug ->
                    memory.scoped(AgentMemoryScope.Brief(slug)).snapshot().content.lineSequence()
                        .any { it.trimStart().startsWith("- [ ] ") }
                }) updates += getString(R.string.mind_signal_note)
        }
        var text = snapshot.content
        for (item in follow) text = Codec.upsertSectionItem(text, Codec.FOCUS_SECTION_ACTIVE, item).content
        val beforeImportant = text
        for (item in important) text = Codec.upsertSectionItem(text, Codec.FOCUS_SECTION_CONTEXT, item).content
        val shouldNotify = text != beforeImportant || (text != snapshot.content && follow.any {
            it.contains("紧急") || it.contains("重要")
        })
        for (item in updates) text = Codec.upsertSectionItem(text, Codec.FOCUS_SECTION_CONTEXT, item).content
        // 与用户关停、修改排除项互斥，旧任务不得覆盖新设置。
        synchronized(preferences) {
            if (preferences.settings.value != settings || (sources && !sourcesAllowed())) return false
            // 文档写入与系统通知无法原子提交，写入前记录待发送标记。
            val pending = settings.notify && (shouldNotify || settings.pendingAlert)
            if (pending && !settings.pendingAlert) check(preferences.update { it.copy(pendingAlert = true) })
            if (text != snapshot.content) {
                check(focus.saveDocument(snapshot.revision, text) is AgentMemoryWriteResult.Success)
            }
            val delivered = pending && CapabilityState.isGranted(Capability.NOTIFY) && postAlert()
            check(preferences.update { it.copy(since = through, pendingAlert = pending && !delivered) })
        }
        return through < now
    }

    /** @return 本机信号所需授权是否仍然有效 */
    private fun sourcesAllowed() = CapabilityState.isGranted(Capability.LISTENER) &&
        CapabilityState.isGranted(Capability.CALENDAR_READ)

    /** @param now 查询起点
     * @return 未来一天是否有重叠的忙碌日程，不读取日程标题
     */
    private fun calendarConflict(now: Long): Boolean {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, now)
        ContentUris.appendId(uri, now + 86_400_000L)
        return contentResolver.query(
            uri.build(), arrayOf("begin", "end"),
            "allDay=0 AND availability!=1 AND (eventStatus IS NULL OR eventStatus!=2) AND visible=1", null, "begin ASC",
        )?.use { cursor ->
            var end = now
            while (cursor.moveToNext()) {
                if (cursor.getLong(1) <= now) continue
                if (cursor.getLong(0).coerceAtLeast(now) < end) return@use true
                end = cursor.getLong(1)
            }
            false
        } ?: false
    }

    /**
     * 锁屏和系统通知均不暴露原始对话或日历内容。
     * @return 系统是否接受发送请求
     */
    private fun postAlert(): Boolean {
        val manager = getSystemService(NotificationManager::class.java) ?: return false
        val channel = "mind-progress"
        val title = getString(R.string.ai_memory_title)
        manager.createNotificationChannel(NotificationChannel(channel, title, NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE
        ) return false
        manager.notify(MindSettingsRepository.ALERT, NotificationCompat.Builder(this, channel)
            .setSmallIcon(CoreRes.drawable.ic_logo).setContentTitle(title)
            .setContentText(getString(R.string.mind_signal_alert)).setOnlyAlertOnce(true).setAutoCancel(true).build())
        return true
    }
}

/** 仅识别时间变动，不持久化通知原文。 */
internal object MindSignals {
    /** 单批目标数量，同毫秒消息整体提交。 */
    const val BATCH_SIZE = 20

    /**
     * @param messages 跨会话候选消息及其创建时间
     * @return 最早一批消息，保留边界时间的全部记录
     */
    fun batch(messages: List<Pair<Long, String>>): List<Pair<Long, String>> {
        val ordered = messages.sortedBy { it.first }
        val boundary = ordered.getOrNull(BATCH_SIZE - 1)?.first ?: return ordered
        return ordered.takeWhile { it.first <= boundary }
    }


    /**
     * @param entries 系统当前通知
     * @param settings 处理范围与时间水位
     * @param self 应用自身包名
     * @param now 处理截止时间
     * @return 是否存在未被排除的新变动
     */
    fun changed(entries: List<AgentNotificationEntry>,
                settings: MindSettings, self: String, now: Long): Boolean =
        settings.enabled && settings.sources && entries.any {
            val time = it.postTimeMillis ?: return@any false
            it.packageName != self && it.packageName !in settings.excluded &&
                time > settings.since && time <= now &&
                Regex("改期|延期|时间变更|提前至|推迟至|航班取消|rescheduled|postponed", RegexOption.IGNORE_CASE)
                    .containsMatchIn(it.title + " " + it.text)
        }
}
