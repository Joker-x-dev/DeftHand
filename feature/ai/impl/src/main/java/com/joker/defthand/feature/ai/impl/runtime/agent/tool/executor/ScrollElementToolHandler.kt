package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.joker.defthand.feature.ai.impl.component.message

/**
 * scroll_element 工具参数。
 *
 * @param index 观察快照中的可滚动节点编号
 * @param observationId 与 [index] 来自同一次观察的快照标识
 * @param direction 内容浏览方向
 * @param amount 滚动幅度
 * @author Joker.X
 */
@Serializable
internal data class ScrollElementArguments(
    val index: Int,
    @SerialName("observation_id")
    val observationId: String,
    val direction: AgentScrollDirection,
    val amount: AgentScrollAmount = AgentScrollAmount.PAGE,
)

/**
 * 滚动快照节点工具执行器。
 *
 * 以节点范围作为滚动容器，避免滚动落到页面其它列表；节点范围无效时按参数错误返回。
 *
 * @param resolver 节点目标解析器
 * @param runner 滚动执行器
 * @author Joker.X
 */
internal class ScrollElementToolHandler(
    private val resolver: AgentNodeTargetResolver,
    private val runner: AgentScrollRunner,
) : AgentToolHandler<ScrollElementArguments>(
    name = NAME,
    argumentsSerializer = ScrollElementArguments.serializer(),
) {

    /**
     * 执行节点滚动。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ScrollElementArguments): AgentToolOutcome {
        val target = when (val outcome = resolver.resolve(arguments.index, arguments.observationId)) {
            is AgentNodeTargetOutcome.Found -> outcome
            is AgentNodeTargetOutcome.Missing ->
                return AgentToolOutcome.failure(outcome.code, outcome.message)
        }
        val container = target.node.bounds
        if (!container.valid) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.NODE_INVALID,
                message = "编号为 " + target.node.index + " 的节点范围无效，无法规划滑动手势。",
            )
        }
        return runner.scroll(arguments.direction, arguments.amount, container)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "scroll_element"
    }
}
