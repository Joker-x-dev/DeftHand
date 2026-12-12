package com.joker.defthand.core.automation.privilege.adb

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 无线调试 mDNS 服务发现。
 *
 * 参考 Shizuku 的 AdbMdns 实现，使用 `NsdManager.resolveService` 完成解析，
 * 兼容部分系统上较新的服务信息回调被限制的情况。
 *
 * @author Joker.X
 */
object WirelessAdbDiscovery {

    /** 配对服务类型。 */
    const val TLS_PAIRING = "_adb-tls-pairing._tcp"

    /** 连接服务类型。 */
    const val TLS_CONNECT = "_adb-tls-connect._tcp"

    /** 默认发现超时。 */
    private const val DEFAULT_TIMEOUT_MILLIS = 15_000L

    /**
     * 发现指定 mDNS 服务，返回主机地址与端口。
     *
     * @param serviceType 服务类型
     * @param timeoutMillis 超时时间
     * @return 主机与端口，超时或失败返回 null
     * @author Joker.X
     */
    suspend fun discover(
        serviceType: String,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    ): Pair<String, Int>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                val session = MdnsSession(serviceType) { host, port ->
                    if (continuation.isActive) continuation.resume(host to port)
                }
                continuation.invokeOnCancellation { session.stop() }
                session.start()
            }
        }
    }
}

/**
 * 一次 mDNS 服务发现会话。
 *
 * 发现并解析到第一个服务后回调并停止，避免重复解析。
 *
 * @param serviceType 服务类型
 * @param onResolved 解析成功回调，参数为主机地址与端口
 * @author Joker.X
 */
@RequiresApi(Build.VERSION_CODES.R)
private class MdnsSession(
    private val serviceType: String,
    private val onResolved: (host: String, port: Int) -> Unit,
) {
    private val nsdManager: NsdManager? =
        AppRuntimeContext.application.getSystemService(NsdManager::class.java)
    private var registered = false
    private val discoveryListener = DiscoveryListener()
    private val resolveListener = ResolveListener()

    /**
     * 开始发现。
     *
     * @author Joker.X
     */
    fun start() {
        runCatching {
            nsdManager?.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure { AppLogger.d("无线调试服务发现失败", it) }
    }

    /**
     * 停止发现。
     *
     * @author Joker.X
     */
    fun stop() {
        if (registered) {
            runCatching { nsdManager?.stopServiceDiscovery(discoveryListener) }
        }
        registered = false
    }

    private inner class DiscoveryListener : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) {
            registered = true
        }

        override fun onStartDiscoveryFailed(type: String, errorCode: Int) {
            registered = false
        }

        override fun onDiscoveryStopped(type: String) = Unit

        override fun onStopDiscoveryFailed(type: String, errorCode: Int) {
            registered = false
        }

        override fun onServiceFound(info: NsdServiceInfo) {
            @Suppress("DEPRECATION")
            runCatching { nsdManager?.resolveService(info, resolveListener) }
        }

        override fun onServiceLost(info: NsdServiceInfo) = Unit
    }

    private inner class ResolveListener : NsdManager.ResolveListener {
        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

        override fun onServiceResolved(resolved: NsdServiceInfo) {
            @Suppress("DEPRECATION")
            val host = resolved.host?.hostAddress ?: return
            stop()
            onResolved(host, resolved.port)
        }
    }
}
