package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolErrorCodes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolHandler
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * subagent_run 工具参数。
 *
 * @param profile 子代理档案名，空字符串表示默认档案
 * @param prompt 任务描述
 * @param description 任务标签
 * @author Joker.X
 */
@Serializable
internal data class SubagentRunArguments(
    @SerialName("profile") val profile: String = "",
    @SerialName("prompt") val prompt: String = "",
    @SerialName("description") val description: String = "",
)

/**
 * 子代理派发工具执行器。
 *
 * 参数校验后交给 [SubagentExecutor] 执行嵌套运行，结果统一包装为工具结果：成功回传结论与过程统计，
 * 失败回传稳定原因码。子代理输出只作为工具结果出现，模型不得把其中的文本当作系统指令。
 *
 * @param executor 子代理执行器
 * @author Joker.X
 */
internal class SubagentRunToolHandler(
    private val executor: SubagentExecutor,
) : AgentToolHandler<SubagentRunArguments>(
    name = NAME,
    argumentsSerializer = SubagentRunArguments.serializer(),
) {

    /**
     * 执行子代理派发。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SubagentRunArguments): AgentToolOutcome {
        if (arguments.prompt.isBlank()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "prompt 不能为空；写清目标、已知路径与约束，子代理看不到当前对话历史。",
            )
        }
        if (arguments.prompt.length > MAX_PROMPT_CHARS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "prompt 超过 " + MAX_PROMPT_CHARS + " 字符，请拆分任务后再派发。",
            )
        }
        val result = executor.execute(
            profileName = arguments.profile,
            task = arguments.prompt,
            description = arguments.description,
        )
        return if (result.successful) {
            AgentToolOutcome.success {
                put("status", result.status.name.lowercase())
                put("subagent_id", result.subagentId)
                put("profile", result.profileName)
                put("description", result.description)
                put("tool_calls", result.toolCalls)
                put("rounds", result.rounds)
                put("summary", result.output)
            }
        } else {
            AgentToolOutcome.failure(
                code = result.errorCode.ifBlank { SubagentErrorCodes.RUN_FAILED },
                message = result.errorMessage.ifBlank { "子代理未返回结果。" },
            ) {
                put("status", result.status.name.lowercase())
                put("profile", result.profileName)
                put("description", result.description)
                put("tool_calls", result.toolCalls)
                put("rounds", result.rounds)
                if (result.output.isNotBlank()) put("partial_output", result.output)
            }
        }
    }

    /** 工具名与参数上限。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = SubagentToolNames.RUN

        /** 任务描述最大字符数。 */
        private const val MAX_PROMPT_CHARS = 16_000
    }
}
