package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 热点开关工具参数。
 *
 * @param enabled 目标状态，true 开启，false 关闭
 * @author Joker.X
 */
@Serializable
internal data class SetHotspotArguments(
    val enabled: Boolean,
)

/**
 * 设置个人热点工具执行器。
 *
 * Android 没有稳定的 shell 接口切换网络共享：`cmd tethering` 在 Android 14+ 直接返回
 * "No shell command implementation."，`cmd wifi` 也不提供软热点开关子命令。
 * 因此本工具在确认接口不可用后返回明确的「设备不支持」失败，并给出用户可执行的替代路径，
 * 不伪造成功，也不冒险用非公开的 binder 调用改动用户网络配置。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class SetHotspotToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<SetHotspotArguments>(
    name = NAME,
    argumentsSerializer = SetHotspotArguments.serializer(),
) {

    /**
     * 尝试设置热点。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetHotspotArguments): AgentToolOutcome {
        // 探测一次切换接口。命令返回非 0 正是"没有实现"的表现，因此直接读取原始结果，
        // 不用统一失败映射覆盖掉可区分的"设备不支持"语义。
        val probe = runner.run(PROBE_COMMAND)
        if (probe is AgentPrivilegeResult.Failed) {
            return probe.reason.toToolOutcome("探测热点切换接口")
        }
        val output = (probe as AgentPrivilegeResult.Completed).output
        val unsupported = output.stdout.contains(UNSUPPORTED_MARKER) ||
            output.stderr.contains(UNSUPPORTED_MARKER)
        return AgentToolOutcome.failure(
            code = if (unsupported) {
                AgentToolErrorCodes.DEVICE_UNSUPPORTED
            } else {
                AgentToolErrorCodes.TOOL_NOT_IMPLEMENTED
            },
            message = "系统未提供可用的热点切换接口，未执行任何写入；" +
                "请在系统设置 → 网络与互联网 → 热点与网络共享 中手动开关，或告知用户后由用户操作。",
        ) {
            put("expected", arguments.enabled)
            put("verified", false)
            put("changed", false)
            put("attempted", false)
        }
    }

    /** 工具名与探测命令。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_hotspot"

        /** 未实现 shell 命令的返回标记。 */
        private const val UNSUPPORTED_MARKER = "No shell command implementation"

        /** 探测 tethering 服务是否提供 shell 命令。 */
        private val PROBE_COMMAND: AgentPrivilegeCommand.SystemService =
            AgentPrivilegeCommand.service("tethering", "help")
    }
}
