package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 查询手电筒工具执行器。
 *
 * 手电筒状态来自相机回调；设备没有闪光灯时返回设备不支持，闪光灯被相机占用时返回
 * 明确的可重试失败，不把不可用当作已关闭。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetFlashlightToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询手电筒状态。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome =
        when (val state = facts.flashlightState()) {
            is AgentFlashlightState.Reported -> AgentToolOutcome.success {
                put("enabled", state.enabled)
                put("available", true)
            }

            AgentFlashlightState.Busy -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "闪光灯暂不可用，可能正被相机占用；关闭相机后重试。",
            ) {
                put("available", true)
                put("enabled", null)
            }

            AgentFlashlightState.AccessDenied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED,
                message = "系统拒绝读取手电筒状态；引导用户授予 DeftHand 相机权限后重试。",
            ) {
                put("available", null)
            }

            AgentFlashlightState.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.DEVICE_UNSUPPORTED,
                message = "设备没有可用的闪光灯。",
            ) {
                put("available", false)
            }
        }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_flashlight"
    }
}
