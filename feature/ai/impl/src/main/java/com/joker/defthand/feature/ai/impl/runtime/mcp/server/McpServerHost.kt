package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R
import dagger.hilt.android.EntryPointAccessors
import java.net.BindException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 本地 MCP 服务的进程内宿主。
 *
 * 按配置启停 HTTP 监听，持有前台服务保活租约，并维护外部调用共享的执行会话与内存调用记录。
 * 服务配置默认关闭；开启后仅监听本机回环地址，开启局域网访问时监听全部网卡并接受私有网段来源。
 *
 * @author Joker.X
 */
object McpServerHost {

    /**
     * 服务运行状态。
     *
     * @param running 是否正在监听
     * @param port 实际监听端口，未运行时为 null
     * @param lanAddresses 当前可供局域网访问的 IPv4 地址
     * @param error 最近一次启动失败原因，正常运行时为 null
     * @author Joker.X
     */
    data class Status(
        /** 是否正在监听。 */
        val running: Boolean = false,
        /** 实际监听端口。 */
        val port: Int? = null,
        /** 当前可供局域网访问的 IPv4 地址。 */
        val lanAddresses: List<String> = emptyList(),
        /** 最近一次启动失败原因。 */
        val error: StatusError? = null,
    )

    /** 启动失败原因。 */
    enum class StatusError {
        /** 系统拒绝启动前台服务。 */
        FOREGROUND_REJECTED,
        /** 无法监听任何端口。 */
        BIND_FAILED,
    }

    /** 通知停止动作广播。 */
    internal const val ACTION_STOP = "com.joker.defthand.action.MCP_SERVER_STOP"

    /** 状态与端口变化通知使用的渠道标识。 */
    private const val STATUS_CHANNEL = "defthand_mcp_server"

    /** 端口变化提示通知标识。 */
    private const val PORT_NOTIFICATION_ID = 22_991

    /** 内存中保留的调用记录条数上限。 */
    private const val MAX_RECORDS = McpServerClientConfig.MAX_CALL_RECORDS

    /** 环境检查与局域网地址刷新的间隔秒数。 */
    private const val CHECK_INTERVAL_SECONDS = 5L

    /** 一次运行中的服务实例及其附属资源。 */
    private class Running(
        /** HTTP 监听器。 */
        val server: McpHttpServer,
        /** 外部调用执行会话。 */
        val session: McpExternalSession,
        /** 周期检查执行器。 */
        val checker: ScheduledExecutorService,
        /** 启动时是否开启局域网访问。 */
        val lanEnabled: Boolean,
    )

    /** 当前运行状态状态源。 */
    private val mutableStatus = MutableStateFlow(Status())

    /** 对外暴露的只读运行状态。 */
    val status: StateFlow<Status> = mutableStatus.asStateFlow()

    /** 最近的调用记录状态源，按时间倒序。 */
    private val mutableRecords = MutableStateFlow<List<McpServerCallRecord>>(emptyList())

    /** 对外暴露的只读调用记录。 */
    val recentCalls: StateFlow<List<McpServerCallRecord>> = mutableRecords.asStateFlow()

    /** 当前运行实例，未运行时为 null。 */
    private var running: Running? = null

    /**
     * 取得进程内共享的服务依赖。
     *
     * @param context 应用上下文
     * @return 服务宿主依赖
     */
    private fun dependencies(context: Context): McpServerHostDependencies =
        EntryPointAccessors.fromApplication(context.applicationContext, McpServerHostEntryPoint::class.java).dependencies()

    /**
     * 按持久化配置应用服务启停与监听参数。
     *
     * 由设置页与前台界面调用；关闭配置会立即停止监听并撤销临时授权。配置未变化时仅刷新局域网地址和服务状态。
     *
     * @param context 调用方上下文
     */
    @Synchronized
    fun applySettings(context: Context) {
        val appContext = context.applicationContext
        val deps = dependencies(appContext)
        val settings = deps.settingsRepository.settings.value
        val current = running
        if (!settings.enabled) {
            stopLocked(appContext, deps)
            return
        }
        // 以实际监听端口判断是否需要重启；自动切换后的端口已写回配置，不会因端口回落反复重启
        if (current != null && current.lanEnabled == settings.lanEnabled && current.server.port == settings.port) {
            mutableStatus.value = mutableStatus.value.copy(
                lanAddresses = if (settings.lanEnabled) lanAddresses(appContext) else emptyList(),
            )
            McpServerForegroundService.refresh()
            return
        }
        stopLocked(appContext, deps)
        startLocked(appContext, deps, settings)
    }

    /**
     * 关闭服务并持久化总开关。
     *
     * @param context 调用方上下文
     */
    fun disable(context: Context) {
        val appContext = context.applicationContext
        val deps = dependencies(appContext)
        deps.settingsRepository.update { it.copy(enabled = false) }
        applySettings(appContext)
    }

    /**
     * 立即重新生成访问令牌，旧令牌随即失效，并撤销全部临时授权与等待中的确认。
     *
     * @param context 调用方上下文
     * @return 新生成的明文访问令牌
     */
    @Synchronized
    fun regenerateToken(context: Context): String {
        val deps = dependencies(context)
        val token = deps.settingsRepository.regenerateToken()
        // 令牌切换后立即撤销等待中的授权确认，并取消旧令牌下已经开始的调用
        McpServerConfirmation.reset()
        running?.session?.cancelInFlight()
        return token
    }

    /**
     * 读取或生成当前访问令牌。
     *
     * @param context 调用方上下文
     * @return 明文访问令牌
     */
    fun token(context: Context): String = dependencies(context).settingsRepository.token()

    /** 启动监听、会话与前台保活。 */
    private fun startLocked(context: Context, deps: McpServerHostDependencies, settings: McpServerHostSettings) {
        val repository = deps.settingsRepository
        // 启动前确保持久化令牌可用，请求鉴权只读取内存缓存
        repository.token()
        val session = McpExternalSession(executor = deps.toolExecutor)
        val bridge = McpServerToolBridge(
            context = context,
            settings = { repository.settings.value },
            availability = deps.catalogAvailability,
            requirementRegistry = deps.requirementRegistry,
            session = { session },
            confirm = { client, tool, tier -> McpServerConfirmation.request(context, client, tool, tier) },
            onCall = ::record,
        )
        val dispatcher = McpServerDispatcher(
            backend = bridge,
            access = McpServerAccess(
                token = repository::cachedToken,
                lanEnabled = { repository.settings.value.lanEnabled },
            ),
            serverVersion = serverVersion(context),
        )
        val bindAddress = InetAddress.getByName(if (settings.lanEnabled) "0.0.0.0" else "127.0.0.1")
        val server = try {
            McpHttpServer(bindAddress, settings.port, dispatcher::handle)
        } catch (_: BindException) {
            // 首选端口被占用：交给系统分配空闲端口，随后把新端口写回配置并提示用户
            runCatching { McpHttpServer(bindAddress, 0, dispatcher::handle) }.getOrNull()
        } catch (failure: java.io.IOException) {
            AppLogger.d("本地 MCP 服务绑定失败", "type=" + failure.javaClass.simpleName)
            null
        }
        if (server == null) {
            session.close()
            mutableStatus.value = Status(error = StatusError.BIND_FAILED)
            return
        }
        server.start()
        val checker = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "defthand-mcp-lan-refresh").apply { isDaemon = true }
        }
        val owner = Running(server, session, checker, settings.lanEnabled)
        running = owner
        mutableStatus.value = Status(
            running = true,
            port = server.port,
            lanAddresses = if (settings.lanEnabled) lanAddresses(context) else emptyList(),
        )
        if (settings.lanEnabled) {
            // 开机后无线网络常晚于服务就绪，热点开关也没有网络回调：随空闲检查轮询，地址变化时刷新状态与通知
            checker.scheduleWithFixedDelay(
                { refreshLanAddresses(context, owner) },
                CHECK_INTERVAL_SECONDS, CHECK_INTERVAL_SECONDS, TimeUnit.SECONDS,
            )
        }
        if (!McpServerForegroundService.start(context)) {
            stopLocked(context, deps, refreshService = false)
            mutableStatus.value = Status(error = StatusError.FOREGROUND_REJECTED)
            return
        }
        McpServerForegroundService.refresh()
        if (server.port != settings.port) {
            repository.update { it.copy(port = server.port) }
            notifyPortChanged(context, settings.port, server.port)
        }
    }

    /**
     * 处理系统拒绝启动前台服务。
     *
     * @param context 应用上下文
     */
    @Synchronized
    internal fun onForegroundRejected(context: Context) {
        stopLocked(context.applicationContext, dependencies(context.applicationContext), refreshService = false)
        mutableStatus.value = Status(error = StatusError.FOREGROUND_REJECTED)
    }

    /**
     * 处理前台服务被系统销毁：停止监听并释放会话。
     *
     * @param context 应用上下文
     */
    @Synchronized
    internal fun onForegroundDestroyed(context: Context) {
        if (running != null) {
            stopLocked(context.applicationContext, dependencies(context.applicationContext), refreshService = false)
        }
    }

    /** 停止监听、释放会话并复位运行状态。 */
    private fun stopLocked(
        context: Context,
        deps: McpServerHostDependencies,
        refreshService: Boolean = true,
    ) {
        val current = running ?: run {
            if (mutableStatus.value.running || mutableStatus.value.error != null) mutableStatus.value = Status()
            if (refreshService) McpServerForegroundService.refresh()
            return
        }
        running = null
        current.checker.shutdownNow()
        current.server.close()
        McpServerConfirmation.reset()
        current.session.close()
        mutableStatus.value = Status()
        if (refreshService) McpServerForegroundService.refresh()
    }

    /**
     * 刷新运行实例的局域网地址；实例已变化时忽略过期回调。
     *
     * @param context 应用上下文
     * @param owner 发起回调查询时的运行实例
     */
    @Synchronized
    private fun refreshLanAddresses(context: Context, owner: Running) {
        if (running !== owner) return
        val addresses = lanAddresses(context)
        if (addresses == mutableStatus.value.lanAddresses) return
        mutableStatus.value = mutableStatus.value.copy(lanAddresses = addresses)
        McpServerForegroundService.refresh()
    }

    /**
     * 追加一条调用记录并限制总条数。
     *
     * @param call 调用记录
     */
    private fun record(call: McpServerCallRecord) {
        mutableRecords.value = (listOf(call) + mutableRecords.value).take(MAX_RECORDS)
    }

    /** 发布端口自动变更提示。 */
    private fun notifyPortChanged(context: Context, previous: Int, current: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        ensureStatusChannel(context, manager)
        val notification = Notification.Builder(context, STATUS_CHANNEL)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(context.getString(R.string.mcp_host_port_changed_title))
            .setContentText(context.getString(R.string.mcp_host_port_changed_text, previous, current))
            .setAutoCancel(true)
            .build()
        manager.notify(PORT_NOTIFICATION_ID, notification)
    }

    /** 创建状态通知渠道。 */
    private fun ensureStatusChannel(context: Context, manager: NotificationManager) {
        manager.createNotificationChannel(
            NotificationChannel(
                STATUS_CHANNEL,
                context.getString(R.string.mcp_host_title),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    /** 读取应用版本名，读取失败时返回空字符串。 */
    private fun serverVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    /**
     * 读取当前可供局域网访问的 IPv4 地址。
     *
     * 只保留私有网段、链路本地与 100.64.0.0/10 的地址；移动数据网卡的内网地址只通向运营商网络，
     * 予以排除；热点与 USB 共享不在网络列表中，按排除法保留。
     *
     * @param context 应用上下文
     * @return 局域网 IPv4 地址列表
     */
    fun lanAddresses(context: Context): List<String> = runCatching {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        // 逐个网络读取能力与链路即可，无需为一次性查询注册回调
        @Suppress("DEPRECATION")
        val cellular = connectivity.allNetworks.mapNotNullTo(mutableSetOf()) { network ->
            val capabilities = connectivity.getNetworkCapabilities(network)
            // VPN 的能力会带上底层网络的传输类型，经移动数据连接的组网仍属局域网
            if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                return@mapNotNullTo null
            }
            connectivity.getLinkProperties(network)?.interfaceName
        }
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && it.name !in cellular }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { McpServerAccess.isPrivateNetwork(it) }
            .mapNotNull { it.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())
}
