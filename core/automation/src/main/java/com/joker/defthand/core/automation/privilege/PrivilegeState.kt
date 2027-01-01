package com.joker.defthand.core.automation.privilege

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.joker.defthand.core.automation.privilege.PrivilegeTransport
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
 * @param transport 主动连接方式，无法确认时为 UNKNOWN
 * @param privilegeSource 特权服务来源身份
 * @param automationRunning 自动化通道实例是否已绑定
 * @param starting 是否正在执行连接或断开操作
 * @param disconnecting 是否等待当前服务退出
 * @param disconnectedByUser 最近一次断开是否由用户发起
 * @param connectionLost 已连接的服务是否意外断开
 * @param shizuku Shizuku 安装、运行与授权状态
 * @param a11yRunning 无障碍服务实例是否已连接
 * @param a11yEnabled 无障碍服务是否已在系统中登记
 * @param rootProviderDetected 是否发现 su 文件，不代表服务具有 Root 身份
 * @param rootProbing 是否正在探测 Root
 * @param writeSecureSettingsGranted 是否已获得「写入安全设置」权限
 * @author Joker.X
 */
@Immutable
data class PrivilegeUiState(
    val privilegeConnected: Boolean = false,
    val privilegeSource: PrivilegeSource = PrivilegeSource.NONE,
    val transport: PrivilegeTransport = PrivilegeTransport.UNKNOWN,
    val automationRunning: Boolean = false,
    val starting: Boolean = false,
    val disconnecting: Boolean = false,
    val disconnectedByUser: Boolean = false,
    val connectionLost: Boolean = false,
    val shizuku: ShizukuSnapshot = ShizukuSnapshot(),
    val a11yRunning: Boolean = false,
    val a11yEnabled: Boolean = false,
    val rootProviderDetected: Boolean = false,
    val rootProbing: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false,
) {
    /** 仅已连接的 Root 服务可满足受限身份策略。 */
    val rootExecution: Boolean get() = privilegeConnected && !disconnecting && privilegeSource == PrivilegeSource.ROOT

    /** Shell 服务独立于设备是否具备 Root。 */
    val shellExecution: Boolean get() = privilegeConnected && !disconnecting && privilegeSource == PrivilegeSource.SHELL

    /** 已验证的高级执行身份，未知服务身份默认拒绝。 */
    val privilegedExecution: Boolean get() = rootExecution || shellExecution
}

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

    /** 等待启动器返回后特权上下文完成注册的时限。 */
    private const val CONNECTION_TIMEOUT_MS = 10_000L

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
        val transport = privilegeStoreRepository.lastTransport
        appScope.launch {
            delay(AUTO_RECONNECT_DELAY_MILLIS)
            if (PrivilegeConnection.flow.value != null || !privilegeStoreRepository.autoReconnect ||
                privilegeStoreRepository.lastTransport != transport
            ) return@launch
            when (transport) {
                PrivilegeTransport.SHIZUKU -> {
                    // 仅当 Shizuku 就绪时主动重连；ADB 无线调试依赖 mDNS 发现，
                    // 主动重连会在 Android 16+ 弹出系统本地网络授权弹层，
                    // 因此改为依赖特权服务的被动重连（已由 prepareAppRestart 通知）。
                    if (ShizukuSupport.snapshot().ready) startByShizuku()
                }

                PrivilegeTransport.DIRECT_ROOT -> {
                    // Root 探测是异步的，等待探测结束后再按结果重连，避免误判。
                    val available = _uiState.filter { !it.rootProbing }.first().rootProviderDetected
                    // 等待探测时用户可能已断开服务或切换启动方式。
                    if (available && PrivilegeConnection.flow.value == null &&
                        privilegeStoreRepository.autoReconnect && privilegeStoreRepository.lastTransport == transport
                    ) startByRoot()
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
     * 合并并发探测请求，仅读取文件状态。
     */
    fun refreshRoot() {
        while (true) {
            val current = _uiState.value
            if (current.rootProbing) return
            if (_uiState.compareAndSet(current, current.copy(rootProbing = true))) break
        }
        appScope.launch {
            val available = RootSupport.detectProvider()
            _uiState.update { it.copy(rootProviderDetected = available, rootProbing = false) }
        }
    }

    /**
     * 申请 Shizuku 授权。
     *
     * @return 是否获得授权
     * @author Joker.X
     */
    suspend fun requestShizukuPermission(): Boolean = suspendCancellableCoroutine { continuation ->
        val dispose = ShizukuSupport.requestPermission { granted ->
            if (continuation.isActive) continuation.resume(granted)
        }
        continuation.invokeOnCancellation { dispose() }
    }

    /**
     * 通过 Shizuku 拉起特权服务。
     *
     * @return 启动结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun startByShizuku(): Result<Unit> = runStart(PrivilegeTransport.SHIZUKU) {
        val commandLine = withContext(Dispatchers.IO) { Privilege.nativeStarterCommand }
        withContext(Dispatchers.IO) {
            PrivilegeShizukuExternalStarter(AppRuntimeContext.application).use { starter ->
                starter.start(commandLine)
            }
        }
    }

    /**
     * 关闭确认时的服务，等待连接监听器释放旧通道。
     *
     * @param expected 打开确认框时的服务实例
     * @param onFailure 服务退出失败或实例已被替换时的回调
     */
    fun disconnect(expected: PrivilegeContext, onFailure: () -> Unit) {
        if (!starting.compareAndSet(false, true)) return onFailure()
        _uiState.update { it.copy(disconnecting = true) }
        // 页面退出不能中断断开流程，否则下次启动仍可能按旧方式重连。
        appScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    check(PrivilegeConnection.flow.value === expected) { "服务连接已改变" }
                    Privilege.shutdownServer()
                }
                val released = withTimeoutOrNull(CONNECTION_TIMEOUT_MS) {
                    PrivilegeConnection.flow.first { it !== expected }
                    true
                }
                check(released == true && PrivilegeConnection.flow.value == null) { "未确认服务断开" }
                privilegeStoreRepository.clearReconnect()
                _uiState.update { it.copy(disconnectedByUser = true, connectionLost = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.d("断开高级服务失败", error)
                onFailure()
            } finally {
                _uiState.update { it.copy(disconnecting = false) }
                starting.value = false
            }
        }
    }

    /**
     * 通过 Root 拉起特权服务。
     *
     * @return 启动结果，失败时携带异常
     * @author Joker.X
     */
    suspend fun startByRoot(): Result<Unit> = runStart(PrivilegeTransport.DIRECT_ROOT) {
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
    suspend fun startByAdb(connectPort: Int? = null): Result<Unit> = runStart(PrivilegeTransport.WIRELESS) {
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
                val secureSettings = A11yServiceController.isWriteSecureSettingsGranted()
                // 相同 UID 的外部服务也可能替换原连接，不能沿用旧的直接 Root 重连方式。
                if (connection != null && PrivilegeConnection.flow.value === connection &&
                    connection.transport.invalidatesReconnect(isStarting, privilegeStoreRepository.lastTransport)
                ) {
                    privilegeStoreRepository.lastTransport = PrivilegeTransport.UNKNOWN
                }
                if (source != PrivilegeSource.NONE && source != _uiState.value.privilegeSource) {
                    privilegeStoreRepository.saveSource(source)
                }
                _uiState.update {
                    it.copy(
                        privilegeConnected = connection != null,
                        writeSecureSettingsGranted = secureSettings,
                        disconnectedByUser = connection == null && it.disconnectedByUser,
                        connectionLost = connection == null && !it.disconnecting && !it.disconnectedByUser &&
                            (it.privilegeConnected || it.connectionLost),
                        transport = connection?.transport ?: PrivilegeTransport.UNKNOWN,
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
     * @param transport 用户选择的连接方式
     * @param block 启动动作
     * @return 启动结果
     * @author Joker.X
     */
    private suspend fun runStart(transport: PrivilegeTransport, block: suspend () -> Unit): Result<Unit> {
        if (!starting.compareAndSet(false, true)) return Result.failure(IllegalStateException("特权服务正在启动"))
        return try {
            check(PrivilegeConnection.flow.value == null) { "请先断开当前高级服务" }
            block()
            // 启动器返回时服务可能尚未注册，旧实例不能作为本轮连接成功的依据。
            val connected = withTimeoutOrNull(CONNECTION_TIMEOUT_MS) {
                PrivilegeConnection.flow.first { it != null }
            } ?: error("等待高级服务连接超时")
            check(PrivilegeConnection.flow.value === connected) { "高级服务已断开" }
            check(transport != PrivilegeTransport.DIRECT_ROOT || connected.toPrivilegeSource() == PrivilegeSource.ROOT) {
                "服务未获得 Root 身份"
            }
            connected.transport = transport
            privilegeStoreRepository.lastTransport = transport
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLogger.d("启动特权服务失败", error)
            Result.failure(error)
        } finally {
            starting.value = false
        }
    }
}
