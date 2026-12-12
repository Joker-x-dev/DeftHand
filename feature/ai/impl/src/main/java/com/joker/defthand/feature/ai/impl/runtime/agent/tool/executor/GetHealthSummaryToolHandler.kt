package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 健康摘要参数。
 *
 * @param days 汇总最近天数，默认 7
 * @author Joker.X
 */
@Serializable
internal data class GetHealthSummaryArguments(
    val days: Int? = null,
)

/**
 * 健康数据摘要工具执行器。
 *
 * 步数、睡眠、心率等健康记录只能经 Health Connect 授权读取，系统没有对应的 shell 转储；
 * `dumpsys healthconnect` 并不存在，`android.hardware.health` 只提供电池健康状态。
 * 因此在未接入 Health Connect 数据源前，本工具返回明确的「能力未接入」失败并给出用户可执行动作，
 * 不返回空摘要，也不伪造步数。
 *
 * @author Joker.X
 */
internal class GetHealthSummaryToolHandler :
    AgentToolHandler<GetHealthSummaryArguments>(
        name = NAME,
        argumentsSerializer = GetHealthSummaryArguments.serializer(),
    ) {

    /**
     * 读取健康摘要。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GetHealthSummaryArguments): AgentToolOutcome {
        val days = (arguments.days ?: DEFAULT_DAYS).coerceIn(MIN_DAYS, MAX_DAYS)
        return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.BACKEND_NOT_AVAILABLE,
            message = "健康数据需要经 Health Connect 授权读取，当前执行层尚未接入健康数据源，" +
                "无法返回步数、睡眠、心率等记录；请引导用户在系统 Health Connect 或健康应用中查看。",
        ) {
            put("days", days)
            put("required_capability", CAPABILITY)
            put("available", false)
        }
    }

    /** 工具名与能力标识。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_health_summary"

        /** 默认汇总天数。 */
        const val DEFAULT_DAYS = 7

        /** 最小汇总天数。 */
        const val MIN_DAYS = 1

        /** 最大汇总天数。 */
        const val MAX_DAYS = 30

        /** 需要的能力标识。 */
        private const val CAPABILITY = "health_connect"
    }
}
