package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * wait 工具参数。
 *
 * @param durationMs 等待时长，取值 100 到 30000
 * @author Joker.X
 */
@Serializable
internal data class WaitArguments(
    @SerialName("duration_ms")
    val durationMs: Int = DEFAULT_DURATION_MS,
) {

    /** 默认等待时长。 */
    companion object {

        /** 等待时长默认值（毫秒）。 */
        const val DEFAULT_DURATION_MS = 1_000
    }
}

/**
 * 等待工具执行器。
 *
 * 时长按工具 Schema 声明的上下界收拢，避免模型给出无意义的等待；需要可验证条件时使用
 * wait_for_text 或 wait_for_package。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class WaitToolHandler(
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<WaitArguments>(
    name = NAME,
    argumentsSerializer = WaitArguments.serializer(),
) {

    /**
     * 执行等待。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WaitArguments): AgentToolOutcome {
        val duration = arguments.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        gateway.pause(duration.toLong())
        return AgentToolOutcome.success {
            put("waited_ms", duration)
        }
    }

    /** 工具名与时长边界。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "wait"

        /** 允许的最短等待时长（毫秒）。 */
        const val MIN_DURATION_MS = 100

        /** 允许的最长等待时长（毫秒）。 */
        const val MAX_DURATION_MS = 30_000
    }
}
