package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * get_device_state 工具参数。
 *
 * @param target 系统开关名称
 * @author Joker.X
 */
@Serializable
internal data class GetDeviceStateArguments(
    val target: AgentDeviceToggle,
)

/**
 * 查询系统开关工具执行器。
 *
 * 每个开关对应一条固定的读取命令，输出按开关类型解析；解析不到明确状态时返回
 * 状态不可用，不把「关闭」当成默认值。NFC 没有稳定的读取接口，返回设备不支持。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetDeviceStateToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<GetDeviceStateArguments>(
    name = NAME,
    argumentsSerializer = GetDeviceStateArguments.serializer(),
) {

    /**
     * 命令支持范围仅由开关类型决定，禁止为无实现的子操作引导授权。
     * @param arguments 目标开关
     * @return 无可用命令时的失败结果
     */
    override fun invalidOperation(arguments: GetDeviceStateArguments): AgentToolOutcome? =
        if (AgentDeviceToggleContract.readCommand(arguments.target, 0) == null) unsupported(arguments.target) else null

    /**
     * 查询开关状态。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GetDeviceStateArguments): AgentToolOutcome {
        val userId = facts.currentUserId()
        val command = AgentDeviceToggleContract.readCommand(arguments.target, userId)
            ?: return unsupported(arguments.target)
        val run = runner.execute(command, "读取" + arguments.target.target)
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val enabled = AgentDeviceToggleContract.parseState(arguments.target, output)
            ?: return AgentDeviceToolSupport.stateUnavailable(
                target = arguments.target.target,
                operation = "查询开关",
            )
        return AgentToolOutcome.success {
            put("target", arguments.target.target)
            put("enabled", enabled)
            put("user_id", userId)
        }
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
        message = target.target + " 没有稳定的系统读取接口；引导用户在系统设置中查看该开关。",
    ) {
        put("target", target.target)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_device_state"
    }
}
