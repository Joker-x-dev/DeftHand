package com.joker.defthand.feature.ai.api.model.scheduled

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.R as AiApiRes
import java.util.Locale

/**
 * 定时任务文案解析入口。
 *
 * 计算引擎不直接依赖 Android 资源系统；默认实现从应用上下文读取字符串资源，
 * 未挂载上下文时使用内置中文文案，纯函数单元测试无需构造资源环境。
 */
interface ScheduledTaskTexts {
    /** 读取普通字符串资源。 */
    fun get(id: Int, vararg args: Any): String
    /** 读取带数量选择的复数资源。 */
    fun quantity(id: Int, quantity: Int, vararg args: Any): String

    companion object {
        /** 返回默认文案解析实现。 */
        fun default(): ScheduledTaskTexts = DefaultScheduledTaskTexts
    }
}

/** 默认文案解析：有应用上下文时读取资源，否则回落为内置中文文案。 */
internal object DefaultScheduledTaskTexts : ScheduledTaskTexts {
    override fun get(id: Int, vararg args: Any): String {
        val app = AppRuntimeContext.applicationOrNull
        val raw = if (app != null) runCatching { app.getString(id, *args) }.getOrNull() else null
        return raw ?: fallback(id, args)
    }

    override fun quantity(id: Int, quantity: Int, vararg args: Any): String {
        val app = AppRuntimeContext.applicationOrNull
        val raw = if (app != null) runCatching { app.resources.getQuantityString(id, quantity, *args) }.getOrNull() else null
        return raw ?: fallback(id, args, quantity)
    }

    private fun fallback(id: Int, args: Array<out Any>, quantity: Int = 0): String {
        val text = when (id) {
            AiApiRes.plurals.ai_scheduled_auto_disabled_consecutive_failures -> "连续失败 %1${'$'}d 次，已自动暂停以避免反复耗电与重试".replace("%1${'$'}d", quantity.toString())
            AiApiRes.string.ai_scheduled_error_invalid_timezone -> "时区标识无效：%1${'$'}s"
            AiApiRes.string.ai_scheduled_error_once_time_required -> "请设置一次性任务的触发时间"
            AiApiRes.string.ai_scheduled_error_once_time_in_past -> "一次性任务的触发时间必须晚于当前时间"
            AiApiRes.string.ai_scheduled_error_time_out_of_range -> "时间超出有效范围"
            AiApiRes.string.ai_scheduled_error_weekly_days_required -> "请至少选择一个重复星期"
            AiApiRes.string.ai_scheduled_error_interval_out_of_range -> "固定间隔需在 %1${'$'}d 分钟到 7 天之间"
            AiApiRes.string.ai_scheduled_error_cron_invalid -> "Cron 表达式无效，需为 5 段格式（分 时 日 月 周）"
            AiApiRes.string.ai_scheduled_error_cron_no_future_run -> "该 Cron 表达式在未来 4 年内没有可触发的时间"
            AiApiRes.string.ai_scheduled_skip_quiet_hours -> "当前处于免打扰时段，已跳过本次执行"
            AiApiRes.string.ai_scheduled_skip_misfire_policy -> "已错过预定触发时间，按策略跳过"
            AiApiRes.string.ai_scheduled_skip_misfire_window_expired -> "错过触发时间超过补跑窗口，已跳过"
            AiApiRes.string.ai_scheduled_schedule_once_unset -> "一次性任务"
            AiApiRes.string.ai_scheduled_schedule_daily -> "每天 %1${'$'}s"
            AiApiRes.string.ai_scheduled_schedule_weekdays -> "工作日 %1${'$'}s"
            AiApiRes.string.ai_scheduled_schedule_weekends -> "周末 %1${'$'}s"
            AiApiRes.string.ai_scheduled_schedule_weekly_generic -> "每周 %1${'$'}s"
            AiApiRes.string.ai_scheduled_schedule_weekly_days -> "每%1${'$'}s %2${'$'}s"
            AiApiRes.string.ai_scheduled_day_list_separator -> "、"
            AiApiRes.string.ai_scheduled_schedule_cron -> "Cron · %1${'$'}s"
            AiApiRes.string.ai_scheduled_cron_unset -> "未配置"
            AiApiRes.string.ai_scheduled_weekday_short_mon -> "周一"
            AiApiRes.string.ai_scheduled_weekday_short_tue -> "周二"
            AiApiRes.string.ai_scheduled_weekday_short_wed -> "周三"
            AiApiRes.string.ai_scheduled_weekday_short_thu -> "周四"
            AiApiRes.string.ai_scheduled_weekday_short_fri -> "周五"
            AiApiRes.string.ai_scheduled_weekday_short_sat -> "周六"
            AiApiRes.string.ai_scheduled_weekday_short_sun -> "周日"
            AiApiRes.string.ai_scheduled_date_time_short -> "%1${'$'}d月%2${'$'}d日 %3${'$'}s"
            AiApiRes.string.ai_scheduled_next_run_unscheduled -> "未排期"
            AiApiRes.string.ai_scheduled_next_run_soon -> "即将运行"
            AiApiRes.string.ai_scheduled_next_run_today -> "今天 %1${'$'}s"
            AiApiRes.string.ai_scheduled_next_run_tomorrow -> "明天 %1${'$'}s"
            AiApiRes.string.ai_scheduled_next_run_day_after_tomorrow -> "后天 %1${'$'}s"
            AiApiRes.string.ai_scheduled_interval_hours_minutes -> "每 %1${'$'}d 小时 %2${'$'}d 分钟"
            AiApiRes.plurals.ai_scheduled_next_run_in_minutes -> "%1${'$'}d 分钟后（%2${'$'}s）"
            AiApiRes.plurals.ai_scheduled_interval_days -> "每 %1${'$'}d 天"
            AiApiRes.plurals.ai_scheduled_interval_hours -> "每 %1${'$'}d 小时"
            AiApiRes.plurals.ai_scheduled_interval_minutes -> "每 %1${'$'}d 分钟"
            AiApiRes.string.ai_scheduled_run_interrupted_process_exit -> "执行期间应用进程退出，任务已中断"
            AiApiRes.string.ai_scheduled_skip_overlap_running -> "上一次执行尚未结束，已跳过本次重叠触发"
            AiApiRes.string.ai_scheduled_skip_locked_gui_deferred -> "设备当前处于锁屏状态，已改为发送提醒，解锁后点按通知即可执行"
            AiApiRes.string.ai_scheduled_skip_fgs_denied -> "系统拒绝在后台启动前台执行服务，请检查精确闹钟与电池无限制权限"
            AiApiRes.string.ai_scheduled_error_no_model_configured -> "未配置可用的模型，请在模型管理中添加模型配置后再试"
            AiApiRes.string.ai_scheduled_run_timeout_summary -> "任务运行超过 %1${'$'}d 秒上限，已自动中止"
            AiApiRes.string.ai_scheduled_run_cancelled_summary -> "已手动停止"
            AiApiRes.string.ai_scheduled_run_no_change_summary -> "已检查，无明显变化"
            AiApiRes.string.ai_scheduled_run_completed_summary -> "已完成执行"
            else -> ""
        }
        return runCatching { String.format(Locale.US, text, *args) }.getOrDefault(text)
    }
}