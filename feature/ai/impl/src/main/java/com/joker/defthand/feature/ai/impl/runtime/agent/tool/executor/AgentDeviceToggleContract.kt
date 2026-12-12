package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 系统开关的读写命令对。
 *
 * @param write 写入目标状态的命令
 * @param read 读取当前状态的命令，用于写入前后读回
 * @author Joker.X
 */
internal data class AgentDeviceToggleCommands(
    val write: AgentPrivilegeCommand,
    val read: AgentPrivilegeCommand,
)

/**
 * 系统开关命令构造与状态解析。
 *
 * 每个开关只对应一条固定命令：命令名与参数位置在代码中写死，模型输入只影响枚举分支与
 * 布尔取值，不参与命令文本拼接。读取命令与写入命令成对定义，保证写后读回与原状态口径一致。
 *
 * NFC 不提供命令：系统没有稳定的 NFC 开关 shell 接口，读取依赖 NFC 权限，命令式切换在部分
 * 系统上会导致 NFC 服务重启；该开关返回设备不支持，由用户手动切换。
 *
 * @author Joker.X
 */
internal object AgentDeviceToggleContract {

    /** 系统设置服务名。 */
    private const val SETTINGS_SERVICE = "settings"

    /** 系统转储可执行文件。 */
    private const val DUMPSYS = "/system/bin/dumpsys"

    /** 系统控制可执行文件。 */
    private const val SVC = "/system/bin/svc"

    /** 蓝牙状态输出上限。 */
    private const val BLUETOOTH_DUMP_BYTES = 64 * 1024

    /**
     * 构造开关的读写命令。
     *
     * @param toggle 系统开关
     * @param enabled 目标状态
     * @param userId 应用所属用户
     * @return 读写命令对，开关无命令接口时为 null
     * @author Joker.X
     */
    fun commandsFor(
        toggle: AgentDeviceToggle,
        enabled: Boolean,
        userId: Int,
    ): AgentDeviceToggleCommands? {
        val write = writeCommand(toggle, enabled, userId) ?: return null
        val read = readCommand(toggle, userId) ?: return null
        return AgentDeviceToggleCommands(write = write, read = read)
    }

    /**
     * 构造开关的读取命令。
     *
     * @param toggle 系统开关
     * @param userId 应用所属用户
     * @return 读取命令，开关无读取接口时为 null
     * @author Joker.X
     */
    fun readCommand(toggle: AgentDeviceToggle, userId: Int): AgentPrivilegeCommand? =
        when (toggle) {
            AgentDeviceToggle.WIFI -> AgentPrivilegeCommand.service("wifi", "status")
            AgentDeviceToggle.BLUETOOTH -> AgentPrivilegeCommand.program(
                DUMPSYS,
                listOf("bluetooth_manager"),
                BLUETOOTH_DUMP_BYTES,
            )

            AgentDeviceToggle.MOBILE_DATA ->
                settingsGet(userId, AgentSettingNamespace.GLOBAL, "mobile_data")

            AgentDeviceToggle.AIRPLANE_MODE ->
                settingsGet(userId, AgentSettingNamespace.GLOBAL, "airplane_mode_on")

            AgentDeviceToggle.LOCATION ->
                AgentPrivilegeCommand.service("location", "is-location-enabled", "--user", userId.toString())

            AgentDeviceToggle.BATTERY_SAVER ->
                settingsGet(userId, AgentSettingNamespace.GLOBAL, "low_power")

            AgentDeviceToggle.AUTO_ROTATE ->
                settingsGet(userId, AgentSettingNamespace.SYSTEM, "accelerometer_rotation")

            AgentDeviceToggle.AUTO_BRIGHTNESS ->
                settingsGet(userId, AgentSettingNamespace.SYSTEM, "screen_brightness_mode")

            AgentDeviceToggle.DARK_MODE -> AgentPrivilegeCommand.service("uimode", "night")

            AgentDeviceToggle.NIGHT_LIGHT ->
                settingsGet(userId, AgentSettingNamespace.SECURE, "night_display_activated")

            AgentDeviceToggle.NFC -> null
        }

    /**
     * 构造开关的写入命令。
     *
     * @param toggle 系统开关
     * @param enabled 目标状态
     * @param userId 应用所属用户
     * @return 写入命令，开关无命令接口时为 null
     * @author Joker.X
     */
    fun writeCommand(
        toggle: AgentDeviceToggle,
        enabled: Boolean,
        userId: Int,
    ): AgentPrivilegeCommand? = when (toggle) {
        AgentDeviceToggle.WIFI -> AgentPrivilegeCommand.service(
            "wifi",
            "set-wifi-enabled",
            if (enabled) "enabled" else "disabled",
        )

        AgentDeviceToggle.BLUETOOTH -> AgentPrivilegeCommand.service(
            "bluetooth_manager",
            if (enabled) "enable" else "disable",
        )

        AgentDeviceToggle.MOBILE_DATA -> AgentPrivilegeCommand.program(
            SVC,
            listOf("data", if (enabled) "enable" else "disable"),
        )

        AgentDeviceToggle.AIRPLANE_MODE -> AgentPrivilegeCommand.service(
            "connectivity",
            "airplane-mode",
            if (enabled) "enable" else "disable",
        )

        AgentDeviceToggle.LOCATION -> AgentPrivilegeCommand.service(
            "location",
            "set-location-enabled",
            enabled.toString(),
            "--user",
            userId.toString(),
        )

        AgentDeviceToggle.BATTERY_SAVER -> AgentPrivilegeCommand.service(
            "power",
            "set-mode",
            if (enabled) "1" else "0",
        )

        AgentDeviceToggle.AUTO_ROTATE -> settingsPut(
            userId,
            AgentSettingNamespace.SYSTEM,
            "accelerometer_rotation",
            if (enabled) "1" else "0",
        )

        AgentDeviceToggle.AUTO_BRIGHTNESS -> settingsPut(
            userId,
            AgentSettingNamespace.SYSTEM,
            "screen_brightness_mode",
            if (enabled) "1" else "0",
        )

        AgentDeviceToggle.DARK_MODE -> AgentPrivilegeCommand.service(
            "uimode",
            "night",
            if (enabled) "yes" else "no",
        )

        AgentDeviceToggle.NIGHT_LIGHT -> settingsPut(
            userId,
            AgentSettingNamespace.SECURE,
            "night_display_activated",
            if (enabled) "1" else "0",
        )

        AgentDeviceToggle.NFC -> null
    }

    /**
     * 解析开关状态输出。
     *
     * @param toggle 系统开关
     * @param output 读取命令输出
     * @return 开关状态，无法判定时为 null
     * @author Joker.X
     */
    fun parseState(toggle: AgentDeviceToggle, output: AgentPrivilegeOutput): Boolean? {
        if (output.truncated) return null
        val text = output.trimmedStdout
        return when (toggle) {
            AgentDeviceToggle.WIFI ->
                WIFI_STATE.find(text)?.groupValues?.get(1)?.equals("enabled", ignoreCase = true)

            AgentDeviceToggle.BLUETOOTH -> when (
                BLUETOOTH_STATE.find(text)?.groupValues?.get(1)?.uppercase()
            ) {
                "ON" -> true
                "OFF" -> false
                else -> null
            }

            AgentDeviceToggle.DARK_MODE -> when (
                NIGHT_MODE.find(text)?.groupValues?.get(1)?.lowercase()
            ) {
                "yes" -> true
                "no" -> false
                else -> null
            }

            else -> parseSwitchText(text)
        }
    }

    /**
     * 构造设置读取命令。
     *
     * @param userId 目标用户
     * @param namespace 设置命名空间
     * @param key 设置键
     * @return 系统服务命令
     * @author Joker.X
     */
    private fun settingsGet(
        userId: Int,
        namespace: AgentSettingNamespace,
        key: String,
    ): AgentPrivilegeCommand.SystemService =
        AgentSettingContract.readCommand(namespace, key, userId)

    /**
     * 构造设置写入命令。
     *
     * @param userId 目标用户
     * @param namespace 设置命名空间
     * @param key 设置键
     * @param value 目标值
     * @return 系统服务命令
     * @author Joker.X
     */
    private fun settingsPut(
        userId: Int,
        namespace: AgentSettingNamespace,
        key: String,
        value: String,
    ): AgentPrivilegeCommand.SystemService =
        AgentSettingContract.writeCommand(namespace, key, value, userId)

    /**
     * 解析 0/1 与布尔文本。
     *
     * @param text 输出文本
     * @return 解析结果，无法判定时为 null
     * @author Joker.X
     */
    private fun parseSwitchText(text: String): Boolean? = when (text) {
        "1", "true", "on", "yes" -> true
        "0", "false", "off", "no" -> false
        else -> null
    }

    /** Wi-Fi 状态行。 */
    private val WIFI_STATE = Regex("(?i)wifi is (enabled|disabled)")

    /** 蓝牙状态行。 */
    private val BLUETOOTH_STATE = Regex("(?m)^\\s*State:\\s*(ON|OFF|TURNING_ON|TURNING_OFF)\\s*$")

    /** 深色模式状态行。 */
    private val NIGHT_MODE = Regex("(?i)night mode:\\s*(yes|no)")
}
