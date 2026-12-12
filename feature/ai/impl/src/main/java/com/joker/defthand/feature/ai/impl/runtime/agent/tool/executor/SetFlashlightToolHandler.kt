package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_flashlight 工具参数。
 *
 * @param enabled 目标状态
 * @author Joker.X
 */
@Serializable
internal data class SetFlashlightArguments(
    val enabled: Boolean,
)

/**
 * 设置手电筒工具执行器。
 *
 * 先读取实际状态，已处于目标状态时不重复切换；写入后再次读取相机回调状态，
 * 读回一致才返回 verified=true。系统拒绝控制或闪光灯被占用分别返回明确原因，
 * 不把「请求已提交」当成「已经点亮」。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetFlashlightToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetFlashlightArguments>(
    name = NAME,
    argumentsSerializer = SetFlashlightArguments.serializer(),
) {

    /**
     * 设置手电筒并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetFlashlightArguments): AgentToolOutcome {
        val beforeState = facts.flashlightState()
        if (beforeState == AgentFlashlightState.AccessDenied) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED,
                message = "系统拒绝访问手电筒；引导用户授予 DeftHand 相机权限后重试。",
            ) {
                put("enabled", arguments.enabled)
            }
        }
        val before = (beforeState as? AgentFlashlightState.Reported)?.enabled
        if (before == arguments.enabled) {
            return success(arguments, before, before, changed = false)
        }
        when (facts.setFlashlight(arguments.enabled)) {
            AgentFlashlightWrite.AccessDenied -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED,
                message = "系统拒绝手电筒控制；引导用户授予 DeftHand 相机权限后重试。",
            ) {
                put("enabled", arguments.enabled)
            }

            AgentFlashlightWrite.Busy -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "闪光灯被相机占用或暂不可操作；关闭相机后重试。",
            ) {
                put("enabled", arguments.enabled)
            }

            AgentFlashlightWrite.Unavailable -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.DEVICE_UNSUPPORTED,
                message = "设备没有可用的闪光灯。",
            ) {
                put("available", false)
            }

            AgentFlashlightWrite.Accepted -> Unit
        }
        val after = (facts.flashlightState() as? AgentFlashlightState.Reported)?.enabled
        if (after != arguments.enabled) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "手电筒请求已提交，但读回状态与目标不一致；先查询当前状态再决定是否重试。",
            ) {
                put("enabled", arguments.enabled)
                put("before", before)
                put("after", after)
                put("verified", false)
            }
        }
        return success(arguments, before, after, changed = before != after)
    }

    /**
     * 构造成功载荷。
     *
     * @param arguments 工具参数
     * @param before 写入前状态
     * @param after 写入后状态
     * @param changed 状态是否发生变化
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun success(
        arguments: SetFlashlightArguments,
        before: Boolean?,
        after: Boolean?,
        changed: Boolean,
    ): AgentToolOutcome = AgentToolOutcome.success {
        put("enabled", after)
        put("before", before)
        put("after", after)
        put("expected", arguments.enabled)
        put("changed", changed)
        put("verified", true)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_flashlight"
    }
}
