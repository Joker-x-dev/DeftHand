package com.joker.defthand.feature.ai.api.model


/**
 * 本次运行的汇总数据。
 *
 * 由已执行步骤累计得出，用于回看时判断整体耗时结构与模型成本。
 *
 * @param totalMs 总耗时
 * @param modelMs 模型思考耗时合计
 * @param actionMs 动作执行耗时合计
 * @param observeMs 读屏与等待耗时合计
 * @param stepCount 步骤数
 * @param modelCalls 模型调用次数
 * @param actionCalls 动作执行次数
 * @param inputTokens 输入 Token 合计，含每步重复的上下文
 * @param outputTokens 输出 Token 合计
 * @param cachedTokens 缓存命中 Token 合计
 * @author Joker.X
 */
data class AiRunSummary(
    val totalMs: Long = 0L,
    val modelMs: Long = 0L,
    val actionMs: Long = 0L,
    val observeMs: Long = 0L,
    val stepCount: Int = 0,
    val modelCalls: Int = 0,
    val actionCalls: Int = 0,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val reasoningTokens: Int = 0,
    val cachedTokens: Int = 0,
) {
    /**
     * 某个阶段占总耗时的百分比。
     *
     * 不足 1% 但有实际耗时时返回至少 1，避免耗时存在却显示为 0%。
     *
     * @param partMs 阶段耗时
     * @return 百分比整数，总耗时为 0 时返回 0
     * @author Joker.X
     */
    fun percentOf(partMs: Long): Int {
        if (totalMs <= 0L || partMs <= 0L) return 0
        if (partMs >= totalMs) return 100
        return ((partMs * 100) / totalMs).toInt().coerceIn(1, 99)
    }
}

/**
 * AI 运行终态。
 *
 * 用于区分任务结束时是完成还是失败，页面据此切换到结果状态。
 *
 * @author Joker.X
 */
enum class AiRunOutcome {
    /** 任务完成。 */
    SUCCESS,

    /** 任务失败。 */
    FAILURE,
}

/**
 * 待确认的敏感动作。
 *
 * @param step 步骤序号
 * @param description 动作描述
 * @author Joker.X
 */
data class PendingConfirm(
    val step: Int,
    val description: String,
)

/**
 * AI 运行状态快照。
 *
 * 供应用内 AI 页与前台悬浮窗共同读取，保证两处看到同一份运行过程。
 *
 * @param conversationId 本次运行所属的 AI 会话标识，未归属会话时为空
 * @param running 是否正在执行
 * @param awaitingStart 计划已生成、等待用户点击开始执行
 * @param paused 是否已暂停（用户接管）
 * @param task 当前任务描述
 * @param plan 任务执行计划，开始前由模型生成
 * @param planIndex 当前进行的计划步骤，从 1 开始，0 表示尚未开始
 * @param steps 已执行步骤
 * @param message 结果说明或即时提示，无内容时为空
 * @param outcome 运行终态，未结束时为空
 * @param pendingConfirm 待用户确认的敏感动作，无时为 null
 * @param initializingModel 是否正在初始化端侧模型
 * @param chatting 是否正在生成聊天回复；聊天不需要「取消任务」，只提供停止生成
 * @param currentTool 当前正在执行或最近执行的工具名，用于通用灵动岛的图标与动作
 * @param currentToolRunning 当前工具是否仍在执行
 * @param recentTools 最近使用过的工具名，按时间顺序保留少量
 * @param lastToolSummary 最近一次工具结果摘要
 * @author Joker.X
 */
data class AiRunSnapshot(
    /** 本次运行写入的会话标识；为空表示没有关联会话，消息不落库。 */
    val conversationId: String? = null,
    val running: Boolean = false,
    val awaitingStart: Boolean = false,
    val paused: Boolean = false,
    val task: String = "",
    val plan: List<String> = emptyList(),
    /** 首个要打开的应用名称，执行时直接拉起，省去首步推理。 */
    val launchApp: String = "",
    val planIndex: Int = 0,
    val steps: List<AiStepEvent> = emptyList(),
    val message: String? = null,
    /** 本次运行的耗时与用量汇总，无步骤时全为 0。 */
    val summary: AiRunSummary = AiRunSummary(),
    val outcome: AiRunOutcome? = null,
    val pendingConfirm: PendingConfirm? = null,
    val initializingModel: Boolean = false,
    /** 聊天回复生成中：与 [running] 区分，页面据此显示「停止生成」而不是「结束任务」。 */
    val chatting: Boolean = false,
    /** 本次运行是否为纯压缩操作：true 时覆盖层（炫光/灵动岛）不应展示。 */
    val isCompactRun: Boolean = false,
    /** 正在流式输出的助手消息标识，界面据此用内存正文渲染。 */
    val streamingMessageId: String? = null,
    /** 流式输出的当前正文，只在内存里累积，结束时才落库。 */
    val streamingText: String = "",
    /** 当前正在执行或最近执行的工具名，用于通用灵动岛展示工具与动作。 */
    val currentTool: String? = null,
    /** 当前工具是否仍在执行；false 表示展示的是最近完成的工具。 */
    val currentToolRunning: Boolean = false,
    /** 最近使用过的工具名，按时间顺序保留少量。 */
    val recentTools: List<String> = emptyList(),
    /** 最近一次工具结果摘要。 */
    val lastToolSummary: String? = null,
) {
    /** 是否处于需要用户等待的生成阶段，用于拦截重复提交。 */
    val busy: Boolean get() = running || awaitingStart || chatting || initializingModel

    /** 当前正在执行或最近完成的步骤。 */
    val currentStep: AiStepEvent? get() = steps.lastOrNull()

    /** 当前步骤序号。 */
    val stepIndex: Int get() = steps.size

    /** 当前计划的步骤描述，未匹配到时退回动作描述。 */
    val currentPlanText: String?
        get() = plan.getOrNull(planIndex - 1) ?: currentStep?.actionDescription
}