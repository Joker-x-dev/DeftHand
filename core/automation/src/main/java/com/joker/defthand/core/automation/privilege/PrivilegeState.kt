package com.joker.defthand.core.automation.privilege

import androidx.compose.runtime.Immutable
import android.os.Build
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.automation.privilege.UiAutomationPresence
import com.joker.defthand.core.automation.privilege.PrivilegeConnection
import com.joker.defthand.core.automation.privilege.PrivilegeOwnerLifecycle
import com.joker.defthand.core.automation.privilege.RootSupport
import com.joker.defthand.core.automation.privilege.toPrivilegeSource
import com.joker.defthand.core.automation.privilege.shizuku.PrivilegeShizukuExternalStarter
import com.joker.defthand.core.automation.privilege.shizuku.ShizukuSnapshot
import com.joker.defthand.core.automation.privilege.shizuku.ShizukuSupport
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.automation.privilege.PrivilegeStoreRepository
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import priv.kit.core.Privilege
import priv.kit.core.adb.PrivilegeAdbConnectionOptions
import priv.kit.core.adb.PrivilegeAdbManager

/**
 * 执行通道状态快照。
 *
 * 汇总无障碍、Shizuku 与 Root 三条通道的授权结果，供规则、录制与后续 AI、连点器模块共用；
 * 页面只读取本状态，不再各自探测 Shizuku 或特权服务。
 *
 * @param privilegeConnected 特权服务是否已连接
 * @param privilegeSource 特权服务来源身份
 * @param automationRunning 自动化通道实例是否已绑定
 * @param starting 是否正在拉起特权服务
 * @param shizuku Shizuku 安装、运行与授权状态
 * @param a11yRunning 无障碍服务实例是否已连接
 * @param a11yEnabled 无障碍服务是否已在系统中登记
 * @param rootAvailable 设备是否存在可用的 Root
 * @param rootProbing 是否正在探测 Root
 * @param writeSecureSettingsGranted 是否已获得「写入安全设置」权限
 * @author Joker.X
 */
@Immutable
data class PrivilegeUiState(
    val privilegeConnected: Boolean = false,
    val privilegeSource: PrivilegeSource = PrivilegeSource.NONE,
    val automationRunning: Boolean = false,
    val starting: Boolean = false,
    val shizuku: ShizukuSnapshot = ShizukuSnapshot(),
    val a11yRunning: Boolean = false,
    val a11yEnabled: Boolean = false,
    val rootAvailable: Boolean = false,
    val rootProbing: Boolean = true,
    val writeSecureSettingsGranted: Boolean = false,
)

/**
 * 全局执行通道状态。
 *
 * 应用启动时由 [com.joker.defthand.Application] 调用一次 [initialize]，此后状态由
 * 特权服务连接、Shizuku Binder、无障碍服务与自动化通道共同驱动，任意模块只收集 [uiState]。
 *
 * @author Joker.X
 */
object PrivilegeState {

    /** Root 启动等待时长。 */
    private const val ROOT_TIMEOUT_MILLIS = 10_000L

    /** 应用启动后等待被动重连的时长，超过后主动重连。 */
    private const val AUTO_RECONNECT_DELAY_MILLIS = 1_500L

    private val _uiState = MutableStateFlow(PrivilegeUiState())

    /** 全局执行通道状态，只读。 */
    val uiState: StateFlow<PrivilegeUiState> = _uiState

    private val _backgroundResident = MutableStateFlow(false)

    /** 是否允许应用被系统结束后在后台自动恢复。 */
    val backgroundResident: StateFlow<Boolean> = _backgroundResident

    /** 特权服务启动中状态源。 */
    private val starting = MutableStateFlow(false)

    /** 高级权限偏好仓库，由 Application 启动时绑定。 */
    private lateinit var privilegeStoreRepository: PrivilegeStoreRepository

    @Volatile
    private var initialized = false

    /**
     * 绑定高级权限偏好仓库。
     *
     * 状态对象是进程级单例，无法通过 Hilt 注入，因此由应用入口统一绑定，
     * 持久化读写经 [PrivilegeStoreRepository] 完成。
     *
     * @param repository 高级权限偏好仓库
     * @author Joker.X
     */
    fun bind(repository: PrivilegeStoreRepository) {
        privilegeStoreRepository = repository
        _backgroundResident.value = repository.backgroundResident
    }

    /** 是否允许应用重启后自动重连高级权限。 */
    val autoReconnect: Boolean
        get() = privilegeStoreRepository.autoReconnect

    /**
     * 更新后台常驻开关。
     *
     * 变更立即持久化并应用到特权服务：关闭后服务随应用进程退出，不再主动拉起应用。
     *
     * @param enabled 是否启用后台常驻
     * @author Joker.X
     */
    fun setBackgroundResident(enabled: Boolean) {
        if (enabled == _backgroundResident.value) return
        privilegeStoreRepository.setBackgroundResident(enabled)
        _backgroundResident.value = enabled
        PrivilegeOwnerLifecycle.configure(enabled)
    }

    /**
     * 初始化全局通道状态。
     *
     * 注册 Shizuku 与无障碍监听并启动 Root 探测，重复调用无副作用。
     *
     * @author Joker.X
     */
    fun initialize() {
        if (initialized) return
        initialized = true
        ShizukuSupport.startObserving()
        observeChannelSources()
        observeAccessibilityEnabled()
        refreshAccessibilityPermission()
        refreshRoot()
        restoreAutoConnect()
    }

    /**
     * 恢复上次使用过的高级权限。
     *
     * 用户连接过高级权限后，应用重启时会通知特权层允许被动重连，并在短暂等待后
     * 仍未连接时按来源主动重连，避免每次启动都要手动重新开启。
     *
     * @author Joker.X
     */
    private fun restoreAutoConnect() {
        if (!privilegeStoreRepository.autoReconnect) return
        PrivilegeOwnerLifecycle.prepareAppRestart()
        val source = privilegeStoreRepository.lastSource
        if (source == PrivilegeSource.NONE) return
        appScope.launch {
            delay(AUTO_RECONNECT_DELAY_MILLIS)
            if (_uiState.value.privilegeConnected) return@launch
            when (source) {
                PrivilegeSource.SHELL -> {
                    // 仅当 Shizuku 就绪时主动重连；ADB 无线调试依赖 mDNS 发现，
                    // 主动重连会在 Android 16+ 弹出系统本地网络授权弹层，
                    // 因此改为依赖特权服务的被动重连（已由 prepareAppRestart 通知）。
                    if (ShizukuSupport.snapshot().ready) startByShizuku()
                }

                PrivilegeSource.ROOT -> {
                    // Root 探测是异步的，等待探测结束后再按结果重连，避免误判。
                    val available = _uiState.filter { !it.rootProbing }.first().rootAvailable
                    if (available) startByRoot()
                }

                else -> Unit
            }
        }
    }

    /**
     * 重新读取 Shizuku 状态。
     *
     * @author Joker.X
     */
    fun refreshShizuku() {
        ShizukuSupport.refresh()
    }

    /**
     * 刷新「写入安全设置」权限状态。
     *
     * @author Joker.X
     */
    fun refreshAccessibilityPermission() {
        _uiState.update {
            it.copy(writeSecureSettingsGranted = A11yServiceController.isWriteSecureSettingsGranted())
        }
    }

    /**
     * 探测设备 Root 可用性。
     *
     * 探测在 IO 线程执行，无 Root 设备会在超时后返回不可用。
     *
     * @author Joker.X
     */
    fun refreshRoot() {
        if (_uiState.value.rootProbing && _uiState.value.rootAvailable) return
        appScope.launch {
            _uiState.update { it.copy(rootProbing = true) }
            val available = RootSupport.isAvailable()
            _uiState.update { it.copy(rootAvailable = available, rootProbing = false) }
        }
    }

    /**
     * 申请 Shizuku 授权。
     *
     * @return 是否获得授权
     * @author Joker.X
     */
    suspend fun requestShizukuPermission(): Boolean = suspendCancellableCoroutine { continuation ->
        ShizukuSupport.requestPermission { granted ->
            if (continuation.isActive) continuation.resume(granted)
        }
    }

    /**
     * 通过 Shizuku 拉起特权服务。
     *
     * @return 启动结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun startByShizuku(): Result<Unit> = runStart {
        val commandLine = withContext(Dispatchers.IO) { Privilege.nativeStarterCommand }
        withContext(Dispatchers.IO) {
            PrivilegeShizukuExternalStarter(AppRuntimeContext.application).use { starter ->
                starter.start(commandLine)
            }
        }
    }

    /**
     * 通过 Root 拉起特权服务。
     *
     * @return 启动结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun startByRoot(): Result<Unit> = runStart {
        withContext(Dispatchers.IO) { Privilege.startRoot(ROOT_TIMEOUT_MILLIS) }
    }

    /**
     * 使用系统配对码完成无线调试配对。
     *
     * @param pairingCode 系统「使用配对码配对设备」显示的 6 位配对码
     * @param pairingPort 配对端口，指定后跳过 mDNS 发现（部分系统 NSD 被本地网络权限限制时使用）
     * @return 配对结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun pairAdb(pairingCode: String, pairingPort: Int? = null): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(IllegalStateException("无线调试需要 Android 11 及以上"))
        }
        return runCatching {
            withContext(Dispatchers.IO) { createAdbManager().pair(pairingCode, port = pairingPort) }
            Unit
        }.onFailure { AppLogger.d("无线调试配对失败", it) }
    }

    /**
     * 通过无线调试在应用内拉起特权服务。
     *
     * 无需安装第三方应用，直接复用本应用内置的特权 starter 经无线调试启动。
     *
     * @param connectPort 连接端口，指定后跳过 mDNS 发现
     * @return 启动结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun startByAdb(connectPort: Int? = null): Result<Unit> = runStart {
        withContext(Dispatchers.IO) {
            Privilege.startAdb(
                options = PrivilegeAdbConnectionOptions(
                    port = connectPort,
                    disableWirelessDebuggingAfterUse = false,
                ),
            )
        }
    }

    /**
     * 创建 ADB 无线调试管理器。
     *
     * @return 无线调试管理器
     * @author Joker.X
     */
    private fun createAdbManager(): PrivilegeAdbManager = Privilege.createAdbManager()

    /**
     * 汇总特权服务、Shizuku、无障碍与自动化通道，写入全局状态。
     *
     * @author Joker.X
     */
    private fun observeChannelSources() {
        appScope.launch {
            combine(
                PrivilegeConnection.flow,
                ShizukuSupport.stateFlow,
                A11yPresence.running,
                UiAutomationPresence.connected,
                starting,
            ) { connection, shizuku, a11yRunning, automation, isStarting ->
                val source = connection.toPrivilegeSource()
                // 首次连上某种来源时记录，供下次启动自动重连。
                if (source != PrivilegeSource.NONE && source != _uiState.value.privilegeSource) {
                    privilegeStoreRepository.saveSource(source)
                }
                _uiState.update {
                    it.copy(
                        privilegeConnected = connection != null,
                        privilegeSource = source,
                        shizuku = shizuku,
                        a11yRunning = a11yRunning,
                        automationRunning = automation,
                        starting = isStarting,
                    )
                }
            }.collect { }
        }
    }

    /**
     * 监听系统已启用的无障碍服务集合。
     *
     * @author Joker.X
     */
    private fun observeAccessibilityEnabled() {
        appScope.launch {
            A11yServiceController.observeEnabledServices().collect { enabled ->
                _uiState.update {
                    it.copy(a11yEnabled = A11yPresence.serviceComponent?.let { component -> enabled.contains(component) } == true)
                }
            }
        }
    }

    /**
     * 以统一的启动中标记包裹特权服务启动动作。
     *
     * @param block 启动动作
     * @return 启动结果
     * @author Joker.X
     */
    private suspend fun runStart(block: suspend () -> Unit): Result<Unit> {
        if (starting.value) return Result.failure(IllegalStateException("特权服务正在启动"))
        starting.value = true
        return try {
            runCatching { block() }
                .onFailure { AppLogger.d("启动特权服务失败", it) }
        } finally {
            starting.value = false
        }
    }
}
