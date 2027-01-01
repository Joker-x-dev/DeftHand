package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 定时任务相关的模型工具定义。
 *
 * 常规对话暴露 [TOOL_MANAGE]（scheduled_tasks），支持自然语言创建、查看、修改、删除与立即试跑；
 * 无人值守定时任务执行期间隐藏管理能力以防递归自繁殖，只暴露自作用域的 [TOOL_UPDATE_MEMO] 与 [TOOL_REPORT]。
 * 这些工具只进入内置工具目录，不注册到外部 MCP 工具源。
 */
internal object ScheduledTaskToolCatalog {
    /** 定时任务管理工具名。 */
    const val TOOL_MANAGE = "scheduled_tasks"
    /** 更新当前任务记事本的工具名。 */
    const val TOOL_UPDATE_MEMO = "scheduled_task_update_memo"
    /** 上报当前任务交付结论的工具名。 */
    const val TOOL_REPORT = "scheduled_task_report"

    /** 三个定时任务工具名。 */
    val ALL: Set<String> = setOf(TOOL_MANAGE, TOOL_UPDATE_MEMO, TOOL_REPORT)

    /** 构建主对话使用的任务管理工具描述。 */
    fun manageDescriptor(): AgentToolDescriptor = AgentToolDescriptor(
        name = BuiltinTool.SCHEDULED_TASKS.id,
        description = "管理本机的定时任务：列出、创建、修改、开关、删除或立即试跑定时任务。当用户要求定时、每天、每周、每隔一段时间或稍后自动执行某项工作，或者要求把刚才完成的工作转为定时任务时使用本工具。创建前若时间不明确再简短确认；创建或修改完成后，用通俗中文告知排期、通知方式和下一次执行时间。",
        schema = AgentToolSchema.function(
            name = BuiltinTool.SCHEDULED_TASKS.id,
            description = "管理本机的定时任务：列出、创建、修改、开关、删除或立即试跑定时任务。当用户要求定时、每天、每周、每隔一段时间或稍后自动执行某项工作，或者要求把刚才完成的工作转为定时任务时使用本工具。创建前若时间不明确再简短确认；创建或修改完成后，用通俗中文告知排期、通知方式和下一次执行时间。",
            parameters = AgentToolSchema.parameters(
                properties = linkedMapOf(
                    "action" to AgentToolSchema.enumString(
                        "操作类型：list 列出全部定时任务；create 创建新定时任务；update 修改已有任务或切换开关；delete 删除任务；run_now 立即试跑一次。",
                        "list", "create", "update", "delete", "run_now",
                    ),
                    "task_id" to AgentToolSchema.text("目标任务 ID（update / delete / run_now 必填）。", maxLength = 128),
                    "name" to AgentToolSchema.text("简短清晰的任务名称（如每日晚间简报、商品补货监控）。", maxLength = 80),
                    "prompt" to AgentToolSchema.text("每次触发时交由后台执行的完整自包含指令；写清目标、数据源与交付格式。", maxLength = 8000),
                    "trigger_kind" to AgentToolSchema.enumString(
                        "触发频率：once 一次性、daily 每天、weekdays 工作日、weekly 按星期、interval 固定间隔、cron 自定义 5 段表达式。",
                        "once", "daily", "weekdays", "weekly", "interval", "cron",
                    ),
                    "hour" to AgentToolSchema.integer("本地小时（0-23），用于 daily / weekdays / weekly。", 0, 23),
                    "minute" to AgentToolSchema.integer("本地分钟（0-59），用于 daily / weekdays / weekly。", 0, 59),
                    "days_of_week" to AgentToolSchema.integerArray("重复星期列表（1=周一 .. 7=周日），用于 weekly。", 1, 7, minItems = 1, maxItems = 7),
                    "interval_minutes" to AgentToolSchema.integer(
                        "固定间隔分钟数（最少 5 分钟），用于 interval。",
                        ScheduledTaskScheduleCalculator.MIN_INTERVAL_MINUTES,
                        ScheduledTaskScheduleCalculator.MAX_INTERVAL_MINUTES,
                    ),
                    "delay_minutes" to AgentToolSchema.integer("一次性任务的相对延迟分钟数（如 60 表示 1 小时后），用于 once。", 1, 43_200),
                    "trigger_at" to AgentToolSchema.text("一次性任务的绝对触发时间（ISO-8601 或本地 yyyy-MM-dd HH:mm），用于 once。", maxLength = 64),
                    "cron" to AgentToolSchema.text("标准 5 段 Cron 表达式（分 时 日 月 周，如 0 9 * * 1-5），用于 cron。", maxLength = 80),
                    "delivery_mode" to AgentToolSchema.enumString(
                        "通知方式：always 每次完成后通知（早报/提醒）；on_change 仅发现变化时通知（监控/巡检）；silent 静默归档。",
                        "always", "on_change", "silent",
                    ),
                    "show_running_notification" to AgentToolSchema.boolean("任务运行期间是否显示前台进度通知；默认 false，仅在完成后按 delivery_mode 发送结果通知。"),
                    "session_mode" to AgentToolSchema.enumString(
                        "会话归属：isolated 每次独立归档不刷主聊天（默认）；dedicated 归入固定专属对话频道。",
                        "isolated", "dedicated",
                    ),
                    "enabled" to AgentToolSchema.boolean("是否启用该定时任务（create 默认 true，update 可用于暂停或恢复）。"),
                    "allow_gui" to AgentToolSchema.boolean("是否允许后台操作第三方应用界面（GUI），默认 false 以确保锁屏时静默安全执行。"),
                    "timeout_seconds" to AgentToolSchema.integer("单次运行超时秒数（默认 300）。", 30, 1800),
                ),
                required = listOf("action"),
            ),
        ),
    )

    /** 构建任务自作用域工具描述（更新记事本与上报结论）。 */
    fun selfRunDescriptors(): List<AgentToolDescriptor> = listOf(updateMemoDescriptor(), reportDescriptor())

    private fun updateMemoDescriptor(): AgentToolDescriptor {
        val description = "更新当前定时任务的私有小记事本（Task Memo），用于持久化本次检查的游标、状态或已播报摘要，供下次定时运行对比避免重复提醒。严禁写入密钥或敏感凭据。"
        return AgentToolDescriptor(
            name = TOOL_UPDATE_MEMO,
            description = description,
            schema = AgentToolSchema.function(
                name = TOOL_UPDATE_MEMO,
                description = description,
                parameters = AgentToolSchema.parameters(
                    properties = linkedMapOf(
                        "content" to AgentToolSchema.text(
                            "要保存为本任务最新私有小记事本的完整文本（如上次检查时间戳、最新条目 ID 或价格基线；传空字符串清空）。",
                            maxLength = 16_000,
                        ),
                    ),
                    required = listOf("content"),
                ),
            ),
        )
    }

    private fun reportDescriptor(): AgentToolDescriptor {
        val description = "向定时任务调度器上报本次执行的结构化交付结论：在「仅变动提醒」模式下无变化时务必传 outcome=\"no_change\" 以静默；需要通知用户时可传 outcome=\"deliver\" 并提供精炼通知摘要。"
        return AgentToolDescriptor(
            name = TOOL_REPORT,
            description = description,
            schema = AgentToolSchema.function(
                name = TOOL_REPORT,
                description = description,
                parameters = AgentToolSchema.parameters(
                    properties = linkedMapOf(
                        "outcome" to AgentToolSchema.enumString(
                            "deliver 表示有结果需要通知用户；no_change 表示巡检未发现值得关注的变化，系统将保持静默不发通知。",
                            "deliver", "no_change",
                        ),
                        "summary" to AgentToolSchema.text("1 到 2 句精炼结论摘要，用于通知栏预览和运行时间线展示。", maxLength = 300),
                    ),
                    required = listOf("outcome", "summary"),
                ),
            ),
        )
    }
}
