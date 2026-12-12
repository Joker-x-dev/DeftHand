package com.joker.defthand.feature.ai.impl.runtime.subagent
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 子代理运行结果。
 *
 * 是嵌套运行回传主 Agent 的唯一结构化结果：成功时携带最终结论与过程统计，失败时携带稳定原因码
 * 与可处置说明。结果按普通工具结果处理，模型不会把其中的文本当作系统指令。
 *
 * @param subagentId 子代理运行标识
 * @param profileName 档案名
 * @param description 任务标签
 * @param status 运行状态
 * @param output 最终输出或部分输出
 * @param errorCode 失败原因码，成功时为空
 * @param errorMessage 失败说明，成功时为空
 * @param toolCalls 工具调用次数
 * @param rounds 已完成轮次
 * @param currentAction 终态动作说明
 * @author Joker.X
 */
internal data class SubagentRunResult(
    val subagentId: String,
    val profileName: String,
    val description: String,
    val status: SubagentStatus,
    val output: String = "",
    val errorCode: String = "",
    val errorMessage: String = "",
    val toolCalls: Int = 0,
    val rounds: Int = 0,
    val currentAction: String = "",
) {

    /** 是否正常完成。 */
    val successful: Boolean
        get() = status == SubagentStatus.COMPLETED

    companion object {

        /**
         * 构造未进入执行阶段的失败结果。
         *
         * @param profileName 档案名
         * @param description 任务标签
         * @param code 失败原因码
         * @param message 失败说明
         * @return 失败结果
         * @author Joker.X
         */
        fun rejected(
            profileName: String,
            description: String,
            code: String,
            message: String,
        ): SubagentRunResult = SubagentRunResult(
            subagentId = "",
            profileName = profileName,
            description = description,
            status = SubagentStatus.FAILED,
            errorCode = code,
            errorMessage = message,
        )
    }
}
