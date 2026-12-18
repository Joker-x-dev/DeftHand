package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.ZoneId

/**
 * 定时任务运行策略纯函数集合：思考强度覆盖、全局能力与任务能力取交集、交付模式裁决与摘要收敛。
 *
 * 策略不访问存储与界面，运行器与单元测试共用同一份确定性规则。
 */
internal object ScheduledTaskTaskPolicy {

    /**
     * 将任务级模型覆盖与思考强度覆盖应用到基础模型配置。
     *
     * 模型声明了思考能力约束时收敛到模型可接受的档位；未声明约束时仅在任务显式选择关闭思考时关闭，
     * 否则沿用基础配置的有效强度，避免把「跟随默认」误判为关闭思考。
     */
    fun applyReasoningOverride(base: ModelConfig, task: ScheduledTask): ModelConfig {
        val requested = task.resolvedReasoningEffort ?: return base
        val capabilities = base.reasoningCapabilities
        val effort = capabilities?.normalize(requested) ?: requested
        return base.copy(
            thinkingEnabled = if (effort == ReasoningEffort.DEFAULT) {
                capabilities?.defaultEnabled ?: base.thinkingEnabled
            } else {
                effort.enablesReasoning
            },
            reasoningEffort = effort,
        )
    }

    /**
     * 以全局工具目录开关为基线，按任务能力裁剪工具分组，只可收窄不可放宽。
     *
     * 设备读取类开关同时约束敏感的只读通道与基础设备直控工具；设备写入类开关独立约束敏感操作工具。
     * GUI 与子代理在无人值守运行中默认关闭，GUI 只在全局与任务能力同时允许时开放。
     */
    fun trimCatalogOptions(
        global: AgentToolCatalogOptions,
        task: ScheduledTask,
        capabilities: ScheduledTaskCapabilities = task.capabilities,
    ): AgentToolCatalogOptions = global.copy(
        browserTools = global.browserTools && capabilities.browserTools,
        terminalTools = global.terminalTools && capabilities.terminalTools,
        deviceDirectTools = global.deviceDirectTools && (capabilities.deviceReadTools || capabilities.deviceActionTools),
        deviceSensitiveReadTools = global.deviceSensitiveReadTools && capabilities.deviceReadTools,
        deviceSensitiveActionTools = global.deviceSensitiveActionTools && capabilities.deviceActionTools,
        mcpTools = global.mcpTools && capabilities.mcpTools,
        guiTools = global.guiTools && capabilities.guiTools,
        // 无人值守运行不接受子代理派发，避免继承上下文越权与进程级继承状态被覆盖
        subagentTools = false,
        // 定时任务运行期间不发布管理工具，防止递归创建任务；只发布自己的记事本与交付工具
        scheduledTaskManage = false,
        scheduledTaskSelfRun = true,
    )

    /** 根据工具需求判断其是否属于界面操作类工具（需要 GUI 控制或无障碍通道）。 */
    fun isGuiOrAccessibilityTool(requiresGui: Boolean, requiresAccessibility: Boolean): Boolean =
        requiresGui || requiresAccessibility

    /** 运行结束后的交付裁决。 */
    data class DeliveryDecision(
        val status: ScheduledTaskRunStatus,
        val summary: String,
        val notifySuccess: Boolean,
        val archiveAssistantText: Boolean,
    )

    /**
     * 根据交付模式、工具上报与输出正文决定运行终态与是否发送常规结果通知。
     *
     * - 仅变动提醒：工具明确上报无变化时静默归档；其余情况照常通知；
     * - 静默归档：状态记无变化/静默完成，不发常规通知，正文仍归档；
     * - 每次通知：只要有正文或上报摘要就通知。
     */
    fun decideSuccessDelivery(
        deliveryMode: ScheduledTaskDeliveryMode,
        reportedOutcome: ScheduledTaskReportedOutcome?,
        content: String,
        fallbackTitle: String,
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): DeliveryDecision {
        val reportedSummary = reportedOutcome?.summary?.trim().orEmpty()
        val fallbackSummary = summarizeOutput(content, fallbackTitle)
        return when {
            deliveryMode == ScheduledTaskDeliveryMode.ON_CHANGE &&
                reportedOutcome?.outcome == ScheduledTaskReportedOutcome.Outcome.NO_CHANGE ->
                DeliveryDecision(
                    status = ScheduledTaskRunStatus.NO_CHANGE,
                    summary = reportedSummary.ifBlank { fallbackTitle }.take(300),
                    notifySuccess = false,
                    archiveAssistantText = true,
                )
            deliveryMode == ScheduledTaskDeliveryMode.SILENT ->
                DeliveryDecision(
                    status = ScheduledTaskRunStatus.NO_CHANGE,
                    summary = (reportedSummary.ifBlank { fallbackSummary }).take(300),
                    notifySuccess = false,
                    archiveAssistantText = true,
                )
            else ->
                DeliveryDecision(
                    status = ScheduledTaskRunStatus.DELIVERED,
                    summary = (reportedSummary.ifBlank { fallbackSummary }).take(300),
                    notifySuccess = true,
                    archiveAssistantText = true,
                )
        }
    }

    /** 将模型输出整理为适合通知与时间线展示的一行摘要。 */
    fun summarizeOutput(raw: String, fallback: String): String {
        val normalized = raw
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("[#>*`]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return normalized.take(220).ifBlank { fallback }
    }

    /** 进入下一次触发点时是否已经越过一次性任务的唯一时间。 */
    fun nextRunAfterFinish(
        task: ScheduledTask,
        nowMs: Long,
        defaultZone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        if (task.schedule.kind == ScheduledTaskTriggerKind.ONCE) return null
        return ScheduledTaskScheduleCalculator.computeNextRunAt(
            schedule = task.schedule,
            afterMs = nowMs,
            quietHours = task.quietHours,
            defaultZone = defaultZone,
        )
    }
}
