package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_device_state 工具参数。
 *
 * @param target 系统开关名称
 * @param enabled 目标状态
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @author Joker.X
 */
@Serializable
internal data class SetDeviceStateArguments(
    val target: AgentDeviceToggle,
    val enabled: Boolean,
    @SerialName("user_id")
    val userId: Int? = null,
)

/**
 * 开关状态读取分支。
 *
 * @author Joker.X
 */
private sealed interface AgentSwitchState {

    /**
     * 已读到明确状态。
     *
     * @param enabled 开关状态
     * @author Joker.X
     */
    data class Known(val enabled: Boolean) : AgentSwitchState

    /**
     * 读取失败。
     *
     * @param outcome 已转换的失败结果
     * @author Joker.X
     */
    data class Failed(val outcome: AgentToolOutcome) : AgentSwitchState
}

/**
 * 设置系统开关工具执行器。
 *
 * 先读取当前状态，已处于目标状态时不做切换；否则执行固定的写入命令并读回。
 * 命令被接受不等于状态已改变：读回一致返回 verified=true，读回不一致返回状态未确认。
 * 异步切换的系统开关可能在命令返回后才稳定，未确认时由模型先查询再决定是否重试。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetDeviceStateToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetDeviceStateArguments>(
    name = NAME,
    argumentsSerializer = SetDeviceStateArguments.serializer(),
) {

    /**
     * 命令支持范围仅由开关类型决定，禁止为无实现的子操作引导授权。
     * @param arguments 目标开关
     * @return 无可用命令时的失败结果
     */
    override fun invalidOperation(arguments: SetDeviceStateArguments): AgentToolOutcome? =
        if (AgentDeviceToggleContract.commandsFor(arguments.target, arguments.enabled, 0) == null) unsupported(arguments.target) else null

    /**
     * 设置开关并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetDeviceStateArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        val commands = AgentDeviceToggleContract.commandsFor(
            toggle = arguments.target,
            enabled = arguments.enabled,
            userId = userId,
        ) ?: return unsupported(arguments.target)
        val before = when (val read = readState(commands.read, arguments.target)) {
            is AgentSwitchState.Failed -> return read.outcome
            is AgentSwitchState.Known -> read.enabled
        }
        if (before == arguments.enabled) {
            return success(arguments, userId, before, before, changed = false)
        }
        val write = runner.execute(commands.write, "设置" + arguments.target.target)
        if (write is AgentCommandRun.Rejected) return write.outcome
        val after = when (val read = readState(commands.read, arguments.target)) {
            is AgentSwitchState.Failed -> return AgentDeviceToolSupport.stateUnavailable(
                target = arguments.target.target,
                operation = "设置开关",
            )

            is AgentSwitchState.Known -> read.enabled
        }
        if (after != arguments.enabled) {
            return unconfirmed(arguments, userId, before, after)
        }
        return success(arguments, userId, before, after, changed = before != after)
    }

    /**
     * 读取开关当前状态。
     *
     * @param command 读取命令
     * @param target 系统开关
     * @return 读取分支
     * @author Joker.X
     */
    private suspend fun readState(
        command: AgentPrivilegeCommand,
        target: AgentDeviceToggle,
    ): AgentSwitchState = when (val run = runner.execute(command, "读取" + target.target)) {
        is AgentCommandRun.Rejected -> AgentSwitchState.Failed(run.outcome)
        is AgentCommandRun.Accepted -> {
            val enabled = AgentDeviceToggleContract.parseState(target, run.output)
            if (enabled == null) {
                AgentSwitchState.Failed(
                    AgentDeviceToolSupport.stateUnavailable(
                        target = target.target,
                        operation = "读取开关",
                    ),
                )
            } else {
                AgentSwitchState.Known(enabled)
            }
        }
    }

    /**
     * 构造成功载荷。
     *
     * @param arguments 工具参数
     * @param userId 生效用户
     * @param before 写入前状态
     * @param after 写入后状态
     * @param changed 状态是否发生变化
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun success(
        arguments: SetDeviceStateArguments,
        userId: Int,
        before: Boolean,
        after: Boolean,
        changed: Boolean,
    ): AgentToolOutcome = AgentToolOutcome.success {
        put("target", arguments.target.target)
        put("user_id", userId)
        put("scope", "device")
        put("before", before)
        put("after", after)
        put("expected", arguments.enabled)
        put("changed", changed)
        put("verified", after == arguments.enabled)
        put("status", STATUS_VERIFIED)
    }

    /**
     * 构造状态未确认结果。
     *
     * @param arguments 工具参数
     * @param userId 生效用户
     * @param before 写入前状态
     * @param after 写入后状态
     * @return 失败结果
     * @author Joker.X
     */
    private fun unconfirmed(
        arguments: SetDeviceStateArguments,
        userId: Int,
        before: Boolean,
        after: Boolean,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
        message = "切换请求已被接受，但读回状态与目标不一致；先查询当前状态再决定是否重试。",
    ) {
        put("target", arguments.target.target)
        put("user_id", userId)
        put("scope", "device")
        put("before", before)
        put("after", after)
        put("expected", arguments.enabled)
        put("verified", false)
        put("status", STATUS_UNCONFIRMED)
    }

    /**
     * 构造设备不支持的失败结果。
     *
     * @param target 系统开关
     * @return 失败结果
     * @author Joker.X
     */
    private fun unsupported(target: AgentDeviceToggle): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.DEVICE_UNSUPPORTED,
        message = target.target + " 没有稳定的系统切换接口；引导用户在系统设置中手动切换。",
    ) {
        put("target", target.target)
    }

    /** 工具名与状态标记。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_device_state"

        /** 状态：读回已验证。 */
        const val STATUS_VERIFIED = "verified"

        /** 状态：命令已接受但未确认。 */
        const val STATUS_UNCONFIRMED = "unconfirmed"
    }
}
