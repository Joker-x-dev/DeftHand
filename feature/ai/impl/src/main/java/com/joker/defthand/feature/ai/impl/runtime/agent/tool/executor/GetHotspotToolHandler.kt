package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 查询个人热点状态工具执行器。
 *
 * 系统没有提供可直接查询热点开关的 shell 接口（`cmd tethering` 在 Android 14+ 返回
 * "No shell command implementation."），因此以软热点网络接口是否存在作为判定依据：
 * 热点开启时网络栈会创建 ap0、swlan0、wlan1 或 softap0 一类的接口。
 *
 * 判定为「关闭」需要接口列表可读；列表读取失败时返回状态不可用，不把读取失败当成关闭。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class GetHotspotToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询热点状态。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val run = runner.execute(LIST_INTERFACES, "读取网络接口")
        if (run is AgentCommandRun.Rejected) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.PRIVILEGE_UNAVAILABLE,
                message = "无法读取网络接口，无法判定热点状态；先连接 Root 或 Shizuku 特权服务后重试。",
            )
        }
        val output = (run as AgentCommandRun.Accepted).output
        val interfaces = output.stdout.lineSequence()
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .toList()
        if (interfaces.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "网络接口列表为空，无法判定热点状态。",
            )
        }
        val hotspotInterface = interfaces.firstOrNull { name -> name in HOTSPOT_INTERFACES } ?:
            interfaces.firstOrNull { name -> name.startsWith(HOTSPOT_PREFIX) }
        return AgentToolOutcome.success {
            put("enabled", hotspotInterface != null)
            put("interface", hotspotInterface)
            put("source", SOURCE_INTERFACE)
        }
    }

    /** 工具名与判定来源。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_hotspot"

        /** 判定来源：网络接口列表。 */
        const val SOURCE_INTERFACE = "network_interface"

        /** 列举网络接口的名称目录。 */
        private val LIST_INTERFACES: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
            executable = "/system/bin/ls",
            arguments = listOf("/sys/class/net"),
            maxOutputBytes = 8 * 1024,
        )

        /** 常见软热点接口名。 */
        private val HOTSPOT_INTERFACES = setOf("ap0", "swlan0", "wlan1", "softap0")

        /** 软热点接口名前缀。 */
        private const val HOTSPOT_PREFIX = "ap"
    }
}
