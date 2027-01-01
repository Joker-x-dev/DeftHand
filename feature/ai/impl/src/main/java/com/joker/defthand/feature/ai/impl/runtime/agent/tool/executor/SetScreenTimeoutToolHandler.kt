package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_screen_timeout 工具参数。
 *
 * @param seconds 自动息屏秒数
 * @author Joker.X
 */
@Serializable
internal data class SetScreenTimeoutArguments(
    val seconds: Int,
)

/**
 * 设置自动息屏时间工具执行器。
 *
 * 秒数换算为设置表使用的毫秒后写入，写入后按毫秒读回比较；命令被接受但读回不一致时
 * 返回状态未确认，读不到返回状态不可用。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetScreenTimeoutToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetScreenTimeoutArguments>(
    name = NAME,
    argumentsSerializer = SetScreenTimeoutArguments.serializer(),
) {

    /**
     * 校验操作参数，拦截无效授权请求。
     * @param arguments 已解码参数
     * @return 参数错误或空引用
     */
    override fun invalidOperation(arguments: SetScreenTimeoutArguments): AgentToolOutcome? {
        if (arguments.seconds !in MIN_SECONDS..MAX_SECONDS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "seconds 必须在 " + MIN_SECONDS + " 到 " + MAX_SECONDS + " 之间。",
            )
        }
        return null
    }

    /**
     * 设置息屏时间并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetScreenTimeoutArguments): AgentToolOutcome {
        val userId = facts.currentUserId()
        val readCommand = AgentDisplayContract.screenTimeoutReadCommand(userId)
        val beforeRun = runner.execute(readCommand, "读取息屏时间")
        if (beforeRun is AgentCommandRun.Rejected) return beforeRun.outcome
        val before = AgentDisplayContract.parseScreenTimeoutMillis(
            (beforeRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "息屏时间",
            operation = "设置息屏时间",
        )
        val write = runner.execute(
            AgentDisplayContract.screenTimeoutWriteCommand(arguments.seconds, userId),
            "设置息屏时间",
        )
        if (write is AgentCommandRun.Rejected) return write.outcome
        val afterRun = runner.execute(readCommand, "读取息屏时间")
        if (afterRun is AgentCommandRun.Rejected) return afterRun.outcome
        val after = AgentDisplayContract.parseScreenTimeoutMillis(
            (afterRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "息屏时间",
            operation = "设置息屏时间",
        )
        val expectedMillis = arguments.seconds * 1_000L
        if (after != expectedMillis) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "息屏时间请求已被接受，但读回值未达到目标；先重新读取当前值再决定是否重试。",
            ) {
                put("seconds", arguments.seconds)
                put("before_millis", before)
                put("after_millis", after)
                put("expected_millis", expectedMillis)
                put("verified", false)
            }
        }
        return AgentToolOutcome.success {
            put("seconds", arguments.seconds)
            put("before_millis", before)
            put("after_millis", after)
            put("expected_millis", expectedMillis)
            put("user_id", userId)
            put("verified", true)
        }
    }

    /** 工具名与取值边界。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_screen_timeout"

        /** 允许的最小秒数。 */
        const val MIN_SECONDS = 15

        /** 允许的最大秒数。 */
        const val MAX_SECONDS = 1_800
    }
}
