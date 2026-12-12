package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * 查询联网信息工具执行器。
 *
 * 联网状态直接读取系统连接管理器；应用缺少 Wi-Fi 状态权限时当前网络名称会被遮蔽，
 * 此时经特权通道读取 Wi-Fi 服务状态补齐名称与信号强度。结果不含保存的网络与密码，
 * 网络名称属于个人环境信息，结果标记为敏感。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class NetworkInfoToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询联网信息。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val state = facts.networkState()
        var ssid = state.wifiSsid
        var rssi = state.wifiRssiDbm
        var source = SOURCE_SYSTEM
        if (ssid == null || rssi == null) {
            val run = runner.execute(AgentNetworkContract.statusCommand, "读取 Wi-Fi 状态")
            if (run is AgentCommandRun.Accepted) {
                val details = AgentNetworkContract.parseStatus(run.output)
                if (details != null) {
                    ssid = ssid ?: details.ssid
                    rssi = rssi ?: details.rssiDbm
                    source = SOURCE_WIFI_SERVICE
                }
            }
        }
        return AgentToolOutcome.success(sensitive = true) {
            put("connected", state.connected)
            put("validated", state.validated)
            put("metered", state.metered)
            put("transports", buildJsonArray { state.transports.forEach { add(it) } })
            put("wifi_enabled", state.wifiEnabled)
            put("ssid", ssid)
            put("rssi_dbm", rssi)
            put("wifi_source", source)
            put("note", NOTE_PASSWORD)
        }
    }

    /** 工具名与来源标记。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "network_info"

        /** 来源：系统连接管理器。 */
        const val SOURCE_SYSTEM = "connectivity_manager"

        /** 来源：Wi-Fi 服务。 */
        const val SOURCE_WIFI_SERVICE = "wifi_service"

        /** 凭据说明。 */
        const val NOTE_PASSWORD = "结果不包含任何已保存网络的密码。"
    }
}
