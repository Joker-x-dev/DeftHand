package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.AlarmClock
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import java.util.Calendar
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 系统时钟应用读写能力的 Android 实现。
 *
 * 创建闹钟与计时器使用 [AlarmClock] 标准 Intent，由系统时钟应用落库；读取按可处理时钟 Intent
 * 的应用包名与常见时钟应用包名依次查询各自的 ContentProvider，取第一个可读来源。
 * 厂商时钟应用不暴露提供者时返回数据不可用，系统拒绝查询时返回权限拒绝，均不抛出异常。
 * 标签与读取结果不写入日志。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
internal class AndroidAgentClockController(
    private val context: Context = AppRuntimeContext.application,
) : AgentClockController {

    /**
     * 创建闹钟。
     *
     * @param spec 闹钟参数
     * @return 写入结果
     * @author Joker.X
     */
    override suspend fun setAlarm(spec: AgentAlarmSpec): AgentClockWrite {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, spec.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, spec.minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            putExtra(AlarmClock.EXTRA_VIBRATE, spec.vibrate)
            spec.label?.let { label -> putExtra(AlarmClock.EXTRA_MESSAGE, label) }
            if (spec.repeatDays.isNotEmpty()) {
                putIntegerArrayListExtra(
                    AlarmClock.EXTRA_DAYS,
                    ArrayList(spec.repeatDays.map(::calendarDayOf)),
                )
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return submit(intent, AlarmClock.ACTION_SHOW_ALARMS)
    }

    /**
     * 创建计时器。
     *
     * @param spec 计时器参数
     * @return 写入结果
     * @author Joker.X
     */
    override suspend fun setTimer(spec: AgentTimerSpec): AgentClockWrite {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, spec.durationSeconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            spec.label?.let { label -> putExtra(AlarmClock.EXTRA_MESSAGE, label) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return submit(intent, AlarmClock.ACTION_SHOW_TIMERS)
    }

    /**
     * 读取时钟应用中的闹钟。
     *
     * @return 读取结果
     * @author Joker.X
     */
    override suspend fun readAlarms(): AgentAlarmRead {
        val read = queryClockTable(AlarmClock.ACTION_SET_ALARM, ALARM_PATHS) { cursor ->
            readAlarms(cursor)
        }
        return when (read) {
            is AgentClockTable.Data -> AgentAlarmRead.Data(read.entries)
            AgentClockTable.PermissionDenied -> AgentAlarmRead.PermissionDenied
            AgentClockTable.Unavailable -> AgentAlarmRead.Unavailable
        }
    }

    /**
     * 读取时钟应用中的计时器。
     *
     * @return 读取结果
     * @author Joker.X
     */
    override suspend fun readTimers(): AgentTimerRead {
        val read = queryClockTable(AlarmClock.ACTION_SET_TIMER, TIMER_PATHS) { cursor ->
            readTimers(cursor)
        }
        return when (read) {
            is AgentClockTable.Data -> AgentTimerRead.Data(read.entries)
            AgentClockTable.PermissionDenied -> AgentTimerRead.PermissionDenied
            AgentClockTable.Unavailable -> AgentTimerRead.Unavailable
        }
    }

    /**
     * 提交标准时钟 Intent，直达动作不可用时退回到时钟页面。
     *
     * 直达动作由时钟应用直接落库；退回只打开时钟页面，不创建条目，调用方必须按
     * [AgentClockWrite.UiFallback] 告知模型需要用户手动确认。
     *
     * @param intent 直达时钟 Intent
     * @param fallbackAction 打开时钟页面的动作
     * @return 写入结果
     * @author Joker.X
     */
    private fun submit(intent: Intent, fallbackAction: String): AgentClockWrite {
        if (canHandle(intent)) {
            return runCatching {
                context.startActivity(intent)
                AgentClockWrite.Accepted
            }.getOrElse { error ->
                if (error is ActivityNotFoundException) AgentClockWrite.Unavailable else AgentClockWrite.Rejected
            }
        }
        val fallback = Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!canHandle(fallback)) return AgentClockWrite.Unavailable
        return runCatching {
            context.startActivity(fallback)
            AgentClockWrite.UiFallback
        }.getOrElse { error ->
            if (error is ActivityNotFoundException) AgentClockWrite.Unavailable else AgentClockWrite.Rejected
        }
    }

    /**
     * 判断是否有应用声明处理该 Intent。
     *
     * @param intent 待处理 Intent
     * @return 存在可处理应用时为 true
     * @author Joker.X
     */
    private fun canHandle(intent: Intent): Boolean {
        val manager = context.packageManager
        if (runCatching { manager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull() != null) {
            return true
        }
        return runCatching {
            manager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
    }

    /**
     * 依次查询候选时钟提供者，返回第一个可读来源的数据。
     *
     * @param action 用于解析时钟应用包名的动作
     * @param paths 提供者路径候选
     * @param parse 游标解析函数
     * @return 查询结果
     * @author Joker.X
     */
    private fun <T> queryClockTable(
        action: String,
        paths: List<String>,
        parse: (Cursor) -> List<T>,
    ): AgentClockTable<T> {
        val authorities = candidateAuthorities(action)
        var permissionDenied = false
        authorities.forEach { authority ->
            paths.forEach { path ->
                val uri = Uri.parse("content://" + authority + "/" + path)
                val cursor = try {
                    context.contentResolver.query(uri, null, null, null, null)
                } catch (_: SecurityException) {
                    permissionDenied = true
                    null
                } catch (_: RuntimeException) {
                    null
                }
                if (cursor != null) {
                    val entries = cursor.use { open -> runCatching { parse(open) }.getOrNull() }
                    if (entries != null) return AgentClockTable.Data(entries)
                }
            }
        }
        return if (permissionDenied) AgentClockTable.PermissionDenied else AgentClockTable.Unavailable
    }

    /**
     * 构造时钟应用包名候选。
     *
     * @param action 时钟动作
     * @return 去重后的包名列表
     * @author Joker.X
     */
    private fun candidateAuthorities(action: String): List<String> {
        val handlers = runCatching {
            context.packageManager.queryIntentActivities(Intent(action), 0)
                .map { info -> info.activityInfo.packageName }
        }.getOrDefault(emptyList())
        return (handlers + KNOWN_CLOCK_PACKAGES).distinct()
    }

    /**
     * 解析闹钟游标。
     *
     * @param cursor 闹钟游标
     * @return 闹钟列表
     * @author Joker.X
     */
    private fun readAlarms(cursor: Cursor): List<AgentAlarmEntry> {
        val entries = mutableListOf<AgentAlarmEntry>()
        while (cursor.moveToNext()) {
            val hour = cursor.intColumn(COLUMN_HOUR) ?: continue
            val minute = cursor.intColumn(COLUMN_MINUTES, COLUMN_MINUTE) ?: continue
            if (hour !in 0..23 || minute !in 0..59) continue
            entries += AgentAlarmEntry(
                id = cursor.longColumn(COLUMN_ID) ?: entries.size.toLong(),
                hour = hour,
                minute = minute,
                repeatDays = parseRepeatDays(cursor.stringColumn(COLUMN_DAYS)),
                enabled = (cursor.intColumn(COLUMN_ENABLED) ?: 1) != 0,
                label = cursor.stringColumn(COLUMN_LABEL, COLUMN_MESSAGE).orEmpty(),
                vibrate = (cursor.intColumn(COLUMN_VIBRATE) ?: 1) != 0,
            )
        }
        return entries
    }

    /**
     * 解析计时器游标。
     *
     * @param cursor 计时器游标
     * @return 计时器列表
     * @author Joker.X
     */
    private fun readTimers(cursor: Cursor): List<AgentTimerEntry> {
        val entries = mutableListOf<AgentTimerEntry>()
        while (cursor.moveToNext()) {
            val remaining = remainingSeconds(cursor) ?: continue
            entries += AgentTimerEntry(
                id = cursor.longColumn(COLUMN_ID) ?: entries.size.toLong(),
                remainingSeconds = remaining,
                paused = isTimerPaused(cursor.stringColumn(*TIMER_STATE_COLUMNS)),
                label = cursor.stringColumn(COLUMN_LABEL, COLUMN_MESSAGE).orEmpty(),
            )
        }
        return entries
    }

    /**
     * 读取计时器剩余秒数。
     *
     * 毫秒列名直接按毫秒换算；剩余时间列名无法从命名判定单位，大于一天的取值按毫秒处理，
     * 避免厂商以毫秒落库时被当成秒数。
     *
     * @param cursor 计时器游标
     * @return 剩余秒数，列缺失时为 null
     * @author Joker.X
     */
    private fun remainingSeconds(cursor: Cursor): Long? {
        cursor.longColumn(*TIMER_MILLIS_COLUMNS)?.let { value ->
            return (value / 1_000L).coerceAtLeast(0L)
        }
        val value = cursor.longColumn(*TIMER_SECONDS_COLUMNS) ?: return null
        return if (value > MILLIS_THRESHOLD) value / 1_000L else value.coerceAtLeast(0L)
    }

    /**
     * 判断计时器是否暂停。
     *
     * @param value 状态列文本
     * @return 暂停时为 true
     * @author Joker.X
     */
    private fun isTimerPaused(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val normalized = value.trim().lowercase()
        return normalized == "1" || normalized == "true" || normalized == "paused" ||
            normalized.contains("pause")
    }

    /**
     * 解析重复星期。
     *
     * 兼容整数位掩码与逗号分隔的星期名两种落库方式，位掩码按系统 Calendar 常量解释。
     *
     * @param value 重复星期列文本
     * @return 重复星期列表
     * @author Joker.X
     */
    private fun parseRepeatDays(value: String?): List<AgentAlarmDay> {
        if (value.isNullOrBlank()) return emptyList()
        val mask = value.trim().toLongOrNull()
        if (mask != null) {
            return AgentAlarmDay.entries.filter { day -> mask and calendarDayOf(day).toLong() != 0L }
        }
        val tokens = value.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { token -> token.isNotEmpty() }
        return AgentAlarmDay.entries.filter { day -> day.schemaValue in tokens }
    }

    /**
     * 把重复星期转换为系统 Calendar 常量。
     *
     * @param day 重复星期
     * @return Calendar 星期常量
     * @author Joker.X
     */
    private fun calendarDayOf(day: AgentAlarmDay): Int = when (day) {
        AgentAlarmDay.MONDAY -> Calendar.MONDAY
        AgentAlarmDay.TUESDAY -> Calendar.TUESDAY
        AgentAlarmDay.WEDNESDAY -> Calendar.WEDNESDAY
        AgentAlarmDay.THURSDAY -> Calendar.THURSDAY
        AgentAlarmDay.FRIDAY -> Calendar.FRIDAY
        AgentAlarmDay.SATURDAY -> Calendar.SATURDAY
        AgentAlarmDay.SUNDAY -> Calendar.SUNDAY
    }

    /**
     * 读取文本列。
     *
     * @param names 候选列名，按顺序取第一个存在的列
     * @return 列文本，列缺失或为 null 时为 null
     * @author Joker.X
     */
    private fun Cursor.stringColumn(vararg names: String): String? {
        names.forEach { name ->
            val index = getColumnIndex(name)
            if (index >= 0 && !isNull(index)) return getString(index)
        }
        return null
    }

    /**
     * 读取整数列。
     *
     * @param names 候选列名
     * @return 列整数，列缺失时为 null
     * @author Joker.X
     */
    private fun Cursor.intColumn(vararg names: String): Int? {
        names.forEach { name ->
            val index = getColumnIndex(name)
            if (index >= 0 && !isNull(index)) return getInt(index)
        }
        return null
    }

    /**
     * 读取长整数列。
     *
     * @param names 候选列名
     * @return 列值，列缺失时为 null
     * @author Joker.X
     */
    private fun Cursor.longColumn(vararg names: String): Long? {
        names.forEach { name ->
            val index = getColumnIndex(name)
            if (index >= 0 && !isNull(index)) return getLong(index)
        }
        return null
    }

    /** 已知时钟应用包名、提供者路径与列名。 */
    private companion object {

        /** 常见时钟应用包名，用作时钟 Intent 无法解析时的补充候选。 */
        val KNOWN_CLOCK_PACKAGES = listOf(
            "com.android.deskclock",
            "com.google.android.deskclock",
            "com.coloros.alarmclock",
            "com.oplus.alarmclock",
            "com.oneplus.deskclock",
            "com.miui.clock",
        )

        /** 闹钟提供者路径。 */
        val ALARM_PATHS = listOf("alarms")

        /** 计时器提供者路径。 */
        val TIMER_PATHS = listOf("timers", "timer")

        /** 闹钟标记列。 */
        const val COLUMN_ID = "_id"

        /** 小时列。 */
        const val COLUMN_HOUR = "hour"

        /** 分钟列。 */
        const val COLUMN_MINUTES = "minutes"

        /** 分钟列别名。 */
        const val COLUMN_MINUTE = "minute"

        /** 重复星期列。 */
        const val COLUMN_DAYS = "days_of_week"

        /** 启用列。 */
        const val COLUMN_ENABLED = "enabled"

        /** 标签列。 */
        const val COLUMN_LABEL = "label"

        /** 标签列别名。 */
        const val COLUMN_MESSAGE = "message"

        /** 振动列。 */
        const val COLUMN_VIBRATE = "vibrate"

        /** 计时器剩余毫秒列。 */
        val TIMER_MILLIS_COLUMNS = arrayOf("remaining_millis", "remaining_ms", "millis_left")

        /** 计时器剩余时间列，单位由取值推断。 */
        val TIMER_SECONDS_COLUMNS = arrayOf("remaining_time", "remaining")

        /** 计时器状态候选列。 */
        val TIMER_STATE_COLUMNS = arrayOf("paused", "is_paused", "state", "status")

        /** 判定剩余时间按毫秒处理的阈值（一天秒数）。 */
        const val MILLIS_THRESHOLD = 86_400L
    }
}

/**
 * 时钟数据查询结果。
 *
 * @param T 数据行类型
 * @author Joker.X
 */
private sealed interface AgentClockTable<out T> {

    /**
     * 查询成功。
     *
     * @param entries 数据行
     * @author Joker.X
     */
    data class Data<T>(val entries: List<T>) : AgentClockTable<T>

    /** 系统拒绝查询。 */
    data object PermissionDenied : AgentClockTable<Nothing>

    /** 没有可读的时钟提供者。 */
    data object Unavailable : AgentClockTable<Nothing>
}
