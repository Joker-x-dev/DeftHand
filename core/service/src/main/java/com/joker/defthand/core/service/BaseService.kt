package com.joker.defthand.core.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.joker.defthand.core.automation.privilege.PrivilegeState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/**
 * 支持生命周期回调的前台服务基类。
 *
 * 子类在 `init` 中注册创建与销毁回调，由基类在系统生命周期时机统一派发，
 * 使服务初始化逻辑集中声明、销毁清理按注册逆序执行。
 *
 * @author Joker.X
 */
abstract class BaseService : Service() {

    /** 服务生命周期作用域，服务销毁时统一取消。 */
    protected val serviceScope = MainScope()

    private val createdCallbacks = mutableListOf<() -> Unit>()

    private val destroyedCallbacks = ArrayDeque<() -> Unit>()

    private var created = false

    private var destroyed = false

    /**
     * 注册服务创建回调。
     *
     * 必须在 [onCreate] 派发前注册，即只能在子类 `init` 中调用。
     *
     * @param callback 创建回调
     * @author Joker.X
     */
    fun onCreated(callback: () -> Unit) {
        check(!created) { "onCreated 必须在服务创建前注册" }
        createdCallbacks += callback
    }

    /**
     * 注册服务销毁回调，后注册的先执行。
     *
     * @param callback 销毁回调
     * @author Joker.X
     */
    fun onDestroyed(callback: () -> Unit) {
        check(!destroyed) { "服务已销毁，无法继续注册销毁回调" }
        destroyedCallbacks.addFirst(callback)
    }

    /**
     * 不提供绑定，仅以前台服务方式运行。
     *
     * @author Joker.X
     */
    final override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 前台服务被系统回收后的重启方式。
     *
     * 后台常驻开启时由系统重启服务并恢复进程；关闭时随进程结束，避免应用被静默拉起。
     *
     * @param intent 启动意图
     * @param flags 启动标志
     * @param startId 启动标识
     * @return 粘性或非粘性启动结果
     * @author Joker.X
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        if (startupFailed) START_NOT_STICKY else serviceRestartMode()

    /**
     * 前台服务被系统回收后的重启方式。
     *
     * 后台常驻开启时由系统重启服务并恢复进程；关闭时随进程结束，避免应用被静默拉起。
     *
     * @return 粘性或非粘性启动结果
     * @author Joker.X
     */
    protected fun serviceRestartMode(): Int =
        if (PrivilegeState.backgroundResident.value) START_STICKY else START_NOT_STICKY

    /** 启动失败后等待系统销毁，不再接收同一实例的后续启动请求。 */
    protected var startupFailed = false
        private set

    /**
     * 仅处理一次启动失败，终止尚未执行的创建回调。
     * @param error 服务启动异常
     * @return 业务层已处理异常并请求停止服务时返回 true
     */
    protected fun handleStartupFailure(error: RuntimeException): Boolean {
        if (startupFailed) return true
        if (!onStartupFailure(error)) return false
        startupFailed = true
        stopSelf()
        return true
    }

    /**
     * 处理服务启动期间的异常，默认保留系统原有异常处理方式。
     *
     * @param error 前台启动或挂载窗口时的异常
     * @return 业务层是否已处理并需要停止服务
     */
    protected open fun onStartupFailure(error: RuntimeException): Boolean = false

    /**
     * 服务创建时按注册顺序派发创建回调。
     *
     * @author Joker.X
     */
    final override fun onCreate() {
        super.onCreate()
        if (created) return
        created = true
        try {
            for (callback in createdCallbacks) {
                if (startupFailed) break
                callback()
            }
        } catch (error: RuntimeException) {
            if (!handleStartupFailure(error)) throw error
        } finally {
            createdCallbacks.clear()
        }
    }

    /**
     * 服务销毁时按注册逆序派发销毁回调，随后取消服务作用域。
     *
     * @author Joker.X
     */
    final override fun onDestroy() {
        if (!destroyed) {
            destroyed = true
            createdCallbacks.clear()
            while (destroyedCallbacks.isNotEmpty()) {
                runCatching { destroyedCallbacks.removeFirst()() }
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
