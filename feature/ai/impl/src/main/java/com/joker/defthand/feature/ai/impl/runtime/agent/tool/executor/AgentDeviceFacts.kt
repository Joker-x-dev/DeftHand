package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 设备能力读取与进程内动作接口。
 *
 * 生产实现调用 Android 系统服务完成读取与不需要特权通道的写入；单元测试替换为假实现，
 * 使显示设置、声音、设备状态、联网状态、应用信息、位置与手电筒的判定可以脱离真实设备验证。
 *
 * 所有读取方法在系统拒绝访问时返回空值或对应失败分支，不抛出异常；
 * 返回结果不得写入日志。
 *
 * @author Joker.X
 */
internal interface AgentDeviceFacts {

    /** 应用所属 Android 用户 ID。 */
    fun currentUserId(): Int

    /** 应用包名。 */
    fun packageName(): String

    /**
     * 不经特权通道读取设置值。
     *
     * @param namespace 设置命名空间
     * @param key 设置键
     * @return 设置值，键不存在或系统拒绝读取时为 null
     * @author Joker.X
     */
    fun readSetting(namespace: AgentSettingNamespace, key: String): String?

    /**
     * 读取显示相关设置。
     *
     * @return 自动亮度、自动旋转与息屏时间
     * @author Joker.X
     */
    fun displaySettings(): AgentDisplaySettings

    /**
     * 读取声音状态。
     *
     * @return 响铃模式、勿扰状态与各通道音量
     * @author Joker.X
     */
    fun soundState(): AgentSoundState

    /**
     * 设置音量档位。
     *
     * @param stream 音量通道
     * @param level 目标档位
     * @return 系统接受设置时为 true
     * @author Joker.X
     */
    fun setStreamVolume(stream: AgentVolumeStream, level: Int): Boolean

    /**
     * 设置响铃模式。
     *
     * @param ringerMode 系统响铃取值
     * @return 系统接受设置时为 true
     * @author Joker.X
     */
    fun setRingerMode(ringerMode: Int): Boolean

    /**
     * 读取设备硬件与资源状态。
     *
     * @return 设备状态
     * @author Joker.X
     */
    fun deviceStatus(): AgentDeviceStatus

    /**
     * 读取联网状态。
     *
     * @return 联网状态
     * @author Joker.X
     */
    fun networkState(): AgentNetworkState

    /**
     * 读取指定应用信息。
     *
     * @param packageName 已校验的包名
     * @param permissionOffset 请求权限列表起始索引
     * @param permissionLimit 最多返回的权限数量
     * @return 应用信息
     * @author Joker.X
     */
    fun inspectApp(
        packageName: String,
        permissionOffset: Int,
        permissionLimit: Int,
    ): AgentAppInspection

    /**
     * 读取最近一次系统位置。
     *
     * @return 位置样本
     * @author Joker.X
     */
    fun latestLocation(): AgentLocationSample

    /**
     * 读取手电筒状态。
     *
     * @return 手电筒状态
     * @author Joker.X
     */
    suspend fun flashlightState(): AgentFlashlightState

    /**
     * 设置手电筒。
     *
     * @param enabled 目标状态
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun setFlashlight(enabled: Boolean): AgentFlashlightWrite

    /**
     * 派发一次媒体按键。
     *
     * @param action 媒体动作
     * @return 已派发时为 true
     * @author Joker.X
     */
    fun dispatchMediaKey(action: AgentMediaAction): Boolean

    /**
     * 读取锁屏状态。
     *
     * 默认返回 null，表示该实现不提供锁屏探测；生产实现由 Android 键位守卫服务读取。
     *
     * @return 已锁屏时为 true，无法读取时为 null
     * @author Joker.X
     */
    fun isScreenLocked(): Boolean? = null

    /**
     * 读取当前音频输出设备名称。
     *
     * @return 设备名称，无法读取时为 null
     * @author Joker.X
     */
    fun audioOutputName(): String? = null

    /**
     * 判断是否连接了外接显示器。
     *
     * @return 已连接时为 true，无法读取时为 null
     * @author Joker.X
     */
    fun isExternalDisplayConnected(): Boolean? = null
}

/**
 * 显示相关设置。
 *
 * @param autoBrightness 是否启用自动亮度，无法读取时为 null
 * @param autoRotate 是否启用自动旋转，无法读取时为 null
 * @param screenTimeoutSeconds 息屏时间秒数，无法读取时为 null
 * @author Joker.X
 */
internal data class AgentDisplaySettings(
    val autoBrightness: Boolean?,
    val autoRotate: Boolean?,
    val screenTimeoutSeconds: Long?,
)

/**
 * 音量通道状态。
 *
 * @param level 当前档位
 * @param minLevel 最小档位
 * @param maxLevel 最大档位
 * @author Joker.X
 */
internal data class AgentStreamVolume(
    val level: Int,
    val minLevel: Int,
    val maxLevel: Int,
)

/**
 * 声音状态。
 *
 * @param ringerMode 系统响铃取值，无法读取时为 null
 * @param zenMode 勿扰中断过滤值，无法读取时为 null
 * @param streams 各通道音量
 * @author Joker.X
 */
internal data class AgentSoundState(
    val ringerMode: Int?,
    val zenMode: Int?,
    val streams: Map<AgentVolumeStream, AgentStreamVolume>,
)

/**
 * 设备硬件与资源状态。
 *
 * @param manufacturer 厂商
 * @param model 机型
 * @param androidVersion 系统版本
 * @param sdk 系统 API 级别
 * @param securityPatch 安全补丁级别，无法读取时为 null
 * @param uptimeMillis 自开机以来的毫秒数
 * @param batteryPercent 电量百分比，无法读取时为 null
 * @param charging 是否处于充电状态，无法读取时为 null
 * @param memoryAvailableBytes 当前可用内存字节数
 * @param memoryTotalBytes 内存总字节数
 * @param storageAvailableBytes 数据分区可用字节数
 * @param storageTotalBytes 数据分区总字节数
 * @author Joker.X
 */
internal data class AgentDeviceStatus(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val securityPatch: String?,
    val uptimeMillis: Long,
    val batteryPercent: Int?,
    val charging: Boolean?,
    val memoryAvailableBytes: Long,
    val memoryTotalBytes: Long,
    val storageAvailableBytes: Long,
    val storageTotalBytes: Long,
)

/**
 * 联网状态。
 *
 * @param connected 是否存在活动网络
 * @param validated 活动网络是否通过联网验证
 * @param metered 活动网络是否按流量计费，无法判定时为 null
 * @param transports 活动网络的传输类型
 * @param wifiSsid 当前 Wi-Fi 名称，无法读取时为 null
 * @param wifiRssiDbm 当前 Wi-Fi 信号强度，无法读取时为 null
 * @param wifiEnabled Wi-Fi 开关状态，无法读取时为 null
 * @author Joker.X
 */
internal data class AgentNetworkState(
    val connected: Boolean,
    val validated: Boolean,
    val metered: Boolean?,
    val transports: List<String>,
    val wifiSsid: String?,
    val wifiRssiDbm: Int?,
    val wifiEnabled: Boolean?,
)

/**
 * 应用信息查询结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentAppInspection {

    /**
     * 查询到应用。
     *
     * @param packageName 包名
     * @param versionName 版本名
     * @param versionNameTruncated 版本名是否被截断
     * @param versionCode 版本号
     * @param uid 应用 UID
     * @param enabled 是否启用
     * @param stopped 是否处于停止状态
     * @param systemApp 是否为系统应用
     * @param sourcePath 主安装包路径
     * @param splitSourcePaths 分包路径
     * @param splitPathsTruncated 分包路径是否被截断
     * @param firstInstallTimeMillis 首次安装时刻
     * @param lastUpdateTimeMillis 最后更新时刻
     * @param installSource 安装来源
     * @param permissions 请求权限分页
     * @param permissionTotal 请求权限总数
     * @param permissionOffset 本次分页起点
     * @param hasMore 是否还有后续权限
     * @author Joker.X
     */
    data class Found(
        val packageName: String,
        val versionName: String?,
        val versionNameTruncated: Boolean,
        val versionCode: Long,
        val uid: Int,
        val enabled: Boolean,
        val stopped: Boolean,
        val systemApp: Boolean,
        val sourcePath: String?,
        val splitSourcePaths: List<String>,
        val splitPathsTruncated: Boolean,
        val firstInstallTimeMillis: Long,
        val lastUpdateTimeMillis: Long,
        val installSource: AgentInstallSource,
        val permissions: List<AgentPermission>,
        val permissionTotal: Int,
        val permissionOffset: Int,
        val hasMore: Boolean,
    ) : AgentAppInspection

    /** 当前用户未安装该应用。 */
    data object NotFound : AgentAppInspection

    /** 包可见性限制阻止了查询。 */
    data object VisibilityDenied : AgentAppInspection

    /** 系统拒绝读取应用信息。 */
    data object AccessDenied : AgentAppInspection
}

/**
 * 应用安装来源。
 *
 * @param available 是否取得安装来源信息
 * @param installingPackage 实际安装者包名
 * @param initiatingPackage 发起安装的应用包名
 * @param originatingPackage 来源应用包名
 * @param code 不可用时给出的原因码
 * @author Joker.X
 */
internal data class AgentInstallSource(
    val available: Boolean,
    val installingPackage: String?,
    val initiatingPackage: String?,
    val originatingPackage: String?,
    val code: String?,
)

/**
 * 应用请求权限。
 *
 * @param name 权限名，超长时截断
 * @param nameTruncated 权限名是否被截断
 * @param granted 是否已授予
 * @author Joker.X
 */
internal data class AgentPermission(
    val name: String,
    val nameTruncated: Boolean,
    val granted: Boolean,
)

/**
 * 最近位置查询结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentLocationSample {

    /**
     * 取得最近位置。
     *
     * @param latitude 纬度
     * @param longitude 经度
     * @param accuracyMeters 精度米数
     * @param ageMillis 定位结果距今的毫秒数
     * @author Joker.X
     */
    data class Available(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float?,
        val ageMillis: Long,
    ) : AgentLocationSample

    /**
     * 位置不可用。
     *
     * @param status 原因，取值 permission_denied、location_disabled 或 unavailable
     * @author Joker.X
     */
    data class Unavailable(val status: String) : AgentLocationSample
}

/**
 * 手电筒写入结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentFlashlightWrite {

    /** 系统已接受写入请求。 */
    data object Accepted : AgentFlashlightWrite

    /** 系统拒绝手电筒控制。 */
    data object AccessDenied : AgentFlashlightWrite

    /** 闪光灯被相机占用或暂不可操作。 */
    data object Busy : AgentFlashlightWrite

    /** 设备没有可用的闪光灯。 */
    data object Unavailable : AgentFlashlightWrite
}

/**
 * 手电筒状态。
 *
 * @author Joker.X
 */
internal sealed interface AgentFlashlightState {

    /**
     * 系统报告的手电筒状态。
     *
     * @param enabled 是否点亮
     * @author Joker.X
     */
    data class Reported(val enabled: Boolean) : AgentFlashlightState

    /** 闪光灯被相机占用或状态暂不可读。 */
    data object Busy : AgentFlashlightState

    /** 系统拒绝读取或控制手电筒。 */
    data object AccessDenied : AgentFlashlightState

    /** 设备没有可用的闪光灯。 */
    data object Unavailable : AgentFlashlightState
}
