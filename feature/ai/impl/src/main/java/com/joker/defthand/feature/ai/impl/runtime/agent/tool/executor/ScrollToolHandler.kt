package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable

/**
 * scroll 工具参数。
 *
 * @param direction 内容浏览方向
 * @param amount 滚动幅度
 * @author Joker.X
 */
@Serializable
internal data class ScrollArguments(
    val direction: AgentScrollDirection,
    val amount: AgentScrollAmount = AgentScrollAmount.PAGE,
)

/**
 * 滚动当前屏幕工具执行器。
 *
 * 以整块屏幕为滚动容器，移动结果与边界判定由 [AgentScrollRunner] 统一给出。
 *
 * @param runner 滚动执行器
 * @author Joker.X
 */
internal class ScrollToolHandler(
    private val runner: AgentScrollRunner,
) : AgentToolHandler<ScrollArguments>(
    name = NAME,
    argumentsSerializer = ScrollArguments.serializer(),
) {

    /**
     * 执行屏幕滚动。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ScrollArguments): AgentToolOutcome =
        runner.scrollScreen(arguments.direction, arguments.amount)

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "scroll"
    }
}
