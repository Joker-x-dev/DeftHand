package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 设备能力读取与进程内动作的 Android 实现。
 *
 * 读取统一走系统服务与设置表，系统拒绝访问时返回空值或失败分支，不抛出异常；
 * 应用信息与安装来源按当前 Android 用户查询，位置只读取已有最近位置，不主动唤醒定位。
 * 手电筒状态由进程内的相机回调维护，进程退出前保持注册，避免一次工具调用结束后灯光被系统熄灭。
 *
 * 所有返回值只用于构造工具结果，不写入日志。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
internal class AndroidDeviceFacts(
    private val context: Context = AppRuntimeContext.application,
) : AgentDeviceFacts {

    /** 相机与手电筒状态跟踪。 */
    private val torch = TorchTracker(context)

    /**
     * 读取应用所属用户 ID。
     *
     * @return 用户 ID
     * @author Joker.X
     */
    override fun currentUserId(): Int = Process.myUserHandle().hashCode()

    /**
     * 读取应用包名。
     *
     * @return 包名
     * @author Joker.X
     */
    override fun packageName(): String = context.packageName

    /**
     * 不经特权通道读取设置值。
     *
     * 读取走设置提供者，不需要写权限；键不存在、命名空间为全局但系统限制读取或设置服务
     * 暂不可用时返回 null，由调用方决定是否改走特权通道确认。
     *
     * @param namespace 设置命名空间
     * @param key 设置键
     * @return 设置值，无法读取时为 null
     * @author Joker.X
     */
    override fun readSetting(namespace: AgentSettingNamespace, key: String): String? {
        val resolver = context.contentResolver
        return runCatching {
            when (namespace) {
                AgentSettingNamespace.SYSTEM -> Settings.System.getString(resolver, key)
                AgentSettingNamespace.SECURE -> Settings.Secure.getString(resolver, key)
                AgentSettingNamespace.GLOBAL -> Settings.Global.getString(resolver, key)
            }
        }.getOrNull()
    }

    /**
     * 读取显示相关设置。
     *
     * @return 自动亮度、自动旋转与息屏时间
     * @author Joker.X
     */
    override fun displaySettings(): AgentDisplaySettings {
        val resolver = context.contentResolver
        val autoBrightness = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE) ==
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrNull()
        val autoRotate = runCatching {
            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION) == 1
        }.getOrNull()
        val timeoutMillis = runCatching {
            Settings.System.getLong(resolver, Settings.System.SCREEN_OFF_TIMEOUT)
        }.getOrNull()
        return AgentDisplaySettings(
            autoBrightness = autoBrightness,
            autoRotate = autoRotate,
            screenTimeoutSeconds = timeoutMillis?.takeIf { value -> value > 0L }?.div(1_000L),
        )
    }

    /**
     * 读取声音状态。
     *
     * @return 响铃模式、勿扰状态与各通道音量
     * @author Joker.X
     */
    @Suppress("DEPRECATION")
    override fun soundState(): AgentSoundState {
        val audio = context.getSystemService(AudioManager::class.java)
        val streams = AgentVolumeStream.entries.associateWith { stream ->
            val constant = audioStream(stream)
            AgentStreamVolume(
                level = runCatching { audio?.getStreamVolume(constant) ?: 0 }.getOrDefault(0),
                minLevel = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        audio?.getStreamMinVolume(constant) ?: 0
                    } else {
                        0
                    }
                }.getOrDefault(0),
                maxLevel = runCatching { audio?.getStreamMaxVolume(constant) ?: 0 }.getOrDefault(0),
            )
        }
        val ringerMode = runCatching { audio?.ringerMode }.getOrNull()
        val zenMode = runCatching {
            Settings.Global.getInt(context.contentResolver, ZEN_MODE_KEY)
        }.getOrNull()
        return AgentSoundState(ringerMode = ringerMode, zenMode = zenMode, streams = streams)
    }

    /**
     * 设置音量档位。
     *
     * @param stream 音量通道
     * @param level 目标档位
     * @return 系统接受设置时为 true
     * @author Joker.X
     */
    override fun setStreamVolume(stream: AgentVolumeStream, level: Int): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        return runCatching {
            audio.setStreamVolume(audioStream(stream), level, 0)
            true
        }.getOrDefault(false)
    }

    /**
     * 设置响铃模式。
     *
     * @param ringerMode 系统响铃取值
     * @return 系统接受设置时为 true
     * @author Joker.X
     */
    override fun setRingerMode(ringerMode: Int): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        return runCatching {
            audio.ringerMode = ringerMode
            true
        }.getOrDefault(false)
    }

    /**
     * 读取设备硬件与资源状态。
     *
     * @return 设备状态
     * @author Joker.X
     */
    override fun deviceStatus(): AgentDeviceStatus {
        val battery = context.getSystemService(BatteryManager::class.java)
        val activity = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { info -> activity?.getMemoryInfo(info) }
        val storage = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
        return AgentDeviceStatus(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdk = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH?.takeIf { value -> value.isNotBlank() },
            uptimeMillis = SystemClock.elapsedRealtime(),
            batteryPercent = runCatching {
                battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            }.getOrNull()?.takeIf { value -> value in 0..100 },
            charging = runCatching { battery?.isCharging }.getOrNull(),
            memoryAvailableBytes = memory.availMem,
            memoryTotalBytes = memory.totalMem,
            storageAvailableBytes = storage?.availableBytes ?: 0L,
            storageTotalBytes = storage?.totalBytes ?: 0L,
        )
    }

    /**
     * 读取联网状态。
     *
     * @return 联网状态
     * @author Joker.X
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    override fun networkState(): AgentNetworkState {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = connectivity?.activeNetwork
        val capabilities = network?.let { active -> connectivity.getNetworkCapabilities(active) }
        val transports = buildList {
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("wifi")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("cellular")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("ethernet")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("vpn")
        }
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val wifiEnabled = runCatching { wifi?.isWifiEnabled }.getOrNull()
        val info = runCatching { wifi?.connectionInfo }.getOrNull()
        val ssid = info?.ssid
            ?.trim('"')
            ?.takeUnless { value -> value.isBlank() || value == UNKNOWN_SSID }
        val rssi = info?.rssi?.takeUnless { value -> value == UNKNOWN_RSSI }
        return AgentNetworkState(
            connected = capabilities != null,
            validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            metered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                ?.let { notMetered -> !notMetered },
            transports = transports,
            wifiSsid = ssid,
            wifiRssiDbm = rssi,
            wifiEnabled = wifiEnabled,
        )
    }

    /**
     * 读取指定应用信息。
     *
     * @param packageName 已校验的包名
     * @param permissionOffset 请求权限列表起始索引
     * @param permissionLimit 最多返回的权限数量
     * @return 应用信息
     * @author Joker.X
     */
    override fun inspectApp(
        packageName: String,
        permissionOffset: Int,
        permissionLimit: Int,
    ): AgentAppInspection {
        val manager = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS
        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                manager.getPackageInfo(packageName, flags)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            val seesAllPackages = runCatching {
                context.checkSelfPermission(Manifest.permission.QUERY_ALL_PACKAGES) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            return if (seesAllPackages) {
                AgentAppInspection.NotFound
            } else {
                AgentAppInspection.VisibilityDenied
            }
        } catch (_: SecurityException) {
            return AgentAppInspection.AccessDenied
        }
        val application = info.applicationInfo ?: return AgentAppInspection.AccessDenied
        val requested = info.requestedPermissions.orEmpty()
        val offset = permissionOffset.coerceAtMost(requested.size)
        val end = (offset.toLong() + permissionLimit).coerceAtMost(requested.size.toLong()).toInt()
        val permissions = (offset until end).map { index ->
            val name = requested[index]
            AgentPermission(
                name = name.take(MAX_PERMISSION_NAME),
                nameTruncated = name.length > MAX_PERMISSION_NAME,
                granted = (info.requestedPermissionsFlags?.getOrNull(index) ?: 0) and
                    PackageInfo.REQUESTED_PERMISSION_GRANTED != 0,
            )
        }
        val splits = application.splitSourceDirs.orEmpty()
        return AgentAppInspection.Found(
            packageName = packageName,
            versionName = info.versionName?.take(MAX_VERSION_NAME),
            versionNameTruncated = (info.versionName?.length ?: 0) > MAX_VERSION_NAME,
            versionCode = info.longVersionCode,
            uid = application.uid,
            enabled = application.enabled,
            stopped = application.flags and ApplicationInfo.FLAG_STOPPED != 0,
            systemApp = application.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            sourcePath = application.sourceDir,
            splitSourcePaths = splits.take(MAX_SPLIT_PATHS),
            splitPathsTruncated = splits.size > MAX_SPLIT_PATHS,
            firstInstallTimeMillis = info.firstInstallTime,
            lastUpdateTimeMillis = info.lastUpdateTime,
            installSource = installSource(manager, packageName),
            permissions = permissions,
            permissionTotal = requested.size,
            permissionOffset = permissionOffset,
            hasMore = end < requested.size,
        )
    }

    /**
     * 读取最近一次系统位置。
     *
     * @return 位置样本
     * @author Joker.X
     */
    @SuppressLint("MissingPermission")
    override fun latestLocation(): AgentLocationSample {
        val fineGranted = runCatching {
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val coarseGranted = runCatching {
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!fineGranted && !coarseGranted) {
            return AgentLocationSample.Unavailable(LOCATION_PERMISSION_DENIED)
        }
        val manager = context.getSystemService(LocationManager::class.java)
            ?: return AgentLocationSample.Unavailable(LOCATION_UNAVAILABLE)
        val enabled = runCatching { manager.isLocationEnabled }.getOrDefault(false)
        if (!enabled) return AgentLocationSample.Unavailable(LOCATION_DISABLED)
        val latest = manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { location -> location.time }
            ?: return AgentLocationSample.Unavailable(LOCATION_UNAVAILABLE)
        return AgentLocationSample.Available(
            latitude = latest.latitude,
            longitude = latest.longitude,
            accuracyMeters = latest.accuracy.takeIf { value -> value > 0f },
            ageMillis = (System.currentTimeMillis() - latest.time).coerceAtLeast(0L),
        )
    }

    /**
     * 读取手电筒状态。
     *
     * @return 手电筒状态
     * @author Joker.X
     */
    override suspend fun flashlightState(): AgentFlashlightState {
        if (torch.accessDenied) return AgentFlashlightState.AccessDenied
        val cameraId = torch.cameraId ?: return AgentFlashlightState.Unavailable
        val state = awaitTorchState(cameraId, expected = null)
        return if (state == null) AgentFlashlightState.Busy else AgentFlashlightState.Reported(state)
    }

    /**
     * 设置手电筒。
     *
     * @param enabled 目标状态
     * @return 写入结果
     * @author Joker.X
     */
    override suspend fun setFlashlight(enabled: Boolean): AgentFlashlightWrite {
        val manager = torch.manager ?: return AgentFlashlightWrite.Unavailable
        val cameraId = torch.cameraId ?: return AgentFlashlightWrite.Unavailable
        return try {
            manager.setTorchMode(cameraId, enabled)
            AgentFlashlightWrite.Accepted
        } catch (_: SecurityException) {
            AgentFlashlightWrite.AccessDenied
        } catch (_: CameraAccessException) {
            AgentFlashlightWrite.Busy
        } catch (_: IllegalArgumentException) {
            AgentFlashlightWrite.Unavailable
        }
    }

    /**
     * 派发一次媒体按键。
     *
     * @param action 媒体动作
     * @return 已派发时为 true
     * @author Joker.X
     */
    override fun dispatchMediaKey(action: AgentMediaAction): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        val keyCode = mediaKeyCode(action)
        return runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            true
        }.getOrDefault(false)
    }

    /**
     * 读取锁屏状态。
     *
     * @return 已锁屏时为 true，系统不提供守卫服务时为 null
     * @author Joker.X
     */
    override fun isScreenLocked(): Boolean? = runCatching {
        context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked
    }.getOrNull()

    /**
     * 读取当前音频输出设备名称。
     *
     * 取媒体输出设备列表中的第一个设备，未连接任何输出设备时为 null。
     *
     * @return 设备名称，读取失败时为 null
     * @author Joker.X
     */
    override fun audioOutputName(): String? = runCatching {
        val audio = context.getSystemService(AudioManager::class.java) ?: return@runCatching null
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .maxByOrNull { device -> device.type }
            ?.productName
            ?.toString()
            ?.takeIf { name -> name.isNotBlank() }
    }.getOrNull()

    /**
     * 判断是否连接了外接显示器。
     *
     * 除默认显示外存在任何已启用的显示即为已连接外接屏。
     *
     * @return 已连接时为 true，读取失败时为 null
     * @author Joker.X
     */
    override fun isExternalDisplayConnected(): Boolean? = runCatching {
        val manager = context.getSystemService(android.hardware.display.DisplayManager::class.java)
            ?: return@runCatching null
        manager.displays.any { display -> display.displayId != android.view.Display.DEFAULT_DISPLAY }
    }.getOrNull()

    /**
     * 等待手电筒状态稳定。
     *
     * 相机回调在主线程投递，以短轮询等待状态落地；超时后返回已知状态，
     * 由调用方判定为被占用或无法确认。
     *
     * @param cameraId 相机标识
     * @param expected 期望状态，null 表示只等待首次状态
     * @return 手电筒状态，超时且没有状态时为 null
     * @author Joker.X
     */
    private suspend fun awaitTorchState(cameraId: String, expected: Boolean?): Boolean? =
        withTimeoutOrNull(TORCH_WAIT_MILLIS) {
            var state = torch.state(cameraId)
            while (state == null || (expected != null && state != expected)) {
                delay(TORCH_POLL_MILLIS)
                state = torch.state(cameraId)
            }
            state
        } ?: torch.state(cameraId)

    /**
     * 读取安装来源。
     *
     * @param manager 包管理器
     * @param packageName 包名
     * @return 安装来源
     * @author Joker.X
     */
    private fun installSource(
        manager: PackageManager,
        packageName: String,
    ): AgentInstallSource {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return AgentInstallSource(
                available = false,
                installingPackage = null,
                initiatingPackage = null,
                originatingPackage = null,
                code = INSTALL_SOURCE_UNSUPPORTED,
            )
        }
        return try {
            val source = manager.getInstallSourceInfo(packageName)
            AgentInstallSource(
                available = true,
                installingPackage = source.installingPackageName,
                initiatingPackage = source.initiatingPackageName,
                originatingPackage = source.originatingPackageName,
                code = null,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            unavailableInstallSource(INSTALL_SOURCE_UNAVAILABLE)
        } catch (_: SecurityException) {
            unavailableInstallSource(INSTALL_SOURCE_ACCESS_DENIED)
        }
    }

    /**
     * 构造不可用的安装来源。
     *
     * @param code 原因码
     * @return 安装来源
     * @author Joker.X
     */
    private fun unavailableInstallSource(code: String): AgentInstallSource = AgentInstallSource(
        available = false,
        installingPackage = null,
        initiatingPackage = null,
        originatingPackage = null,
        code = code,
    )

    /**
     * 把音量通道枚举转换为系统通道常量。
     *
     * @param stream 音量通道
     * @return 系统通道常量
     * @author Joker.X
     */
    private fun audioStream(stream: AgentVolumeStream): Int = when (stream) {
        AgentVolumeStream.MEDIA -> AudioManager.STREAM_MUSIC
        AgentVolumeStream.ALARM -> AudioManager.STREAM_ALARM
        AgentVolumeStream.RING -> AudioManager.STREAM_RING
        AgentVolumeStream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        AgentVolumeStream.VOICE_CALL -> AudioManager.STREAM_VOICE_CALL
        AgentVolumeStream.SYSTEM -> AudioManager.STREAM_SYSTEM
    }

    /**
     * 把媒体动作转换为按键码。
     *
     * @param action 媒体动作
     * @return 系统按键码
     * @author Joker.X
     */
    private fun mediaKeyCode(action: AgentMediaAction): Int = when (action) {
        AgentMediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
        AgentMediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
        AgentMediaAction.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        AgentMediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
        AgentMediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        AgentMediaAction.STOP -> KeyEvent.KEYCODE_MEDIA_STOP
    }

    /** 读取约束与状态文本。 */
    private companion object {

        /** 勿扰中断过滤值设置键。 */
        const val ZEN_MODE_KEY = "zen_mode"

        /** 未连接 Wi-Fi 时系统给出的占位名称。 */
        const val UNKNOWN_SSID = "<unknown ssid>"

        /** Wi-Fi 信号强度未知取值。 */
        const val UNKNOWN_RSSI = -127

        /** 手电筒状态等待上限。 */
        const val TORCH_WAIT_MILLIS = 1_500L

        /** 手电筒状态轮询间隔。 */
        const val TORCH_POLL_MILLIS = 50L

        /** 权限名保留长度。 */
        const val MAX_PERMISSION_NAME = 256

        /** 版本名保留长度。 */
        const val MAX_VERSION_NAME = 256

        /** 返回分包路径上限。 */
        const val MAX_SPLIT_PATHS = 32

        /** 定位权限缺失状态。 */
        const val LOCATION_PERMISSION_DENIED = "permission_denied"

        /** 定位开关关闭状态。 */
        const val LOCATION_DISABLED = "location_disabled"

        /** 无可用最近位置状态。 */
        const val LOCATION_UNAVAILABLE = "unavailable"

        /** 安装来源接口不可用。 */
        const val INSTALL_SOURCE_UNSUPPORTED = "INSTALL_SOURCE_UNSUPPORTED"

        /** 安装来源查询失败。 */
        const val INSTALL_SOURCE_UNAVAILABLE = "INSTALL_SOURCE_UNAVAILABLE"

        /** 安装来源查询被拒绝。 */
        const val INSTALL_SOURCE_ACCESS_DENIED = "INSTALL_SOURCE_ACCESS_DENIED"
    }
}

/**
 * 手电筒状态跟踪。
 *
 * 相机回调只在注册后投递，进程内保持一次注册即可持续获取状态；闪光灯被相机占用时
 * 系统回调状态不可用，由读取方判定为被占用。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
private class TorchTracker(context: Context) {

    /** 相机管理器。 */
    val manager: CameraManager? = context.applicationContext.getSystemService(CameraManager::class.java)

    /** 读取闪光灯能力时是否被系统拒绝，必须先于相机选择初始化。 */
    var accessDenied: Boolean = false
        private set

    /** 可用闪光灯的相机标识，没有可用闪光灯时为 null。 */
    val cameraId: String? = resolveCameraId()

    /** 相机标识到点亮状态的映射。 */
    private val states = ConcurrentHashMap<String, Boolean>()

    init {
        cameraId?.let { id -> register(id) }
    }

    /**
     * 读取手电筒状态。
     *
     * @param id 相机标识
     * @return 点亮状态，系统尚未报告时为 null
     * @author Joker.X
     */
    fun state(id: String): Boolean? = states[id]

    /**
     * 选择闪光灯相机。
     *
     * @return 相机标识，设备没有闪光灯或读取被拒绝时为 null
     * @author Joker.X
     */
    private fun resolveCameraId(): String? {
        val cameraManager = manager ?: return null
        return try {
            val cameras = cameraManager.cameraIdList.filter { id ->
                cameraManager.getCameraCharacteristics(id)
                    ?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cameras.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    ?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameras.firstOrNull()
        } catch (_: SecurityException) {
            accessDenied = true
            null
        } catch (_: CameraAccessException) {
            null
        }
    }

    /**
     * 注册手电筒状态回调。
     *
     * @param id 相机标识
     * @author Joker.X
     */
    private fun register(id: String) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                states[cameraId] = enabled
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                states.remove(cameraId)
            }
        }
        runCatching {
            manager?.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        }
    }
}
