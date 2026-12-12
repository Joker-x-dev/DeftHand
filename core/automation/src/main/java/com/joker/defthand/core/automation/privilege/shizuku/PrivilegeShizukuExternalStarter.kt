package com.joker.defthand.core.automation.privilege.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.IBinder
import com.joker.defthand.core.foundation.util.log.AppLogger
import java.io.Closeable
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import priv.kit.core.PrivilegeExternalStartup
import priv.kit.core.PrivilegeStartupException
import priv.kit.core.PrivilegeStartupLogListener
import rikka.shizuku.Shizuku

/**
 * Shizuku 外部启动器。
 *
 * 通过绑定 Shizuku 提供的 UserService 把启动命令交给桥接服务，再回到应用进程等待结果。
 * Shizuku 的 UserService 由 Shizuku 服务端直接实例化，不经过系统的服务绑定。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
class PrivilegeShizukuExternalStarter(
    context: Context,
) : Closeable {

    private val applicationContext = context.applicationContext

    @Volatile
    private var service: IPrivilegeShizukuStartService? = null

    @Volatile
    private var serviceConnection: ServiceConnection? = null

    /**
     * 判断 Shizuku 是否可用且已授权。
     *
     * @return 可用时返回 true
     * @author Joker.X
     */
    fun isAvailable(): Boolean =
        Shizuku.pingBinder() &&
            !Shizuku.isPreV11() &&
            Shizuku.getVersion() >= SHIZUKU_USER_SERVICE_MIN_VERSION &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    /**
     * 启动特权服务。
     *
     * @param commandLine 启动命令
     * @return 启动输出
     * @throws PrivilegeStartupException Shizuku 不可用时抛出
     * @author Joker.X
     */
    suspend fun start(commandLine: String): String = startAndWait(commandLine, null)

    /**
     * 启动特权服务并转发启动日志。
     *
     * @param commandLine 启动命令
     * @param startupLogListener 启动日志监听
     * @author Joker.X
     */
    suspend fun start(commandLine: String, startupLogListener: PrivilegeStartupLogListener) {
        startAndWait(commandLine, startupLogListener)
    }

    /**
     * 绑定桥接服务并执行启动命令。
     *
     * @param commandLine 启动命令
     * @param startupLogListener 启动日志监听
     * @return 启动输出
     * @author Joker.X
     */
    private suspend fun startAndWait(
        commandLine: String,
        startupLogListener: PrivilegeStartupLogListener?,
    ): String {
        if (!isAvailable()) {
            throw PrivilegeStartupException("Shizuku 外部启动不可用")
        }
        val activeService = bindOrGetService()
        return PrivilegeExternalStartup.runThroughBridge(
            commandLine = commandLine,
            bridge = { bridgeCommand, stdout, stderr, resultReceiver ->
                activeService.start(bridgeCommand, stdout, stderr, resultReceiver)
            },
            startupLogListener = startupLogListener,
        )
    }

    override fun close() {
        val connection = serviceConnection ?: return
        serviceConnection = null
        service = null
        removeUserService(connection)
    }

    /**
     * 绑定或复用 Shizuku UserService。
     *
     * @return 桥接服务
     * @author Joker.X
     */
    private suspend fun bindOrGetService(): IPrivilegeShizukuStartService {
        service?.takeIf { runCatching { it.asBinder().pingBinder() }.getOrDefault(false) }
            ?.let { return it }

        val binding = CompletableDeferred<IPrivilegeShizukuStartService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val startService = IPrivilegeShizukuStartService.Stub.asInterface(binder)
                if (startService == null) {
                    binding.completeExceptionally(
                        PrivilegeStartupException("Shizuku UserService 返回了无效的 Binder"),
                    )
                } else {
                    binding.complete(startService)
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                service = null
                binding.completeExceptionally(
                    PrivilegeStartupException("Shizuku UserService 在绑定过程中断开"),
                )
            }
        }

        try {
            serviceConnection = connection
            Shizuku.bindUserService(userServiceArgs(), connection)
        } catch (throwable: Throwable) {
            serviceConnection = null
            throw PrivilegeStartupException("绑定 Shizuku UserService 失败", throwable)
        }

        val boundService = try {
            withTimeoutOrNull(SHIZUKU_BIND_TIMEOUT_MILLIS.milliseconds) { binding.await() }
                ?: throw PrivilegeStartupException("绑定 Shizuku UserService 超时")
        } catch (throwable: Throwable) {
            removeUserService(connection)
            serviceConnection = null
            if (throwable is CancellationException) throw throwable
            if (throwable is PrivilegeStartupException) throw throwable
            throw PrivilegeStartupException("绑定 Shizuku UserService 失败", throwable)
        }
        service = boundService
        return boundService
    }

    /**
     * 构造 Shizuku UserService 参数。
     *
     * @return UserService 参数
     * @author Joker.X
     */
    private fun userServiceArgs(): Shizuku.UserServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(
            applicationContext.packageName,
            PrivilegeShizukuStartService::class.java.name,
        ),
    )
        .daemon(false)
        .tag(SHIZUKU_START_TAG)
        .processNameSuffix(SHIZUKU_START_PROCESS_SUFFIX)
        .debuggable(applicationContext.isDebuggable())
        .version(SHIZUKU_START_SERVICE_VERSION)

    /**
     * 解除 Shizuku UserService 绑定。
     *
     * @param connection 服务连接
     * @author Joker.X
     */
    private fun removeUserService(connection: ServiceConnection) {
        val args = userServiceArgs()
        // remove=false 清理 Shizuku 客户端连接缓存，remove=true 销毁远端记录
        runCatching { Shizuku.unbindUserService(args, connection, false) }
        runCatching { Shizuku.unbindUserService(args, connection, true) }
    }

    /**
     * 判断当前应用是否为可调试包。
     *
     * @return 可调试时返回 true
     * @author Joker.X
     */
    private fun Context.isDebuggable(): Boolean =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    companion object {
        /** Shizuku 支持 UserService 的最低版本。 */
        const val SHIZUKU_USER_SERVICE_MIN_VERSION = 10

        /** Shizuku UserService 绑定超时。 */
        private const val SHIZUKU_BIND_TIMEOUT_MILLIS = 10_000L

        /** Shizuku UserService 标签。 */
        private const val SHIZUKU_START_TAG = "priv-kit-external-start"

        /** Shizuku UserService 进程名后缀。 */
        private const val SHIZUKU_START_PROCESS_SUFFIX = "priv-kit-shizuku-start"

        /** 桥接服务实现变更时递增，用于让 Shizuku 替换旧实例。 */
        private const val SHIZUKU_START_SERVICE_VERSION = 6
    }
}
