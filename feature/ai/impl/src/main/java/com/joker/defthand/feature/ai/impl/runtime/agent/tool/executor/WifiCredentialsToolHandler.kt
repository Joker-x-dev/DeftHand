package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * Wi-Fi 凭据查询工具参数。
 *
 * @param ssid 可选的精确 Wi-Fi 名称
 * @param limit 最多返回数量，默认 20
 * @author Joker.X
 */
@Serializable
internal data class WifiCredentialsArguments(
    val ssid: String? = null,
    val limit: Int? = null,
)

/**
 * 读取已保存 Wi-Fi 模板的工具执行器。
 *
 * 从 `dumpsys wifi` 的已保存网络配置中提取 SSID 与预共享密钥。
 * 新版 Android 在非特权读取时会把密钥替换为占位符，此时结果里 `password` 为空，
 * 并通过 `password_available=false` 明确告知，不把占位符当成真实密码返回。
 *
 * 结果包含网络口令，整体标记为敏感，不写入持久会话。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class WifiCredentialsToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<WifiCredentialsArguments>(
    name = NAME,
    argumentsSerializer = WifiCredentialsArguments.serializer(),
) {

    /**
     * 读取已保存的 Wi-Fi 凭据。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WifiCredentialsArguments): AgentToolOutcome {
        val limit = (arguments.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val run = runner.execute(DUMP_COMMAND, "读取 Wi-Fi 配置")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val networks = AgentWifiConfigurationParser.parse(output.stdout, arguments.ssid, limit)
        if (networks.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "未能从 Wi-Fi 配置中解析出已保存网络；确认特权通道已连接后重试。",
            ) { put("count", 0) }
        }
        val withPassword = networks.count { network -> network.password != null }
        return AgentToolOutcome.success(sensitive = true) {
            put("count", networks.size)
            put("password_available", withPassword > 0)
            put(
                "networks",
                buildJsonArray {
                    networks.forEach { network ->
                        add(buildJsonObject {
                            put("ssid", network.ssid)
                            put("password", network.password)
                        })
                    }
                },
            )
            if (withPassword < networks.size) put("note", NOTE_REDACTED)
        }
    }

    /** 工具名、默认值与命令。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "wifi_credentials"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 最大返回数量。 */
        const val MAX_LIMIT = 50

        /** 密钥被系统遮蔽时的说明。 */
        private const val NOTE_REDACTED =
            "部分网络的口令被系统遮蔽为占位符，password 为 null 表示未能取得明文。"

        /** Wi-Fi 服务转储命令。 */
        private val DUMP_COMMAND: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
            executable = "/system/bin/dumpsys",
            arguments = listOf("wifi"),
            maxOutputBytes = 2 * 1024 * 1024,
        )
    }
}

/**
 * 已保存的 Wi-Fi 网络。
 *
 * @param ssid 网络名称
 * @param password 预共享密钥，被系统遮蔽或网络为开放网络时为 null
 * @author Joker.X
 */
internal data class AgentWifiNetwork(
    val ssid: String,
    val password: String?,
)

/**
 * Wi-Fi 配置转储解析。
 *
 * 只读取形如 `SSID: "name"` 与 `mPsk="secret"`（或 `psk="secret"`）的字段；
 * 系统用 `*` 遮蔽口令时把口令置空，避免把遮蔽占位符当成真实密码。
 *
 * @author Joker.X
 */
internal object AgentWifiConfigurationParser {

    /** SSID 字段。 */
    private val SSID_FIELD = Regex("\\bSSID:\\s*\"([^\"]*)\"")

    /** 预共享密钥字段。 */
    private val PSK_FIELD = Regex("\\b(?:mPsk|psk|key)=\"([^\"]*)\"")

    /**
     * 解析已保存网络。
     *
     * @param dump Wi-Fi 服务转储文本
     * @param ssidFilter 可选的 SSID 过滤
     * @param limit 最多返回数量
     * @return 网络列表，保持转储中的出现顺序
     * @author Joker.X
     */
    fun parse(dump: String, ssidFilter: String?, limit: Int): List<AgentWifiNetwork> {
        val networks = mutableListOf<AgentWifiNetwork>()
        var currentSsid: String? = null
        var currentPassword: String? = null
        fun flush() {
            val ssid = currentSsid ?: return
            if (ssid.isNotEmpty()) {
                networks += AgentWifiNetwork(ssid = ssid, password = currentPassword)
            }
            currentSsid = null
            currentPassword = null
        }
        dump.lineSequence().forEach { line ->
            val ssidMatch = SSID_FIELD.find(line)
            if (ssidMatch != null) {
                flush()
                currentSsid = ssidMatch.groupValues[1]
            }
            val pskMatch = PSK_FIELD.find(line)
            if (pskMatch != null && currentSsid != null) {
                val value = pskMatch.groupValues[1]
                // 系统以星号遮蔽口令时保留 null，表示未取得明文。
                currentPassword = value.takeUnless { it.isBlank() || it.all { ch -> ch == '*' } }
            }
            if (line.contains("WifiConfiguration{") && currentSsid != null && networks.none { it.ssid == currentSsid }) {
                // 只保留每个配置块的首个 SSID 记录，避免同块重复。
            }
        }
        flush()
        val distinct = networks.distinctBy { network -> network.ssid }
        val filtered = if (ssidFilter != null) {
            distinct.filter { network -> network.ssid == ssidFilter }
        } else {
            distinct
        }
        return filtered.take(limit)
    }
}
