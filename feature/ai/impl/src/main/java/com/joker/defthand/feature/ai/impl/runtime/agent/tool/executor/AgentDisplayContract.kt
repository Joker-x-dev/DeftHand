package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 显示与勿扰命令构造。
 *
 * 亮度经显示服务的百分比接口读写；息屏时间与勿扰状态写入设置表后按同一口径读回。
 * 亮度读回允许 1 个百分点的误差，因为系统亮度曲线会把设置值映射到离散的背光档位。
 *
 * @author Joker.X
 */
internal object AgentDisplayContract {

    /** 显示服务名。 */
    private const val DISPLAY_SERVICE = "display"

    /** 通知服务名。 */
    private const val NOTIFICATION_SERVICE = "notification"

    /** 亮度读回允许的误差百分比。 */
    const val BRIGHTNESS_TOLERANCE = 1.0

    /** 息屏时间设置键。 */
    private const val SCREEN_TIMEOUT_KEY = "screen_off_timeout"

    /** 勿扰模式设置键。 */
    private const val ZEN_MODE_KEY = "zen_mode"

    /**
     * 构造亮度读取命令。
     *
     * @return 系统服务命令
     * @author Joker.X
     */
    fun brightnessReadCommand(): AgentPrivilegeCommand.SystemService =
        AgentPrivilegeCommand.service(DISPLAY_SERVICE, "get-brightness", "--unit", "percentage")

    /**
     * 构造亮度写入命令。
     *
     * @param percent 目标亮度百分比
     * @return 系统服务命令
     * @author Joker.X
     */
    fun brightnessWriteCommand(percent: Int): AgentPrivilegeCommand.SystemService =
        AgentPrivilegeCommand.service(
            DISPLAY_SERVICE,
            "set-brightness",
            percent.toString(),
            "--unit",
            "percentage",
        )

    /**
     * 解析亮度百分比输出。
     *
     * @param output 命令输出
     * @return 亮度百分比，输出被截断或无法解析时为 null
     * @author Joker.X
     */
    fun parseBrightnessPercent(output: AgentPrivilegeOutput): Double? {
        if (output.truncated) return null
        return output.trimmedStdout.toDoubleOrNull()?.takeIf { value ->
            value.isFinite() && value >= 0.0 && value <= 100.0
        }
    }

    /**
     * 构造息屏时间读取命令。
     *
     * @param userId 应用所属用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun screenTimeoutReadCommand(userId: Int): AgentPrivilegeCommand.SystemService =
        AgentSettingContract.readCommand(AgentSettingNamespace.SYSTEM, SCREEN_TIMEOUT_KEY, userId)

    /**
     * 构造息屏时间写入命令。
     *
     * @param seconds 目标秒数，写入时换算为设置表使用的毫秒
     * @param userId 应用所属用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun screenTimeoutWriteCommand(
        seconds: Int,
        userId: Int,
    ): AgentPrivilegeCommand.SystemService = AgentSettingContract.writeCommand(
        AgentSettingNamespace.SYSTEM,
        SCREEN_TIMEOUT_KEY,
        (seconds.toLong() * 1_000L).toString(),
        userId,
    )

    /**
     * 解析息屏时间输出。
     *
     * @param output 命令输出
     * @return 毫秒值，无法解析时为 null
     * @author Joker.X
     */
    fun parseScreenTimeoutMillis(output: AgentPrivilegeOutput): Long? {
        if (output.truncated) return null
        return output.trimmedStdout.toLongOrNull()?.takeIf { value -> value > 0L }
    }

    /**
     * 构造勿扰状态读取命令。
     *
     * @param userId 应用所属用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun doNotDisturbReadCommand(userId: Int): AgentPrivilegeCommand.SystemService =
        AgentSettingContract.readCommand(AgentSettingNamespace.GLOBAL, ZEN_MODE_KEY, userId)

    /**
     * 构造勿扰模式写入命令。
     *
     * @param mode 目标勿扰模式
     * @return 系统服务命令
     * @author Joker.X
     */
    fun doNotDisturbWriteCommand(
        mode: AgentDoNotDisturbMode,
    ): AgentPrivilegeCommand.SystemService = AgentPrivilegeCommand.service(
        NOTIFICATION_SERVICE,
        "set_dnd",
        mode.command,
    )

    /**
     * 解析勿扰模式对应的中断过滤值。
     *
     * 取值与系统设置的 zen_mode 一致：0 关闭、1 仅优先、2 完全静音、3 仅闹钟。
     *
     * @param mode 勿扰模式
     * @return 中断过滤值
     * @author Joker.X
     */
    fun zenModeOf(mode: AgentDoNotDisturbMode): Int = when (mode) {
        AgentDoNotDisturbMode.OFF -> 0
        AgentDoNotDisturbMode.PRIORITY -> 1
        AgentDoNotDisturbMode.SILENT -> 2
        AgentDoNotDisturbMode.ALARMS -> 3
    }

    /**
     * 解析勿扰状态输出。
     *
     * @param output 命令输出
     * @return 中断过滤值，无法解析时为 null
     * @author Joker.X
     */
    fun parseZenMode(output: AgentPrivilegeOutput): Int? {
        if (output.truncated) return null
        return output.trimmedStdout.toIntOrNull()?.takeIf { value -> value in 0..4 }
    }

    /**
     * 勿扰模式对应的服务命令参数。
     *
     * @author Joker.X
     */
    private val AgentDoNotDisturbMode.command: String
        get() = when (this) {
            AgentDoNotDisturbMode.OFF -> "all"
            AgentDoNotDisturbMode.PRIORITY -> "priority"
            AgentDoNotDisturbMode.SILENT -> "none"
            AgentDoNotDisturbMode.ALARMS -> "alarms"
        }
}
