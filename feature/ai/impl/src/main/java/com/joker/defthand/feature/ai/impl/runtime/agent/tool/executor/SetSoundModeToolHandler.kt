package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_sound_mode 工具参数。
 *
 * @param mode 目标响铃模式
 * @author Joker.X
 */
@Serializable
internal data class SetSoundModeArguments(
    val mode: AgentSoundMode,
)

/**
 * 设置响铃模式工具执行器。
 *
 * 先读取响铃模式，已处于目标模式时不做写入；否则写入音频服务并读回。
 * 进入静音模式可能被系统以缺少勿扰访问权限拒绝：此时经特权通道授予 DeftHand 勿扰访问权限后
 * 重试一次，仍被拒绝则返回明确失败，不假装模式已切换。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetSoundModeToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetSoundModeArguments>(
    name = NAME,
    argumentsSerializer = SetSoundModeArguments.serializer(),
) {

    /**
     * 设置响铃模式并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetSoundModeArguments): AgentToolOutcome {
        val expected = AgentAudioContract.ringerModeOf(arguments.mode)
        val before = facts.soundState().ringerMode ?: return stateUnavailable(arguments)
        if (before == expected) {
            return success(arguments, before, before, changed = false)
        }
        var accepted = facts.setRingerMode(expected)
        if (!accepted) {
            accepted = grantNotificationPolicy() && facts.setRingerMode(expected)
        }
        val after = facts.soundState().ringerMode ?: return stateUnavailable(arguments)
        if (after != expected) {
            return if (accepted) unconfirmed(arguments, before, after) else accessDenied(arguments)
        }
        return success(arguments, before, after, changed = before != after)
    }

    /**
     * 经特权通道授予勿扰访问权限。
     *
     * @return 授权命令被接受时为 true
     * @author Joker.X
     */
    private suspend fun grantNotificationPolicy(): Boolean {
        val command = AgentPrivilegeCommand.service(
            "notification",
            "allow_dnd",
            facts.packageName(),
        )
        return runner.execute(command, "授予勿扰访问权限") is AgentCommandRun.Accepted
    }

    /**
     * 构造成功载荷。
     *
     * @param arguments 工具参数
     * @param before 写入前响铃取值
     * @param after 写入后响铃取值
     * @param changed 模式是否发生变化
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun success(
        arguments: SetSoundModeArguments,
        before: Int,
        after: Int,
        changed: Boolean,
    ): AgentToolOutcome = AgentToolOutcome.success {
        put("mode", arguments.mode.mode)
        put("before_ringer_mode", before)
        put("after_ringer_mode", after)
        put("changed", changed)
        put("verified", true)
    }

    /**
     * 构造状态未确认结果。
     *
     * @param arguments 工具参数
     * @param before 写入前响铃取值
     * @param after 写入后响铃取值
     * @return 失败结果
     * @author Joker.X
     */
    private fun unconfirmed(
        arguments: SetSoundModeArguments,
        before: Int,
        after: Int,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
        message = "响铃模式请求已被接受，但读回模式未达到目标；先重新读取当前模式再决定是否重试。",
    ) {
        put("mode", arguments.mode.mode)
        put("before_ringer_mode", before)
        put("after_ringer_mode", after)
        put("verified", false)
    }

    /**
     * 构造权限被拒绝结果。
     *
     * @param arguments 工具参数
     * @return 失败结果
     * @author Joker.X
     */
    private fun accessDenied(arguments: SetSoundModeArguments): AgentToolOutcome =
        AgentToolOutcome.failure(
            code = AgentToolErrorCodes.ACTION_FAILED,
            message = "系统拒绝修改响铃模式；引导用户授予 DeftHand 勿扰访问权限后重试。",
        ) {
            put("mode", arguments.mode.mode)
            put("verified", false)
        }

    /**
     * 构造状态不可用结果。
     *
     * @param arguments 工具参数
     * @return 失败结果
     * @author Joker.X
     */
    private fun stateUnavailable(arguments: SetSoundModeArguments): AgentToolOutcome =
        AgentToolOutcome.failure(
            code = AgentToolErrorCodes.STATE_UNAVAILABLE,
            message = "未执行设置：无法读取当前响铃模式；确认系统音频服务可用后重试。",
        ) {
            put("mode", arguments.mode.mode)
        }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_sound_mode"
    }
}
