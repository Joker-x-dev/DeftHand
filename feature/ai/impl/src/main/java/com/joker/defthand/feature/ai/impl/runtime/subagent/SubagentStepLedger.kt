package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子代理步骤台账。
 *
 * 维护一次子代理运行的步骤明细：思考按轮次与输出块序号聚合，工具调用按调用标识建立独立步骤并
 * 在结束时写入终态与结果摘要。台账本身不加锁，调用方在持有跟踪器状态锁时使用，
 * 因此步骤读写与快照生成看到的是同一份状态。
 *
 * 步骤数量与单步详情都有上限：长时间运行只保留最近若干步，详情截断后仍足以判断执行路径。
 *
 * @author Joker.X
 */
internal class SubagentStepLedger {

    /** 步骤明细，按产生顺序排列。 */
    private val steps = mutableListOf<SubagentStep>()

    /**
     * 追加或聚合一段思考增量。
     *
     * @param round 轮次
     * @param index 输出块序号
     * @param delta 增量文本
     * @author Joker.X
     */
    fun appendThinking(round: Int, index: Int, delta: String) {
        val stepId = thinkingStepId(round, index)
        val position = steps.indexOfFirst { step -> step.id == stepId }
        if (position >= 0) {
            val current = steps[position]
            steps[position] = current.copy(
                detail = (current.detail + delta).takeLast(MAX_STEP_DETAIL_CHARS),
                status = SubagentStepStatus.RUNNING,
            )
            return
        }
        steps += SubagentStep(
            id = stepId,
            kind = SubagentStepKind.THINKING,
            title = THINKING_TITLE,
            detail = delta.takeLast(MAX_STEP_DETAIL_CHARS),
            status = SubagentStepStatus.RUNNING,
        )
    }

    /**
     * 结束一段思考步骤。
     *
     * @param round 轮次
     * @param index 输出块序号
     * @param replacement 需要整体替换的思考文本，null 表示沿用已聚合内容
     * @author Joker.X
     */
    fun finishThinking(round: Int, index: Int, replacement: String?) {
        val stepId = thinkingStepId(round, index)
        val position = steps.indexOfFirst { step -> step.id == stepId }
        if (position < 0) return
        val current = steps[position]
        steps[position] = current.copy(
            detail = (replacement ?: current.detail).trim().take(MAX_STEP_DETAIL_CHARS),
            status = SubagentStepStatus.SUCCESS,
        )
    }

    /**
     * 登记一次工具调用。
     *
     * @param round 轮次
     * @param toolCallId 工具调用标识
     * @param name 工具名
     * @param argsPreview 参数预览
     * @author Joker.X
     */
    fun startTool(round: Int, toolCallId: String, name: String, argsPreview: String) {
        val stepId = toolStepId(round, toolCallId)
        if (steps.any { step -> step.id == stepId }) return
        steps += SubagentStep(
            id = stepId,
            kind = SubagentStepKind.TOOL,
            title = name,
            detail = argsPreview.take(MAX_STEP_DETAIL_CHARS),
            status = SubagentStepStatus.RUNNING,
            toolName = name,
        )
    }

    /**
     * 结束一次工具调用。
     *
     * @param round 轮次
     * @param toolCallId 工具调用标识
     * @param resultSummary 结果摘要
     * @param success 是否执行成功，未知时为 null
     * @author Joker.X
     */
    fun finishTool(round: Int, toolCallId: String, resultSummary: String, success: Boolean?) {
        val stepId = toolStepId(round, toolCallId)
        val position = steps.indexOfLast { step -> step.id == stepId }
        if (position < 0) return
        val current = steps[position]
        val detail = listOfNotNull(
            current.detail.takeIf { it.isNotBlank() },
            resultSummary.takeIf { it.isNotBlank() },
        ).joinToString(separator = "\n").take(MAX_STEP_DETAIL_CHARS)
        steps[position] = current.copy(
            status = if (success == false) SubagentStepStatus.FAILED else SubagentStepStatus.SUCCESS,
            detail = detail,
        )
    }

    /**
     * 结束仍在进行中的思考步骤。
     *
     * @author Joker.X
     */
    fun finishRunningThinking() {
        for (position in steps.indices) {
            val step = steps[position]
            if (step.kind == SubagentStepKind.THINKING && step.status == SubagentStepStatus.RUNNING) {
                steps[position] = step.copy(status = SubagentStepStatus.SUCCESS)
            }
        }
    }

    /**
     * 把所有进行中的步骤置为终态。
     *
     * @param terminal 终态
     * @author Joker.X
     */
    fun finishAllRunning(terminal: SubagentStepStatus) {
        for (position in steps.indices) {
            val step = steps[position]
            if (step.status == SubagentStepStatus.RUNNING) {
                steps[position] = step.copy(status = terminal)
            }
        }
    }

    /**
     * 统计工具步骤数量。
     *
     * @return 工具调用次数
     * @author Joker.X
     */
    fun toolCount(): Int = steps.count { step -> step.kind == SubagentStepKind.TOOL }

    /**
     * 生成快照用的步骤列表。
     *
     * @return 最近 [MAX_STEPS] 条步骤
     * @author Joker.X
     */
    fun snapshot(): List<SubagentStep> = steps.takeLast(MAX_STEPS)

    /** 步骤标识与展示常量。 */
    companion object {

        /** 思考步骤标题。 */
        private const val THINKING_TITLE = "思考"

        /** 单步详情最大字符数。 */
        const val MAX_STEP_DETAIL_CHARS = 2_000

        /** 保留的步骤数量上限。 */
        const val MAX_STEPS = 48

        /**
         * 思考步骤标识。
         *
         * @param round 轮次
         * @param index 输出块序号
         * @return 步骤标识
         * @author Joker.X
         */
        fun thinkingStepId(round: Int, index: Int): String = "thinking-" + round + "-" + index

        /**
         * 工具步骤标识。
         *
         * @param round 轮次
         * @param toolCallId 工具调用标识
         * @return 步骤标识
         * @author Joker.X
         */
        fun toolStepId(round: Int, toolCallId: String): String = "tool-" + round + "-" + toolCallId
    }
}
