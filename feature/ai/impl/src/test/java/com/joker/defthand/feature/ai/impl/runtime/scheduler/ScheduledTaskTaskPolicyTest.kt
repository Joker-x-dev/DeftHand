package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 定时任务运行策略测试。
 *
 * 覆盖思考强度覆盖、工具目录与任务能力交叉裁剪、交付模式裁决、输出摘要整理与一次性任务推进。
 */
class ScheduledTaskTaskPolicyTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun baseConfig(
        thinking: Boolean = false,
        effort: ReasoningEffort? = null,
        capabilities: ModelReasoningCapabilities? = null,
    ) = ModelConfig(
        providerId = "p",
        providerName = "P",
        baseUrl = "https://example.invalid",
        apiKey = "k",
        model = "m",
        systemPrompt = "base",
        thinkingEnabled = thinking,
        reasoningEffort = effort,
        reasoningCapabilities = capabilities,
    )

    private fun task(
        reasoning: String? = null,
        caps: ScheduledTaskCapabilities = ScheduledTaskCapabilities(),
    ) = ScheduledTask(
        id = "t",
        name = "n",
        prompt = "p",
        reasoningEffort = reasoning,
        capabilities = caps,
    )

    private fun Texts(): ScheduledTaskTexts = object : ScheduledTaskTexts {
        override fun get(id: Int, vararg args: Any): String = args.joinToString("|") { it.toString() }

        override fun quantity(id: Int, quantity: Int, vararg args: Any): String = "qty:" + quantity
    }

    @Test
    fun reasoningOverrideWithoutTaskSettingKeepsBaseConfig() {
        val base = baseConfig(thinking = true, effort = ReasoningEffort.HIGH)
        assertEquals(base, ScheduledTaskTaskPolicy.applyReasoningOverride(base, task()))
        assertEquals(base, ScheduledTaskTaskPolicy.applyReasoningOverride(base, task(reasoning = "  ")))
        assertEquals(base, ScheduledTaskTaskPolicy.applyReasoningOverride(base, task(reasoning = "unknown")))
    }

    @Test
    fun reasoningOverrideAppliesExplicitLevelsAndOff() {
        val base = baseConfig(thinking = false, effort = null)
        val high = ScheduledTaskTaskPolicy.applyReasoningOverride(base, task(reasoning = "high"))
        assertTrue(high.thinkingEnabled)
        assertEquals(ReasoningEffort.HIGH, high.reasoningEffort)
        val off = ScheduledTaskTaskPolicy.applyReasoningOverride(baseConfig(thinking = true, effort = ReasoningEffort.MEDIUM), task(reasoning = "off"))
        assertFalse(off.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, off.reasoningEffort)
        val default = ScheduledTaskTaskPolicy.applyReasoningOverride(baseConfig(thinking = true, effort = ReasoningEffort.LOW), task(reasoning = "default"))
        assertTrue(default.thinkingEnabled)
        assertEquals(ReasoningEffort.DEFAULT, default.reasoningEffort)
    }

    @Test
    fun reasoningOverrideNormalizesToModelCapabilitiesIncludingMandatoryMode() {
        val caps = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
            defaultEffort = ReasoningEffort.LOW,
            defaultEnabled = true,
            mandatory = true,
        )
        val clamped = ScheduledTaskTaskPolicy.applyReasoningOverride(
            baseConfig(thinking = false, capabilities = caps),
            task(reasoning = "high"),
        )
        assertEquals(ReasoningEffort.MEDIUM, clamped.reasoningEffort)
        assertTrue(clamped.thinkingEnabled)
        // 强制思考且不允许关闭时，关闭请求被归一为模型默认档位并保持思考开启
        val offRequested = ScheduledTaskTaskPolicy.applyReasoningOverride(
            baseConfig(thinking = true, effort = ReasoningEffort.LOW, capabilities = caps),
            task(reasoning = "off"),
        )
        assertEquals(ReasoningEffort.DEFAULT, offRequested.reasoningEffort)
        assertTrue(offRequested.thinkingEnabled)
        val defaultRequested = ScheduledTaskTaskPolicy.applyReasoningOverride(
            baseConfig(thinking = false, capabilities = caps),
            task(reasoning = "default"),
        )
        assertEquals(ReasoningEffort.DEFAULT, defaultRequested.reasoningEffort)
        assertTrue(defaultRequested.thinkingEnabled)
        // 允许关闭的模型接受关闭请求
        val optional = caps.copy(canDisable = true, mandatory = false, defaultEnabled = true)
        val offOptional = ScheduledTaskTaskPolicy.applyReasoningOverride(
            baseConfig(thinking = true, effort = ReasoningEffort.MEDIUM, capabilities = optional),
            task(reasoning = "off"),
        )
        assertFalse(offOptional.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, offOptional.reasoningEffort)
    }

    @Test
    fun trimCatalogOptionsIntersectsEveryCapabilityWithGlobalAndDisablesSelfManagement() {
        val global = AgentToolCatalogOptions(
            terminalTools = true,
            browserTools = true,
            deviceDirectTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            mcpTools = true,
            guiTools = true,
            subagentTools = true,
            scheduledTaskManage = true,
            scheduledTaskSelfRun = false,
            memoryTools = true,
            compactMode = true,
        )
        val narrow = ScheduledTaskCapabilities(
            browserTools = false,
            deviceReadTools = true,
            deviceActionTools = false,
            terminalTools = false,
            mcpTools = false,
            guiTools = false,
        )
        val trimmed = ScheduledTaskTaskPolicy.trimCatalogOptions(global, task(caps = narrow))
        assertFalse(trimmed.browserTools)
        assertFalse(trimmed.terminalTools)
        assertFalse(trimmed.mcpTools)
        assertFalse(trimmed.guiTools)
        assertTrue(trimmed.deviceDirectTools)
        assertTrue(trimmed.deviceSensitiveReadTools)
        assertFalse(trimmed.deviceSensitiveActionTools)
        assertFalse(trimmed.subagentTools)
        assertFalse(trimmed.scheduledTaskManage)
        assertTrue(trimmed.scheduledTaskSelfRun)
        assertTrue(trimmed.memoryTools)
        assertTrue(trimmed.compactMode)
        val allOn = ScheduledTaskCapabilities(browserTools = true, deviceReadTools = true, deviceActionTools = true, terminalTools = true, mcpTools = true, guiTools = true)
        val fullGlobal = global.copy(guiTools = false, terminalTools = false)
        val trimmedAll = ScheduledTaskTaskPolicy.trimCatalogOptions(fullGlobal, task(caps = allOn))
        assertTrue(trimmedAll.browserTools)
        assertTrue(trimmedAll.mcpTools)
        assertFalse(trimmedAll.guiTools)
        assertFalse(trimmedAll.terminalTools)
        assertFalse(trimmedAll.subagentTools)
        assertFalse(trimmedAll.scheduledTaskManage)
        assertTrue(trimmedAll.deviceSensitiveActionTools)
        val allOff = AgentToolCatalogOptions(
            terminalTools = false, browserTools = false, deviceDirectTools = false,
            deviceSensitiveReadTools = false, deviceSensitiveActionTools = false,
            mcpTools = false, guiTools = false, subagentTools = false,
            scheduledTaskManage = false, scheduledTaskSelfRun = false,
        )
        val trimmedOff = ScheduledTaskTaskPolicy.trimCatalogOptions(allOff, task(caps = allOn))
        assertFalse(trimmedOff.browserTools)
        assertFalse(trimmedOff.deviceDirectTools)
        assertFalse(trimmedOff.deviceSensitiveReadTools)
        assertFalse(trimmedOff.deviceSensitiveActionTools)
        assertFalse(trimmedOff.terminalTools)
        assertFalse(trimmedOff.mcpTools)
        assertFalse(trimmedOff.guiTools)
        assertTrue(trimmedOff.scheduledTaskSelfRun)
    }

    @Test
    fun deviceReadAndActionSwitchesAreIndependent() {
        val global = AgentToolCatalogOptions(
            deviceDirectTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
        )
        val readOnly = ScheduledTaskTaskPolicy.trimCatalogOptions(global, task(caps = ScheduledTaskCapabilities(deviceReadTools = true, deviceActionTools = false)))
        assertTrue(readOnly.deviceDirectTools)
        assertTrue(readOnly.deviceSensitiveReadTools)
        assertFalse(readOnly.deviceSensitiveActionTools)
        val actionOnly = ScheduledTaskTaskPolicy.trimCatalogOptions(global, task(caps = ScheduledTaskCapabilities(deviceReadTools = false, deviceActionTools = true)))
        assertTrue(actionOnly.deviceDirectTools)
        assertFalse(actionOnly.deviceSensitiveReadTools)
        assertTrue(actionOnly.deviceSensitiveActionTools)
        val none = ScheduledTaskTaskPolicy.trimCatalogOptions(global, task(caps = ScheduledTaskCapabilities(deviceReadTools = false, deviceActionTools = false)))
        assertFalse(none.deviceDirectTools)
        assertFalse(none.deviceSensitiveReadTools)
        assertFalse(none.deviceSensitiveActionTools)
    }

    @Test
    fun decideSuccessDeliveryAlwaysNotifiesAndSummarizesReportOrOutput() {
        val texts = Texts()
        val fallback = "已完成"
        val withReport = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, "  摘要结论  "),
            "完整正文",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, withReport.status)
        assertEquals("摘要结论", withReport.summary)
        assertTrue(withReport.notifySuccess)
        assertTrue(withReport.archiveAssistantText)
        val noReport = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            null,
            "完整正文",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, noReport.status)
        assertEquals("完整正文", noReport.summary)
        assertTrue(noReport.notifySuccess)
        val emptyOutput = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, "  "),
            "   ",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, emptyOutput.status)
        assertEquals(fallback, emptyOutput.summary)
        assertTrue(emptyOutput.notifySuccess)
        val noChangeReportButAlways = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, "没有变化"),
            "正文",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, noChangeReportButAlways.status)
        assertEquals("没有变化", noChangeReportButAlways.summary)
        assertTrue(noChangeReportButAlways.notifySuccess)
    }

    @Test
    fun decideSuccessDeliveryOnChangedSilencesOnlyExplicitNoChange() {
        val texts = Texts()
        val fallback = "已完成"
        val silent = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ON_CHANGE,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, "  无变化  "),
            "详细巡检记录",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, silent.status)
        assertEquals("无变化", silent.summary)
        assertFalse(silent.notifySuccess)
        assertTrue(silent.archiveAssistantText)
        val blankReport = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ON_CHANGE,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, " "),
            "正文不应作摘要",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, blankReport.status)
        assertEquals(fallback, blankReport.summary)
        assertFalse(blankReport.notifySuccess)
        val deliver = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ON_CHANGE,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, "发现变化"),
            "正文",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, deliver.status)
        assertEquals("发现变化", deliver.summary)
        assertTrue(deliver.notifySuccess)
        val missingReport = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ON_CHANGE,
            null,
            "默认视为有变化",
            fallback,
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.DELIVERED, missingReport.status)
        assertEquals("默认视为有变化", missingReport.summary)
        assertTrue(missingReport.notifySuccess)
    }

    @Test
    fun decideSuccessDeliverySilentAlwaysStaysQuietButKeepsContent() {
        val texts = Texts()
        val reported = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.SILENT,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, "后台摘要"),
            "正文",
            "已完成",
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, reported.status)
        assertEquals("后台摘要", reported.summary)
        assertFalse(reported.notifySuccess)
        assertTrue(reported.archiveAssistantText)
        val fromOutput = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.SILENT,
            null,
            "后台扫描 12 项",
            "已完成",
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, fromOutput.status)
        assertEquals("后台扫描 12 项", fromOutput.summary)
        assertFalse(fromOutput.notifySuccess)
        assertTrue(fromOutput.archiveAssistantText)
        val empty = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.SILENT,
            null,
            "",
            "已完成",
            texts,
        )
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, empty.status)
        assertEquals("已完成", empty.summary)
    }

    @Test
    fun decideSuccessDeliveryClampsOverlongSummaries() {
        val texts = Texts()
        val long = "长".repeat(500)
        val decision = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, long),
            "正文",
            "已完成",
            texts,
        )
        assertEquals(300, decision.summary.length)
        val fallbackDecision = ScheduledTaskTaskPolicy.decideSuccessDelivery(
            ScheduledTaskDeliveryMode.ALWAYS,
            null,
            long,
            "已完成",
            texts,
        )
        assertEquals(220, fallbackDecision.summary.length)
    }

    @Test
    fun summarizeOutputStripsMarkdownAndCollapsesWhitespace() {
        val summarized = ScheduledTaskTaskPolicy.summarizeOutput(
            "  # 标题\n\n正文 **加粗** > 引用\n\n\n代码段 结尾  ",
            "兜底",
        )
        assertFalse(summarized.contains("#"))
        assertFalse(summarized.contains("**"))
        assertFalse(summarized.contains("\n"))
        assertFalse(summarized.contains("  "))
        assertTrue(summarized.contains("标题"))
        assertTrue(summarized.contains("正文"))
        val fenced = ScheduledTaskTaskPolicy.summarizeOutput("前文\n\n代码块\n\n后文", "兜底")
        assertTrue(fenced.contains("前文"))
        assertTrue(fenced.contains("后文"))
        assertEquals("兜底", ScheduledTaskTaskPolicy.summarizeOutput("  \n\n  ", "兜底"))
        assertEquals(220, ScheduledTaskTaskPolicy.summarizeOutput("字".repeat(500), "兜底").length)
    }

    @Test
    fun nextRunAfterFinishReturnsNullForOneTimeAndComputesNextForRecurring() {
        val once = task().copy(schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = 123L))
        assertNull(ScheduledTaskTaskPolicy.nextRunAfterFinish(once, 200L, zone))
        val now = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val daily = task().copy(schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0))
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 18, 22, 0, 0, 0, zone).toInstant().toEpochMilli(),
            ScheduledTaskTaskPolicy.nextRunAfterFinish(daily, now, zone),
        )
        val quiet = task().copy(
            schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 23, minute = 30),
            quietHours = ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30),
        )
        assertNull(ScheduledTaskTaskPolicy.nextRunAfterFinish(quiet, now, zone))
    }
}
