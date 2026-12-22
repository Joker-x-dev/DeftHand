package com.joker.defthand.feature.system.impl.pairing

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.Display
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.adb.AdbMdnsDiscovery
import com.joker.defthand.core.automation.privilege.adb.WirelessAdbDiscovery
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier.PairingNotice
import com.joker.defthand.feature.system.impl.pairing.session.PairingCodeReader
import com.joker.defthand.feature.system.impl.pairing.session.WirelessPairingService
import com.joker.defthand.feature.system.impl.pairing.setup.DeveloperOptionsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 无线调试配对协调器。
 *
 * 以进程级状态机承载完整配对流程：发现系统配对服务、静音预通知、通知输入或无障碍自动读码、
 * 提交配对并在成功后拉起特权服务；会话期间由前台服务保持进程存活，
 * 配对完成后自动回到应用。
 *
 * @author Joker.X
 */
internal object WirelessPairingCoordinator {

    /** 配对会话监听时限。 */
    private const val WINDOW_MILLIS = 10 * 60_000L

    /** 连接服务单次发现超时。 */
    private const val CONNECT_DISCOVERY_TIMEOUT_MILLIS = 8_000L

    /** 连接服务发现尝试次数。 */
    private const val CONNECT_DISCOVERY_ATTEMPTS = 2

    /** 当前配对状态。 */
    private val _status = MutableStateFlow<WirelessPairingStatus>(
        if (PrivilegeState.uiState.value.privilegeConnected) {
            WirelessPairingStatus.Running
        } else {
            WirelessPairingStatus.NotPaired
        },
    )

    /** 对外暴露的配对状态。 */
    val status: StateFlow<WirelessPairingStatus> = _status.asStateFlow()

    /** 配对服务发现状态。 */
    private val _discovery = MutableStateFlow<AdbMdnsDiscovery>(AdbMdnsDiscovery.Idle)

    /** 对外暴露的配对服务发现状态。 */
    val discovery: StateFlow<AdbMdnsDiscovery> = _discovery.asStateFlow()

    /** 是否处于重新配对流程。 */
    private val _repairing = MutableStateFlow(false)

    /** 对外暴露的重新配对标记。 */
    val repairing: StateFlow<Boolean> = _repairing.asStateFlow()

    /** 配对会话是否正在监听。 */
    private val _active = MutableStateFlow(false)

    /** 对外暴露的会话监听标记。 */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    /** 会话截止时间。 */
    private val deadline = SlidingDeadline(WINDOW_MILLIS, SystemClock::elapsedRealtime)

    /** 会话监听任务。 */
    private var watchJob: Job? = null

    /** 配对服务发现任务。 */
    private var discoveryJob: Job? = null

    /** 当前配对任务。 */
    private var pairJob: Job? = null

    /** 当前展示的通知内容。 */
    @Volatile
    private var shownNotice: PairingNotice? = null

    /** 是否已提交配对码。 */
    @Volatile
    private var submitted = false

    /** 本次会话是否提交过配对码。 */
    @Volatile
    private var pairingAttempted = false

    /** 是否已完成初始化。 */
    private var initialized = false

    /** 应用上下文。 */
    private val context: Context
        get() = AppRuntimeContext.application

    /**
     * 开始一次配对会话。
     *
     * 启动前台服务与辅助通道，观察配对服务并展示静音预通知；
     * 会话已在进行时只延长时限并按需恢复服务发现。
     *
     * @param discover 是否开始配对服务发现
     * @author Joker.X
     */
    @Synchronized
    fun begin(discover: Boolean = true) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        ensureInitialized()
        deadline.extend()
        if (discover) startDiscovery()
        if (watchJob?.isActive == true) return
        pairingAttempted = false
        _active.value = true
        A11yRuntime.setAssistActive(true)
        WirelessPairingService.start(context)
        watchJob = appScope.launch { runWatch() }
    }

    /**
     * 取消配对会话并清理通知、发现与前台服务。
     *
     * @author Joker.X
     */
    @Synchronized
    fun cancel() {
        watchJob?.cancel()
        watchJob = null
        pairJob?.cancel()
        pairJob = null
        stopDiscovery()
        cancelNotice()
        submitted = false
        pairingAttempted = false
        _repairing.value = false
        _active.value = false
        A11yRuntime.setAssistActive(false)
        WirelessPairingService.stop(context)
        _status.value = if (PrivilegeState.uiState.value.privilegeConnected) {
            WirelessPairingStatus.Running
        } else {
            WirelessPairingStatus.NotPaired
        }
    }

    /**
     * 重新配对已失效的无线调试连接。
     *
     * @author Joker.X
     */
    @Synchronized
    fun rePair() {
        _repairing.value = true
        _status.value = WirelessPairingStatus.NotPaired
        begin(discover = true)
    }

    /**
     * 提交配对码。
     *
     * 供通知栏 RemoteInput 广播与无障碍自动读取调用；配对码非法时刷新通知提示错误，
     * 配对码合法时进入配对流程并返回本次任务。
     *
     * @param rawCode 原始配对码
     * @param port 通知携带的配对端口
     * @return 配对任务；未开始配对时返回 null
     * @author Joker.X
     */
    fun submit(rawCode: String, port: Int?): Job? {
        val code = PairingCodeParser.normalizeCode(rawCode)
        if (code == null) {
            showNotice(
                PairingNotice.EnterCode(
                    port = port ?: currentPort(),
                    error = context.getString(SystemRes.string.notify_code_invalid),
                ),
            )
            return null
        }
        synchronized(this) {
            val current = _status.value
            if (current is WirelessPairingStatus.Pairing ||
                current is WirelessPairingStatus.Connecting
            ) {
                return null
            }
            submitted = true
            begin(discover = false)
            showNotice(PairingNotice.Working)
        }
        return appScope.launch { pair(code, port) }
    }

    /**
     * 提交配对码并等待配对与连接完成。
     *
     * @param code 规范化后的配对码
     * @param port 配对端口
     * @author Joker.X
     */
    internal suspend fun pair(code: String, port: Int?) = coroutineScope {
        pairingAttempted = true
        val job = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            startPairing(code, port)
        }
        pairJob = job
        _repairing.value = false
        submitted = false
        job.join()
        if (watchJob?.isActive == true && _status.value !is WirelessPairingStatus.Running) {
            startDiscovery()
        }
    }

    /**
     * 执行配对与连接流程。
     *
     * @param code 规范化后的配对码
     * @param port 配对端口
     * @author Joker.X
     */
    private suspend fun startPairing(code: String, port: Int?) {
        _status.value = WirelessPairingStatus.Pairing
        val pairResult = PrivilegeState.pairAdb(code, port)
        if (pairResult.isFailure) {
            _status.value = WirelessPairingStatus.Failed(
                message = pairResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                    ?: context.getString(SystemRes.string.pair_failed_generic),
                duringPairing = true,
            )
            return
        }
        _status.value = WirelessPairingStatus.Connecting
        val connectPort = discoverConnectPort()
        if (connectPort == null) {
            _status.value = WirelessPairingStatus.Failed(
                message = context.getString(SystemRes.string.privilege_wireless_connect_service_not_found),
            )
            return
        }
        val startResult = PrivilegeState.startByAdb(connectPort.second)
        if (startResult.isFailure) {
            _status.value = WirelessPairingStatus.Failed(
                message = startResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                    ?: context.getString(SystemRes.string.start_failed_generic),
            )
            return
        }
        _status.value = WirelessPairingStatus.Running
    }

    /**
     * 发现无线调试连接服务端口。
     *
     * @return 主机与端口，未发现时返回 null
     * @author Joker.X
     */
    private suspend fun discoverConnectPort(): Pair<String, Int>? {
        repeat(CONNECT_DISCOVERY_ATTEMPTS) {
            val found = WirelessAdbDiscovery.discover(
                serviceType = WirelessAdbDiscovery.TLS_CONNECT,
                timeoutMillis = CONNECT_DISCOVERY_TIMEOUT_MILLIS,
            )
            if (found != null) return found
        }
        return null
    }

    /**
     * 运行配对会话的读取与通知任务。
     *
     * @author Joker.X
     */
    private suspend fun runWatch() {
        try {
            coroutineScope {
                val reader = launch {
                    PairingCodeReader.run(
                        discovery = _discovery,
                        waiting = ::isWaitingForCode,
                        onCode = { code, port -> pair(code, port) },
                    )
                }
                val notices = launch { runNotices() }
                if (!deadline.await(notices)) {
                    notices.cancel()
                    cancelNotice()
                }
                reader.cancel()
            }
        } finally {
            stopDiscovery()
            A11yRuntime.setAssistActive(false)
            _active.value = false
            WirelessPairingService.stop(context)
        }
    }

    /**
     * 根据配对状态与发现结果更新通知。
     *
     * @author Joker.X
     */
    private suspend fun runNotices() {
        combine(_status, _discovery, _repairing) { status, discovery, repairing ->
            PairingNotice.follow(
                context = context,
                status = status,
                discovery = discovery,
                repairing = repairing,
                submitted = submitted,
            )
        }.distinctUntilChanged()
            .transformWhile { (notice, terminal) ->
                emit(notice)
                !terminal
            }
            .collectLatest { notice ->
                if (notice == null) return@collectLatest
                postNotice(notice)
                if (notice is PairingNotice.Done && pairingAttempted) returnFromSettings()
            }
    }

    /**
     * 按延迟与重复提醒策略展示通知。
     *
     * @param notice 通知内容
     * @author Joker.X
     */
    private suspend fun postNotice(notice: PairingNotice) {
        val delayMillis = PairingNotice.delayBefore(
            notice = notice,
            autoRead = A11yRuntime.service != null,
        )
        if (delayMillis > 0) delay(delayMillis)
        showNotice(notice)
        var sent = 0
        while (true) {
            val next = PairingNotice.realertAfter(notice, sent) ?: return
            delay(next)
            if (shownNotice != notice) return
            showNotice(notice)
            sent++
        }
    }

    /**
     * 展示并记录当前通知。
     *
     * @param notice 通知内容
     * @author Joker.X
     */
    @Synchronized
    private fun showNotice(notice: PairingNotice) {
        shownNotice = notice
        WirelessPairingNotifier.show(context, notice)
    }

    /**
     * 移除配对通知并清空记录。
     *
     * @author Joker.X
     */
    @Synchronized
    private fun cancelNotice() {
        shownNotice = null
        WirelessPairingNotifier.cancel(context)
    }

    /**
     * 配对成功后等待系统设置恢复前台并回到应用。
     *
     * @author Joker.X
     */
    private suspend fun returnFromSettings() {
        withContext(Dispatchers.Main.immediate) {
            if (A11yRuntime.service != null && !DeveloperOptionsNavigator.awaitSettingsAfterPairing()) {
                return@withContext
            }
            val launcher = A11yRuntime.hostContext ?: AppRuntimeContext.application
            if (!PairingAppLauncher.openApp(launcher)) {
                AppLogger.d("配对完成后返回应用失败")
            }
            // 部分 ROM 拦截后台启动 Activity，未回到前台时通过无障碍返回键逐级退出设置页
            repeat(5) {
                delay(400L)
                if (isAppForeground()) return@withContext
                A11yRuntime.performActionBack()
            }
        }
    }

    /**
     * 判断应用是否位于前台。
     *
     * @return 应用窗口位于前台时返回 true
     */
    private fun isAppForeground(): Boolean {
        val app = AppRuntimeContext.application
        val active = A11yRuntime.windowsOn(Display.DEFAULT_DISPLAY)
            .filter { it.isActive || it.isFocused }
            .maxByOrNull { it.layer }
        if (active == null) {
            return A11yRuntime.getRoot()?.packageName?.toString() == app.packageName
        }
        val rootPackage = runCatching { active.root?.packageName?.toString() }.getOrNull()
        if (rootPackage != null) return rootPackage == app.packageName
        // 窗口根节点不可读时按窗口标题与最近任务根节点判断
        val title = active.title?.toString()
        if (title == app.applicationInfo.loadLabel(app.packageManager).toString()) return true
        return A11yRuntime.getRoot()?.packageName?.toString() == app.packageName
    }

    /**
     * 判断当前是否等待输入配对码。
     *
     * @return 等待输入时返回 true
     * @author Joker.X
     */
    private fun isWaitingForCode(): Boolean {
        val effective = effectiveStatus(_status.value, _repairing.value)
        return effective is WirelessPairingStatus.NotPaired ||
            effective is WirelessPairingStatus.Failed && effective.duringPairing
    }

    /**
     * 开始观察配对服务。
     *
     * @author Joker.X
     */
    @Synchronized
    private fun startDiscovery() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (discoveryJob?.isActive == true) return
        discoveryJob = appScope.launch {
            try {
                WirelessAdbDiscovery.observe(WirelessAdbDiscovery.TLS_PAIRING).collect { state ->
                    _discovery.value = state
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.d("观察无线调试配对服务失败", error)
            }
        }
    }

    /**
     * 停止观察配对服务。
     *
     * @author Joker.X
     */
    @Synchronized
    private fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        _discovery.value = AdbMdnsDiscovery.Idle
    }

    /**
     * 读取当前已发现的配对端口。
     *
     * @return 已发现端口，未知时为空
     * @author Joker.X
     */
    private fun currentPort(): Int? = (_discovery.value as? AdbMdnsDiscovery.Found)?.port

    /**
     * 初始化特权连接状态监听。
     *
     * @author Joker.X
     */
    @Synchronized
    private fun ensureInitialized() {
        if (initialized) return
        initialized = true
        appScope.launch {
            PrivilegeState.uiState.collect { ui ->
                val current = _status.value
                if (ui.privilegeConnected) {
                    if (!_repairing.value &&
                        current !is WirelessPairingStatus.Pairing &&
                        current !is WirelessPairingStatus.Connecting &&
                        current !is WirelessPairingStatus.Running
                    ) {
                        _status.value = WirelessPairingStatus.Running
                    }
                } else if (current is WirelessPairingStatus.Running) {
                    _status.value = WirelessPairingStatus.Failed(
                        message = context.getString(SystemRes.string.privilege_wireless_disconnected),
                        repairable = true,
                    )
                }
            }
        }
    }
}
