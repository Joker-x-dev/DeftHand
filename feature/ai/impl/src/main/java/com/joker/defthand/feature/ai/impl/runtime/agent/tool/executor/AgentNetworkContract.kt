package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Wi-Fi 详情。
 *
 * @param ssid 当前 Wi-Fi 名称
 * @param rssiDbm 信号强度
 * @author Joker.X
 */
internal data class AgentWifiDetails(
    val ssid: String?,
    val rssiDbm: Int?,
)

/**
 * 联网补充信息命令与解析。
 *
 * 应用缺少 Wi-Fi 状态权限时，当前网络名称会被系统遮蔽；此时通过系统 Wi-Fi 服务的状态命令
 * 读取名称与信号强度。解析只取值，不返回保存的密码与网络配置。
 *
 * @author Joker.X
 */
internal object AgentNetworkContract {

    /** Wi-Fi 名称行。 */
    private val SSID_LINE = Regex("\\bSSID:\\s*([^,\\r\\n]+)")

    /** 信号强度行。 */
    private val RSSI_LINE = Regex("\\bRSSI:\\s*(-?\\d+)")

    /** Wi-Fi 状态命令。 */
    val statusCommand: AgentPrivilegeCommand.SystemService =
        AgentPrivilegeCommand.service("wifi", "status")

    /**
     * 解析 Wi-Fi 状态输出。
     *
     * @param output 命令输出
     * @return Wi-Fi 详情，无法解析时为 null
     * @author Joker.X
     */
    fun parseStatus(output: AgentPrivilegeOutput): AgentWifiDetails? {
        if (output.truncated) return null
        val text = output.stdout
        val ssid = SSID_LINE.find(text)?.groupValues?.get(1)?.trim()?.trim('"')
            ?.takeUnless { value -> value.isBlank() || value == "<unknown ssid>" }
        val rssi = RSSI_LINE.find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?.takeUnless { value -> value == -127 }
        if (ssid == null && rssi == null) return null
        return AgentWifiDetails(ssid = ssid, rssiDbm = rssi)
    }
}

/**
 * 媒体会话查询命令与解析。
 *
 * 媒体按键只送达活动媒体会话，因此会话列表同时充当目标存在性与读回依据：
 * 没有会话时按键不会产生任何效果，先返回失败比假装成功更有用。
 *
 * @author Joker.X
 */
internal object AgentMediaContract {

    /** 会话列表标题行。 */
    private const val SESSION_HEADER = "Sessions:"

    /** 媒体会话命令。 */
    val listSessionsCommand: AgentPrivilegeCommand.SystemService =
        AgentPrivilegeCommand.service("media_session", "list-sessions")

    /**
     * 解析会话列表。
     *
     * @param output 命令输出
     * @return 会话描述行，无法解析时为空列表
     * @author Joker.X
     */
    fun parseSessions(output: AgentPrivilegeOutput): List<String> {
        if (output.truncated) return emptyList()
        val lines = output.stdout.lineSequence().toList()
        val start = lines.indexOfFirst { line -> line.trim() == SESSION_HEADER }
        if (start < 0) return emptyList()
        return lines.drop(start + 1)
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
    }
}
