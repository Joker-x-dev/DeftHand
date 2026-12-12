package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子代理运行状态。
 *
 * 取值决定回传主 Agent 的结果字段与界面提示文案，稳定取值不承载实现细节。
 *
 * @author Joker.X
 */
internal enum class SubagentStatus {

    /** 运行中。 */
    RUNNING,

    /** 正常结束。 */
    COMPLETED,

    /** 执行失败。 */
    FAILED,

    /** 被取消。 */
    CANCELLED,
}

/**
 * 子代理步骤类型。
 *
 * @author Joker.X
 */
internal enum class SubagentStepKind {

    /** 思考段落。 */
    THINKING,

    /** 工具调用。 */
    TOOL,
}

/**
 * 子代理步骤状态。
 *
 * @author Joker.X
 */
internal enum class SubagentStepStatus {

    /** 进行中。 */
    RUNNING,

    /** 已完成。 */
    SUCCESS,

    /** 失败。 */
    FAILED,
}

/**
 * 子代理单步快照。
 *
 * @param id 步骤标识，思考按轮次与序号生成，工具按工具调用标识生成
 * @param kind 步骤类型
 * @param title 步骤标题，工具步骤取工具名或命令预览
 * @param detail 步骤详情，思考内容或被截断的工具输出摘要
 * @param status 步骤状态
 * @param toolName 工具名，思考步骤为空
 * @author Joker.X
 */
internal data class SubagentStep(
    val id: String,
    val kind: SubagentStepKind,
    val title: String = "",
    val detail: String = "",
    val status: SubagentStepStatus = SubagentStepStatus.RUNNING,
    val toolName: String = "",
)

/**
 * 子代理活动快照。
 *
 * 描述一次子代理运行的可展示进度：工具调用次数、当前动作、状态、步骤明细与最终输出。
 * 快照在运行中按节流频率追加到 [SubagentActivityRegistry]，运行结束时给出终态，
 * 主 Agent 只接收结果摘要，过程数据因此不会占用主上下文。
 *
 * @param subagentId 子代理运行标识
 * @param profileName 档案名
 * @param description 任务标签
 * @param task 任务描述
 * @param status 运行状态
 * @param currentAction 当前动作说明
 * @param toolCalls 工具调用次数
 * @param rounds 已完成的模型轮次
 * @param steps 步骤明细，最多保留最近若干步
 * @param output 最终输出或部分输出
 * @param error 失败原因，成功时为空
 * @param inputTokens 输入 Token 数
 * @param outputTokens 输出 Token 数
 * @author Joker.X
 */
internal data class SubagentActivitySnapshot(
    val subagentId: String,
    val profileName: String,
    val description: String,
    val task: String,
    val status: SubagentStatus = SubagentStatus.RUNNING,
    val currentAction: String = "",
    val toolCalls: Int = 0,
    val rounds: Int = 0,
    val steps: List<SubagentStep> = emptyList(),
    val output: String = "",
    val error: String? = null,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
) {

    /** 是否为终态。 */
    val finished: Boolean
        get() = status != SubagentStatus.RUNNING
}
