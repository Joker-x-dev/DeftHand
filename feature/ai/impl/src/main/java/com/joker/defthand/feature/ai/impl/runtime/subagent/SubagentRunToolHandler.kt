package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.currentToolInvocationScope
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolHandler
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * subagent 工具参数。
 *
 * @param description 时间线展示的任务标题
 * @param name 可选的会话内唯一短名
 * @param prompt 子任务指令
 * @param readonly 是否启用只读沙箱
 * @param fork 是否继承父已完成历史
 * @param resume 续接已有子智能体的标识
 */
@Serializable
internal data class SubagentRunArguments(
    @SerialName("description") val description: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("prompt") val prompt: String = "",
    @SerialName("readonly") val readonly: Boolean = false,
    @SerialName("fork") val fork: Boolean = false,
    @SerialName("resume") val resume: String = "",
)

/**
 * 子智能体工具执行器。
 *
 * 从当前工具调用作用域读取父工具调用标识、轮次与事件出口，再委托 [SubagentExecutor]；
 * 直接调用而不经过工具批次时仍可执行，只是不发布进度事件。
 *
 * @param executor 子智能体执行器
 */
internal class SubagentRunToolHandler(
    private val executor: SubagentExecutor,
) : AgentToolHandler<SubagentRunArguments>(
    name = SubagentToolNames.SUBAGENT,
    argumentsSerializer = SubagentRunArguments.serializer(),
) {

    /**
     * 执行子智能体派发。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     */
    override suspend fun invoke(arguments: SubagentRunArguments): AgentToolOutcome {
        val invocation = currentToolInvocationScope()
        val emit: (AgentEvent.SubagentProgress) -> Unit = { event -> invocation?.emit?.invoke(event) }
        return executor.execute(
            arguments = arguments,
            parentToolCallId = invocation?.toolCallId.orEmpty(),
            parentRound = invocation?.round ?: 1,
            onProgress = emit,
        )
    }
}
