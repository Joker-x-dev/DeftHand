package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put

/**
 * 查询显示状态工具执行器。
 *
 * 亮度经显示服务的百分比接口读取，自动亮度、自动旋转与息屏时间读取设置表；
 * 亮度接口不可用时整次查询返回明确失败，避免模型按缺失的亮度值继续设置。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetDisplayStateToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询显示状态。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val run = runner.execute(
            AgentDisplayContract.brightnessReadCommand(),
            "读取屏幕亮度",
        )
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val brightness = AgentDisplayContract.parseBrightnessPercent(output)
            ?: return AgentDeviceToolSupport.stateUnavailable(
                target = "屏幕亮度",
                operation = "查询显示状态",
            )
        val settings = facts.displaySettings()
        return AgentToolOutcome.success {
            put("brightness_percent", brightness)
            put("brightness_round_percent", brightness.toInt())
            put("auto_brightness", settings.autoBrightness)
            put("auto_rotate", settings.autoRotate)
            put("screen_timeout_seconds", settings.screenTimeoutSeconds)
            put("user_id", facts.currentUserId())
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_display_state"
    }
}
