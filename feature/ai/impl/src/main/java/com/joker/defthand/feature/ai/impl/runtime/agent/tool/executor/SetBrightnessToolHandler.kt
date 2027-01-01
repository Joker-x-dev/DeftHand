package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_brightness 工具参数。
 *
 * @param percent 目标亮度百分比
 * @author Joker.X
 */
@Serializable
internal data class SetBrightnessArguments(
    val percent: Int,
)

/**
 * 设置屏幕亮度工具执行器。
 *
 * 亮度经显示服务的百分比接口写入，写入后读取实际百分比：系统亮度曲线会把设置值映射到
 * 离散档位，因此允许 1 个百分点的误差。超过误差返回状态未确认，读不到返回状态不可用。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetBrightnessToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetBrightnessArguments>(
    name = NAME,
    argumentsSerializer = SetBrightnessArguments.serializer(),
) {

    /**
     * 校验操作参数，拦截无效授权请求。
     * @param arguments 已解码参数
     * @return 参数错误或空引用
     */
    override fun invalidOperation(arguments: SetBrightnessArguments): AgentToolOutcome? {
        if (arguments.percent !in 0..100) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "percent 必须在 0 到 100 之间。",
            )
        }
        return null
    }

    /**
     * 设置亮度并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetBrightnessArguments): AgentToolOutcome {
        val beforeRun = runner.execute(
            AgentDisplayContract.brightnessReadCommand(),
            "读取屏幕亮度",
        )
        if (beforeRun is AgentCommandRun.Rejected) return beforeRun.outcome
        val before = AgentDisplayContract.parseBrightnessPercent(
            (beforeRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "屏幕亮度",
            operation = "设置屏幕亮度",
        )
        val write = runner.execute(
            AgentDisplayContract.brightnessWriteCommand(arguments.percent),
            "设置屏幕亮度",
        )
        if (write is AgentCommandRun.Rejected) return write.outcome
        val afterRun = runner.execute(
            AgentDisplayContract.brightnessReadCommand(),
            "读取屏幕亮度",
        )
        if (afterRun is AgentCommandRun.Rejected) return afterRun.outcome
        val after = AgentDisplayContract.parseBrightnessPercent(
            (afterRun as AgentCommandRun.Accepted).output,
        ) ?: return AgentDeviceToolSupport.stateUnavailable(
            target = "屏幕亮度",
            operation = "设置屏幕亮度",
        )
        val verified = abs(after - arguments.percent) <= AgentDisplayContract.BRIGHTNESS_TOLERANCE
        if (!verified) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "亮度请求已被接受，但读回值与目标相差超过 1%；先重新读取当前亮度再决定是否重试。",
            ) {
                put("percent", arguments.percent)
                put("before_percent", before)
                put("after_percent", after)
                put("user_id", facts.currentUserId())
                put("verified", false)
            }
        }
        return AgentToolOutcome.success {
            put("percent", arguments.percent)
            put("before_percent", before)
            put("after_percent", after)
            put("user_id", facts.currentUserId())
            put("verified", true)
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_brightness"
    }
}
