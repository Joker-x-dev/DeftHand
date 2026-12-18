package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraft
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealthSnapshot

/** 定时任务界面预览使用的固定数据，不访问仓库与真实时钟。 */
internal object ScheduledTaskPreviewData {
    /** 预览时间基准。 */
    val NOW = 1_800_000_000_000L

    /** 每天晚间简报，启用并已有运行记录。 */
    val evening = ScheduledTask(
        id = "evening",
        name = "Evening briefing",
        prompt = "Summarize today's important notifications and tomorrow's schedule into a one-screen evening briefing.",
        enabled = true,
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0),
        deliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
        sessionMode = ScheduledTaskSessionMode.DEDICATED,
        nextRunAt = NOW + 46 * 60_000L,
        lastRunAt = NOW - 23 * 3600_000L,
        lastStatus = ScheduledTaskRunStatus.DELIVERED,
        lastSummary = "6 important notifications today; review tomorrow at 09:30, remember your laptop.",
        memo = "Checked up to 22:00; 6 unread notifications.",
        capabilities = ScheduledTaskCapabilities(browserTools = true, deviceReadTools = true, terminalTools = false, mcpTools = false),
        createdAt = NOW - 5 * 86400_000L,
        updatedAt = NOW - 3600_000L,
    )

    /** 只在发现变化时提醒的网页监控任务。 */
    val watcher = ScheduledTask(
        id = "watcher",
        name = "Restock radar",
        prompt = "Check the product page for restocks; report the price and link when it is back, then update the task memo.",
        enabled = true,
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 240),
        deliveryMode = ScheduledTaskDeliveryMode.ON_CHANGE,
        capabilities = ScheduledTaskCapabilities(browserTools = true, deviceReadTools = false, terminalTools = false, mcpTools = false, guiTools = true),
        nextRunAt = NOW + 4 * 3600_000L,
        lastRunAt = NOW - 2 * 3600_000L,
        lastStatus = ScheduledTaskRunStatus.NO_CHANGE,
        lastSummary = "已检查，库存在线，无变化。",
        memo = "Baseline price 199, in stock.",
        createdAt = NOW - 3 * 86400_000L,
        updatedAt = NOW - 2 * 3600_000L,
    )

    /** 连续失败后自动停用的每周复盘任务。 */
    val paused = ScheduledTask(
        id = "paused",
        name = "Weekly review",
        prompt = "Summarize this week's finished and unfinished work into three review points.",
        enabled = false,
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKLY, hour = 9, minute = 30, daysOfWeek = setOf(1, 5)),
        deliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
        sessionMode = ScheduledTaskSessionMode.ISOLATED,
        autoDisabledReason = "Paused after 5 consecutive failures to avoid repeated retries and battery drain",
        consecutiveFailures = 5,
        lastRunAt = NOW - 86400_000L,
        lastStatus = ScheduledTaskRunStatus.FAILED,
        lastSummary = "请求超时，未能完成复盘。",
        quietHours = ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30),
        capabilities = ScheduledTaskCapabilities(browserTools = false, deviceReadTools = true, terminalTools = false, mcpTools = false),
        createdAt = NOW - 14 * 86400_000L,
        updatedAt = NOW - 86400_000L,
    )

    /** 运行时间线。 */
    val runs = listOf(
        ScheduledTaskRun(
            id = "run1",
            taskId = "evening",
            triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
            scheduledForAt = NOW - 23 * 3600_000L,
            startedAt = NOW - 23 * 3600_000L,
            finishedAt = NOW - 23 * 3600_000L + 48_000L,
            status = ScheduledTaskRunStatus.DELIVERED,
            summary = "6 important notifications today; review tomorrow at 09:30, remember your laptop.",
            notified = true,
            archiveConversationKey = "conv-1",
            modelLabel = "DeepSeek / deepseek-chat",
        ),
        ScheduledTaskRun(
            id = "run2",
            taskId = "evening",
            triggerSource = ScheduledTaskTriggerSource.MISFIRE_CATCHUP,
            scheduledForAt = NOW - 47 * 3600_000L,
            startedAt = NOW - 47 * 3600_000L + 900_000L,
            finishedAt = NOW - 47 * 3600_000L + 945_000L,
            status = ScheduledTaskRunStatus.FAILED,
            summary = "Network unavailable; could not fetch tomorrow's schedule.",
            notified = true,
            archiveConversationKey = "conv-2",
            modelLabel = "DeepSeek / deepseek-chat",
        ),
        ScheduledTaskRun(
            id = "run3",
            taskId = "evening",
            triggerSource = ScheduledTaskTriggerSource.MANUAL,
            scheduledForAt = null,
            startedAt = NOW - 72 * 3600_000L,
            finishedAt = NOW - 72 * 3600_000L + 31_000L,
            status = ScheduledTaskRunStatus.DELIVERED,
            summary = "Completed a manual trial; the briefing looks good.",
            notified = false,
            archiveConversationKey = "conv-3",
            modelLabel = "DeepSeek / deepseek-chat",
        ),
    )

    /** 完整可用的后台环境快照。 */
    val healthOk = ScheduledTaskHealthSnapshot(batteryUnrestricted = true, exactAlarmAllowed = true, notificationsEnabled = true)

    /** 尚待处理的授权快照。 */
    val healthIssues = ScheduledTaskHealthSnapshot(batteryUnrestricted = false, exactAlarmAllowed = false, notificationsEnabled = true)

    /** 每天早间摘要草稿。 */
    val dailyDraft = ScheduledTaskDraft(
        name = "Weekday morning digest",
        prompt = "Combine today's schedule, weather and follow-ups into a one-screen morning digest.",
        triggerKind = ScheduledTaskTriggerKind.WEEKDAYS,
        hour = "07",
        minute = "30",
        deliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
        capabilities = ScheduledTaskCapabilities(browserTools = true, deviceReadTools = true, terminalTools = false, mcpTools = false),
    )

    /** 网页监控草稿。 */
    val watcherDraft = ScheduledTaskDraft(
        name = "Restock radar",
        prompt = "Check the product page for restocks; report the price and link when it is back, then update the task memo.",
        triggerKind = ScheduledTaskTriggerKind.CRON,
        cronExpression = "0 */4 * * *",
        timezoneId = "Asia/Shanghai",
        deliveryMode = ScheduledTaskDeliveryMode.ON_CHANGE,
        sessionMode = ScheduledTaskSessionMode.DEDICATED,
        quietEnabled = true,
        quietStart = "23:00",
        quietEnd = "07:30",
        capabilities = ScheduledTaskCapabilities(browserTools = true, deviceReadTools = false, terminalTools = false, mcpTools = false),
    )
}

