package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 设备类工具的参数枚举。
 *
 * 取值与工具目录 Schema 的枚举完全一致：Schema 未声明的取值在参数解码阶段即被拒绝，
 * 执行器只处理已列举的稳定取值，从而避免任意字符串进入命令构造。
 *
 * @author Joker.X
 */

/**
 * Android Settings 命名空间。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentSettingNamespace {

    /** 系统设置表，作用于应用所属用户。 */
    @SerialName("system")
    SYSTEM,

    /** 安全设置表，作用于应用所属用户。 */
    @SerialName("secure")
    SECURE,

    /** 全局设置表，作用于整台设备。 */
    @SerialName("global")
    GLOBAL,
    ;

    /** 命令与查询使用的命名空间文本。 */
    val namespace: String
        get() = when (this) {
            SYSTEM -> "system"
            SECURE -> "secure"
            GLOBAL -> "global"
        }

    /** 设置作用域，全局设置表作用于设备，其余作用于用户。 */
    val scope: String
        get() = if (this == GLOBAL) "device" else "app_user"
}

/**
 * 可直接读写的系统开关。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentDeviceToggle {

    /** Wi-Fi。 */
    @SerialName("wifi")
    WIFI,

    /** 蓝牙。 */
    @SerialName("bluetooth")
    BLUETOOTH,

    /** 移动数据。 */
    @SerialName("mobile_data")
    MOBILE_DATA,

    /** 飞行模式。 */
    @SerialName("airplane_mode")
    AIRPLANE_MODE,

    /** 定位总开关。 */
    @SerialName("location")
    LOCATION,

    /** NFC。 */
    @SerialName("nfc")
    NFC,

    /** 省电模式。 */
    @SerialName("battery_saver")
    BATTERY_SAVER,

    /** 自动旋转。 */
    @SerialName("auto_rotate")
    AUTO_ROTATE,

    /** 自动亮度。 */
    @SerialName("auto_brightness")
    AUTO_BRIGHTNESS,

    /** 深色模式。 */
    @SerialName("dark_mode")
    DARK_MODE,

    /** 护眼模式。 */
    @SerialName("night_light")
    NIGHT_LIGHT,
    ;

    /** 结果中回填的开关名。 */
    val target: String
        get() = name.lowercase()
}

/**
 * 勿扰模式。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentDoNotDisturbMode {

    /** 关闭勿扰。 */
    @SerialName("off")
    OFF,

    /** 仅允许优先事项。 */
    @SerialName("priority")
    PRIORITY,

    /** 仅允许闹钟。 */
    @SerialName("alarms")
    ALARMS,

    /** 完全静音。 */
    @SerialName("silent")
    SILENT,
    ;

    /** 结果中回填的模式名。 */
    val mode: String
        get() = name.lowercase()
}

/**
 * 响铃模式。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentSoundMode {

    /** 正常响铃。 */
    @SerialName("normal")
    NORMAL,

    /** 静音。 */
    @SerialName("silent")
    SILENT,

    /** 振动。 */
    @SerialName("vibrate")
    VIBRATE,
    ;

    /** 结果中回填的模式名。 */
    val mode: String
        get() = name.lowercase()
}

/**
 * 音量通道。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentVolumeStream {

    /** 媒体。 */
    @SerialName("media")
    MEDIA,

    /** 闹钟。 */
    @SerialName("alarm")
    ALARM,

    /** 铃声。 */
    @SerialName("ring")
    RING,

    /** 通知。 */
    @SerialName("notification")
    NOTIFICATION,

    /** 通话。 */
    @SerialName("voice_call")
    VOICE_CALL,

    /** 系统提示音。 */
    @SerialName("system")
    SYSTEM,
    ;

    /** 结果中回填的通道名。 */
    val stream: String
        get() = name.lowercase()
}

/**
 * 媒体动作。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentMediaAction {

    /** 播放。 */
    @SerialName("play")
    PLAY,

    /** 暂停。 */
    @SerialName("pause")
    PAUSE,

    /** 播放与暂停切换。 */
    @SerialName("play_pause")
    PLAY_PAUSE,

    /** 下一首。 */
    @SerialName("next")
    NEXT,

    /** 上一首。 */
    @SerialName("previous")
    PREVIOUS,

    /** 停止。 */
    @SerialName("stop")
    STOP,
    ;

    /** 结果中回填的动作名。 */
    val action: String
        get() = name.lowercase()

    /** 媒体会话命令使用的动作文本。 */
    val dispatchName: String
        get() = when (this) {
            PLAY -> "play"
            PAUSE -> "pause"
            PLAY_PAUSE -> "play-pause"
            NEXT -> "next"
            PREVIOUS -> "previous"
            STOP -> "stop"
        }
}

/**
 * 应用状态控制动作。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentAppStateAction {

    /** 强制停止。 */
    @SerialName("force_stop")
    FORCE_STOP,

    /** 冻结应用。 */
    @SerialName("freeze")
    FREEZE,

    /** 解冻应用。 */
    @SerialName("unfreeze")
    UNFREEZE,
    ;

    /** 结果中回填的动作名。 */
    val action: String
        get() = name.lowercase()
}
