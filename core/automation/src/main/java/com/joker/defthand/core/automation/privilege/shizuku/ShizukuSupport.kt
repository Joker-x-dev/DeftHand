package com.joker.defthand.core.automation.privilege.shizuku

import android.content.pm.PackageManager
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku

/**
 * Shizuku 可用性快照。
 *
 * @param installed Shizuku 是否已安装
 * @param running Shizuku 服务是否在运行
 * @param authorized 本应用是否已获得 Shizuku 授权
 * @param version Shizuku 版本号
 * @author Joker.X
 */
data class ShizukuSnapshot(
    val installed: Boolean = false,
    val running: Boolean = false,
    val authorized: Boolean = false,
    val version: Int = 0,
) {
    /** 是否可以直接用来启动特权服务。 */
    val ready: Boolean
        get() = running && authorized && version >= PrivilegeShizukuExternalStarter.SHIZUKU_USER_SERVICE_MIN_VERSION
}

/**
 * Shizuku 状态查询与授权。
 *
 * 只读地探测 Shizuku 的安装、运行与授权状态；授权请求由调用方处理回调。
 *
 * @author Joker.X
 */
object ShizukuSupport {

    private val _stateFlow = MutableStateFlow(snapshot())

    /** Shizuku 状态，由 Binder 与授权回调驱动，订阅方无需轮询。 */
    val stateFlow: StateFlow<ShizukuSnapshot> = _stateFlow

    private var observing = false

    /** Binder 可用回调。 */
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refresh() }

    /** Binder 失效回调。 */
    private val binderDeadListener = Shizuku.OnBinderDeadListener { refresh() }

    /** 授权结果回调，授权后状态随之刷新。 */
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    /**
     * 注册 Shizuku 监听，应用启动时调用一次。
     *
     * 监听只影响状态流，Shizuku 未安装时静默跳过。
     *
     * @author Joker.X
     */
    fun startObserving() {
        if (observing) return
        observing = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }.onFailure { error ->
            AppLogger.d("注册 Shizuku 监听失败", error)
        }
        refresh()
    }

    /**
     * 重新读取 Shizuku 状态并推送给订阅方。
     *
     * @author Joker.X
     */
    fun refresh() {
        _stateFlow.value = snapshot()
    }

    /**
     * 读取当前 Shizuku 状态。
     *
     * @return Shizuku 快照
     * @author Joker.X
     */
    fun snapshot(): ShizukuSnapshot {
        val installed = runCatching {
            AppRuntimeContext.application.packageManager
                .getPackageInfo(SHIZUKU_PACKAGE, 0)
                .let { true }
        }.getOrDefault(false)
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
        val authorized = running &&
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        return ShizukuSnapshot(
            installed = installed,
            running = running,
            authorized = authorized,
            version = version,
        )
    }

    /**
     * 申请 Shizuku 授权。
     *
     * @param onResult 授权结果回调
     * @author Joker.X
     * @return 移除监听器的清理动作
     */
    fun requestPermission(onResult: (Boolean) -> Unit): () -> Unit {
        lateinit var listener: Shizuku.OnRequestPermissionResultListener
        listener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode != SHIZUKU_PERMISSION_REQUEST_CODE) return@OnRequestPermissionResultListener
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            onResult(grantResult == PackageManager.PERMISSION_GRANTED)
        }
        runCatching {
            Shizuku.addRequestPermissionResultListener(listener)
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Shizuku.removeRequestPermissionResultListener(listener)
                onResult(true)
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        }.onFailure { error ->
            AppLogger.d("申请 Shizuku 授权失败", error)
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            onResult(false)
        }
        return { runCatching { Shizuku.removeRequestPermissionResultListener(listener) } }
    }

    /** Shizuku 包名。 */
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    /** Shizuku 授权请求码。 */
    private const val SHIZUKU_PERMISSION_REQUEST_CODE = 42
}
