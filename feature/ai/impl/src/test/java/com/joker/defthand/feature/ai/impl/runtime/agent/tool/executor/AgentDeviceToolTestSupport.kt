package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 特权命令执行接口假实现。
 *
 * 记录执行器发出的每条命令，并按预设应答返回结果，使命令构造与读回判定可以在无设备、
 * 无特权通道的 JVM 环境中验证。
 *
 * @author Joker.X
 */
internal class FakeAgentPrivilegeCommandRunner : AgentPrivilegeCommandRunner {

    /** 收到的命令序列。 */
    val commands: MutableList<AgentPrivilegeCommand> = mutableListOf()

    /** 命令应答，默认返回成功空输出。 */
    var responses: (AgentPrivilegeCommand) -> AgentPrivilegeResult = { success() }

    override suspend fun run(command: AgentPrivilegeCommand): AgentPrivilegeResult {
        commands += command
        return responses(command)
    }

    /** 已收到命令的描述列表。 */
    fun descriptions(): List<String> = commands.map(AgentPrivilegeCommand::describe)

    /**
     * 按调用顺序返回预设结果。
     *
     * 用于模拟「读取、写入、再读取」这类多次命令的执行序列；结果用尽后重复最后一项。
     *
     * @param results 预设结果序列
     * @author Joker.X
     */
    fun answerInOrder(vararg results: AgentPrivilegeResult) {
        var index = 0
        responses = {
            val result = results.getOrNull(index) ?: results.lastOrNull() ?: success()
            index += 1
            result
        }
    }

    companion object {

        /**
         * 构造成功结果。
         *
         * @param output 标准输出
         * @param exitCode 退出码
         * @param stderr 标准错误
         * @param truncated 输出是否被截断
         * @return 命令结果
         * @author Joker.X
         */
        fun success(
            output: String = "",
            exitCode: Int = 0,
            stderr: String = "",
            truncated: Boolean = false,
        ): AgentPrivilegeResult = AgentPrivilegeResult.Completed(
            AgentPrivilegeOutput(
                exitCode = exitCode,
                stdout = output,
                stderr = stderr,
                truncated = truncated,
            ),
        )

        /** 通道未连接结果。 */
        fun channelUnavailable(): AgentPrivilegeResult =
            AgentPrivilegeResult.Failed(AgentPrivilegeFailure.CHANNEL_UNAVAILABLE)

        /** 权限被拒结果。 */
        fun permissionDenied(): AgentPrivilegeResult =
            AgentPrivilegeResult.Failed(AgentPrivilegeFailure.PERMISSION_DENIED)

        /** 系统不支持结果。 */
        fun unsupported(): AgentPrivilegeResult =
            AgentPrivilegeResult.Failed(AgentPrivilegeFailure.UNSUPPORTED)

        /** 超时结果。 */
        fun timedOut(): AgentPrivilegeResult =
            AgentPrivilegeResult.Failed(AgentPrivilegeFailure.TIMEOUT)
    }
}

/**
 * 设备能力读取接口假实现。
 *
 * 各能力以可变属性表达，测试按需替换；写入类方法记录收到的参数，便于断言执行器
 * 是否真的调用了系统能力。
 *
 * @author Joker.X
 */
internal class FakeAgentDeviceFacts : AgentDeviceFacts {

    /** 应用所属用户。 */
    var userId: Int = 0

    /** 应用包名。 */
    var appPackageName: String = "com.example.agent"

    /** 显示设置。 */
    var displaySettingsValue: AgentDisplaySettings = AgentDisplaySettings(
        autoBrightness = true,
        autoRotate = false,
        screenTimeoutSeconds = 30,
    )

    /** 声音状态。 */
    var soundStateValue: AgentSoundState = AgentSoundState(
        ringerMode = AgentAudioContract.RINGER_MODE_NORMAL,
        zenMode = 0,
        streams = AgentVolumeStream.entries.associateWith { stream ->
            AgentStreamVolume(level = 5, minLevel = 0, maxLevel = 10)
        },
    )

    /** 音量写入结果。 */
    var streamVolumeResult: Boolean = true

    /** 响铃模式写入结果。 */
    var ringerModeResult: Boolean = true

    /** 设备状态。 */
    var deviceStatusValue: AgentDeviceStatus = AgentDeviceStatus(
        manufacturer = "Example",
        model = "Example Phone",
        androidVersion = "16",
        sdk = 36,
        securityPatch = "2026-01-01",
        uptimeMillis = 1_000L,
        batteryPercent = 80,
        charging = true,
        memoryAvailableBytes = 1_000L,
        memoryTotalBytes = 2_000L,
        storageAvailableBytes = 3_000L,
        storageTotalBytes = 4_000L,
    )

    /** 联网状态。 */
    var networkStateValue: AgentNetworkState = AgentNetworkState(
        connected = true,
        validated = true,
        metered = false,
        transports = listOf("wifi"),
        wifiSsid = null,
        wifiRssiDbm = null,
        wifiEnabled = true,
    )

    /** 应用信息。 */
    var appInspection: AgentAppInspection = AgentAppInspection.NotFound

    /** 位置样本。 */
    var locationSample: AgentLocationSample = AgentLocationSample.Unavailable("permission_denied")

    /** 手电筒状态。 */
    var flashlightStateValue: AgentFlashlightState = AgentFlashlightState.Reported(false)

    /** 手电筒写入结果。 */
    var flashlightWriteValue: AgentFlashlightWrite = AgentFlashlightWrite.Accepted

    /** 锁屏状态，null 表示不可读。 */
    var environmentLocked: Boolean? = false

    /** 音频输出设备名称，null 表示不可读。 */
    var environmentAudioOutput: String? = null

    /** 外接显示器连接状态，null 表示不可读。 */
    var environmentExternalDisplay: Boolean? = false

    /** 媒体按键派发结果。 */
    var mediaDispatchResult: Boolean = true

    /** 设置提供者读取值。 */
    val settingValues: MutableMap<Pair<AgentSettingNamespace, String>, String> = mutableMapOf()

    /** 音量写入记录。 */
    val appliedVolumes: MutableList<Pair<AgentVolumeStream, Int>> = mutableListOf()

    /** 响铃模式写入记录。 */
    val appliedRingerModes: MutableList<Int> = mutableListOf()

    /** 媒体按键记录。 */
    val mediaActions: MutableList<AgentMediaAction> = mutableListOf()

    /** 手电筒写入记录。 */
    val flashlightWrites: MutableList<Boolean> = mutableListOf()

    override fun currentUserId(): Int = userId

    override fun packageName(): String = appPackageName

    override fun readSetting(namespace: AgentSettingNamespace, key: String): String? =
        settingValues[namespace to key]

    override fun displaySettings(): AgentDisplaySettings = displaySettingsValue

    override fun soundState(): AgentSoundState = soundStateValue

    override fun setStreamVolume(stream: AgentVolumeStream, level: Int): Boolean {
        appliedVolumes += stream to level
        if (!streamVolumeResult) return false
        val current = soundStateValue.streams[stream] ?: return true
        soundStateValue = soundStateValue.copy(
            streams = soundStateValue.streams + (stream to current.copy(level = level)),
        )
        return true
    }

    override fun setRingerMode(ringerMode: Int): Boolean {
        appliedRingerModes += ringerMode
        if (!ringerModeResult) return false
        soundStateValue = soundStateValue.copy(ringerMode = ringerMode)
        return true
    }

    override fun deviceStatus(): AgentDeviceStatus = deviceStatusValue

    override fun networkState(): AgentNetworkState = networkStateValue

    override fun inspectApp(
        packageName: String,
        permissionOffset: Int,
        permissionLimit: Int,
    ): AgentAppInspection = appInspection

    override fun latestLocation(): AgentLocationSample = locationSample

    override suspend fun flashlightState(): AgentFlashlightState = flashlightStateValue

    override suspend fun setFlashlight(enabled: Boolean): AgentFlashlightWrite {
        flashlightWrites += enabled
        return flashlightWriteValue
    }

    override fun dispatchMediaKey(action: AgentMediaAction): Boolean {
        mediaActions += action
        return mediaDispatchResult
    }

    override fun isScreenLocked(): Boolean? = environmentLocked

    override fun audioOutputName(): String? = environmentAudioOutput

    override fun isExternalDisplayConnected(): Boolean? = environmentExternalDisplay
}

/**
 * 描述一条特权命令，用于断言命令构造。
 *
 * 系统服务命令以 "service <name> <args>" 表达，独立进程命令以 "program <path> <args>" 表达。
 *
 * @return 命令描述
 * @author Joker.X
 */
internal fun AgentPrivilegeCommand.describe(): String = when (this) {
    is AgentPrivilegeCommand.SystemService ->
        "service " + service + " " + arguments.joinToString(" ")

    is AgentPrivilegeCommand.Program ->
        "program " + executable + " " + arguments.joinToString(" ")
}
