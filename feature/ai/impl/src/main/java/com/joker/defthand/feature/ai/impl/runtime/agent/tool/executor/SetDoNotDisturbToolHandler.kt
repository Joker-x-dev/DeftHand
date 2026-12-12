package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_do_not_disturb 工具参数。
 *
 * @param mode 目标勿扰模式
 * @author Joker.X
 */
@Serializable
internal data class SetDoNotDisturbArguments(
    val mode: AgentDoNotDisturbMode,
)

/**
 * 设置勿扰模式工具执行器。
 *
 * 先读取中断过滤值，已处于目标模式时不做写入；否则经通知服务设置勿扰并读回。
 * 读回一致返回 verified=true，读回不一致返回状态未确认。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetDoNotDisturbToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetDoNotDisturbArguments>(
    name = NAME,
    argumentsSerializer = SetDoNotDisturbArguments.serializer(),
) {

    /**
     * 设置勿扰模式并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetDoNotDisturbArguments): AgentToolOutcome {
        val userId = facts.currentUserId()
        val readCommand = AgentDisplayContract.doNotDisturbReadCommand(userId)
        val beforeRun = runner.execute(readCommand, "读取勿扰模式")
        if (beforeRun is AgentCommandRun.Rejected) return beforeRun.outcome
        val before = AgentDisplayContract.parseZenMode(
            (beforeRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "勿扰模式",
            operation = "设置勿扰模式",
        )
        val expected = AgentDisplayContract.zenModeOf(arguments.mode)
        if (before == expected) {
            return success(arguments, before, before, changed = false)
        }
        val write = runner.execute(
            AgentDisplayContract.doNotDisturbWriteCommand(arguments.mode),
            "设置勿扰模式",
        )
        if (write is AgentCommandRun.Rejected) return write.outcome
        val afterRun = runner.execute(readCommand, "读取勿扰模式")
        if (afterRun is AgentCommandRun.Rejected) return afterRun.outcome
        val after = AgentDisplayContract.parseZenMode(
            (afterRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "勿扰模式",
            operation = "设置勿扰模式",
        )
        if (after != expected) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "勿扰请求已被接受，但读回模式未达到目标；先重新读取当前模式再决定是否重试。",
            ) {
                put("mode", arguments.mode.mode)
                put("before_zen_mode", before)
                put("after_zen_mode", after)
                put("expected_zen_mode", expected)
                put("verified", false)
            }
        }
        return success(arguments, before, after, changed = before != after)
    }

    /**
     * 构造成功载荷。
     *
     * @param arguments 工具参数
     * @param before 写入前中断过滤值
     * @param after 写入后中断过滤值
     * @param changed 模式是否发生变化
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun success(
        arguments: SetDoNotDisturbArguments,
        before: Int,
        after: Int,
        changed: Boolean,
    ): AgentToolOutcome = AgentToolOutcome.success {
        put("mode", arguments.mode.mode)
        put("before_zen_mode", before)
        put("after_zen_mode", after)
        put("expected_zen_mode", AgentDisplayContract.zenModeOf(arguments.mode))
        put("changed", changed)
        put("verified", true)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_do_not_disturb"
    }
}
