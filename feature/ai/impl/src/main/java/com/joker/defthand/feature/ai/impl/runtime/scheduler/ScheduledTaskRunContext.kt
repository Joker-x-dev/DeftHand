package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 定时任务传递给运行层的受控运行上下文。
 *
 * 每次无人值守运行创建一份并在运行期间发布到进程内持有者，工具层按该上下文限制自作用域调用；
 * 运行结束或取消后必须清理。
 */
internal data class ScheduledTaskRunContext(
    val taskId: String,
    val taskName: String,
    val runId: String,
    val triggerSource: ScheduledTaskTriggerSource,
    val deliveryMode: ScheduledTaskDeliveryMode,
    val showRunningNotification: Boolean = false,
    val sessionMode: ScheduledTaskSessionMode,
    val capabilities: ScheduledTaskCapabilities,
    val memo: String,
    val scheduledForAt: Long?,
    val startedAt: Long,
) {
    /** 构建注入模型系统提示的无人值守运行契约与任务小记事本。 */
    fun buildSystemGuidance(zone: ZoneId = ZoneId.systemDefault()): String {
        val nowText = Instant.ofEpochMilli(startedAt).atZone(zone).format(DATETIME_FORMATTER)
        val triggerDesc = when (triggerSource) {
            ScheduledTaskTriggerSource.SCHEDULE -> "按计划准点自动触发"
            ScheduledTaskTriggerSource.MANUAL -> "由用户手动点击「立即试跑」触发"
            ScheduledTaskTriggerSource.MISFIRE_CATCHUP -> {
                val scheduledText = scheduledForAt?.let {
                    Instant.ofEpochMilli(it).atZone(zone).format(DATETIME_FORMATTER)
                }.orEmpty()
                "因设备先前休眠或离线，当前为延迟补跑（原计划时间：$scheduledText）"
            }
        }
        val deliveryDesc = when (deliveryMode) {
            ScheduledTaskDeliveryMode.ALWAYS ->
                "本任务为「每次完成后通知」：请直接给出简洁清晰、重点前置的最终结果。"
            ScheduledTaskDeliveryMode.ON_CHANGE ->
                "本任务为「仅发现变化时通知」：若与任务小记事本中的上次记录相比没有任何值得用户关注的变化或新情况，" +
                    "请调用 scheduled_task_report(outcome=\"no_change\", summary=\"简短说明无变化\") 并结束回复，系统将保持静默不打扰用户；" +
                    "若发现实质变化或需要提醒的事项，请先按需更新任务小记事本，再调用 scheduled_task_report(outcome=\"deliver\", summary=\"1到2句通知摘要\") 并输出完整结论。"
            ScheduledTaskDeliveryMode.SILENT ->
                "本任务为「静默归档」：仅在后台完成工作与记录，系统不会发送常规完成通知。"
        }
        return buildString {
            append("【无人值守定时任务模式】\n")
            append("当前正在后台自动执行用户预设的定时任务「").append(taskName)
                .append("」（触发方式：").append(triggerDesc)
                .append("；当前本地时间：").append(nowText).append("）。\n")
            append("执行规则：\n")
            append("1. 这是无人值守运行，没有人在屏幕前回复追问。请直接交付最终结论，不要只给计划、不要反问澄清；确实缺少关键条件或权限时，直接简洁说明阻塞原因。\n")
            append("2. ").append(deliveryDesc).append('\n')
            append("3. 可使用 scheduled_task_update_memo 更新本任务的私有小记事本（用于保存上次检查游标、已播报条目或关键状态，供下次定时运行对比，严禁写入密钥或敏感凭据）。\n")
            if (!capabilities.guiTools) {
                append("4. 本任务未启用应用界面（GUI）操作，请仅使用当前公开的后台工具完成任务。\n")
            }
            if (memo.isNotBlank()) {
                append("\n<scheduled_task_memo>\n")
                append(memo.take(ScheduledTask.MAX_MEMO_CHARS))
                append("\n</scheduled_task_memo>")
            }
        }
    }

    companion object {
        /** 系统提示中的时间展示格式。 */
        private val DATETIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEE)", Locale.SIMPLIFIED_CHINESE)
    }
}

/** 进程内当前定时任务运行上下文持有者，串行执行保证同一时刻只有一个活动运行。 */
internal object ScheduledTaskRunContextHolder {
    /** 当前活动运行上下文，无运行或已结束时为 null。 */
    @Volatile
    var current: ScheduledTaskRunContext? = null
        private set

    /** 设置当前运行上下文。 */
    fun set(context: ScheduledTaskRunContext?) {
        current = context
    }

    /** 仅当当前记录仍属于指定运行标识时清理，避免新运行被旧运行的收尾清除。 */
    fun clear(runId: String) {
        if (current?.runId == runId) current = null
    }
}

/** 单次运行内由自作用域工具上报的结构化交付意图。 */
internal data class ScheduledTaskReportedOutcome(
    val outcome: Outcome,
    val summary: String,
) {
    /** 交付意图。 */
    enum class Outcome {
        /** 有结果需要通知用户。 */
        DELIVER,
        /** 巡检未发现值得关注的变化。 */
        NO_CHANGE,
    }
}

/** 运行标识到上报结果的进程内登记表；每条运行结束立即消费或清理。 */
internal object ScheduledTaskRunReportRegistry {
    private val reports = java.util.concurrent.ConcurrentHashMap<String, ScheduledTaskReportedOutcome>()

    /** 记录一次上报，后一次覆盖前一次。 */
    fun record(runId: String, outcome: ScheduledTaskReportedOutcome) {
        if (runId.isBlank()) return
        reports[runId] = outcome
    }

    /** 读取并移除指定运行的上报结果。 */
    fun consume(runId: String): ScheduledTaskReportedOutcome? =
        if (runId.isBlank()) null else reports.remove(runId)

    /** 清理指定运行的上报结果。 */
    fun clear(runId: String) {
        if (runId.isNotBlank()) reports.remove(runId)
    }
}
