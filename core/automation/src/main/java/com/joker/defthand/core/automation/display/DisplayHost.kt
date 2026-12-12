package com.joker.defthand.core.automation.display

import android.view.Surface
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import priv.kit.core.Privilege
import priv.kit.core.PrivilegeUserServiceConnection
import priv.kit.core.userservice.PrivilegeUserServiceProcess
import priv.kit.core.userservice.PrivilegeUserServiceSpec

/**
 * 虚拟屏承载能力的应用侧入口。
 *
 * 首次调用时按需把 [DisplayHostService] 拉起为 shell 身份的用户服务，之后复用同一条连接；
 * 连接随特权服务断开而失效，下次调用会重新建立。所有方法在未连接特权服务时返回失败值，
 * 不做重试与阻塞，调用方据此回退到主屏模式。
 *
 * @author Joker.X
 */
object DisplayHost {

    /** 启动结果：成功。 */
    const val START_OK = 0

    /** 启动结果：目标屏已释放。 */
    const val START_NO_DISPLAY = 1

    /** 启动结果：应用没有可启动入口。 */
    const val START_NOT_INSTALLED = 2

    /** 启动结果：启动失败。 */
    const val START_FAILED = 3

    /** 建屏失败时返回的屏号。 */
    const val INVALID_DISPLAY = -1

    /** 绑定互斥锁，避免并发重复拉起服务。 */
    private val bindMutex = Mutex()

    /** 到用户服务的连接，解绑时置空。 */
    @Volatile
    private var connection: PrivilegeUserServiceConnection? = null

    /** 已连接的承载服务接口。 */
    @Volatile
    private var service: IDisplayHost? = null

    private val _lastError = MutableStateFlow<String?>(null)

    /** 最近一次绑定失败的原因，成功绑定后清空；供设置页与调试页展示。 */
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /**
     * 创建虚拟屏。
     *
     * @param surface 画面输出目标
     * @param width 逻辑宽度
     * @param height 逻辑高度
     * @param dpi 屏幕密度
     * @return 屏号，失败返回 [INVALID_DISPLAY]
     * @author Joker.X
     */
    suspend fun createDisplay(surface: Surface, width: Int, height: Int, dpi: Int): Int {
        val host = await() ?: return INVALID_DISPLAY
        val packageName = AppRuntimeContext.application.packageName
        return runCatching { host.createDisplay(surface, width, height, dpi, packageName) }
            .onFailure { AppLogger.d("创建虚拟屏失败", it) }
            .getOrDefault(INVALID_DISPLAY)
    }

    /**
     * 确保用户服务已连接。
     *
     * @return 已连接时为 true
     * @author Joker.X
     */
    suspend fun ensureBound(): Boolean = await() != null

    /**
     * 当前是否已连接。
     *
     * @return 已连接时为 true
     * @author Joker.X
     */
    fun isConnected(): Boolean = service != null

    /**
     * 释放虚拟屏。
     *
     * @param displayId 屏号
     * @author Joker.X
     */
    suspend fun releaseDisplay(displayId: Int) {
        if (displayId == INVALID_DISPLAY) return
        val host = service ?: return
        runCatching { host.releaseDisplay(displayId) }
            .onFailure { AppLogger.d("释放虚拟屏失败", it) }
    }

    /**
     * 把应用启动到指定虚拟屏。
     *
     * @param displayId 屏号
     * @param packageName 目标应用包名
     * @return 启动结果，取值见 START_*
     * @author Joker.X
     */
    suspend fun startApp(displayId: Int, packageName: String): Int {
        val host = await() ?: return START_FAILED
        return runCatching { host.startApp(displayId, packageName) }
            .onFailure { AppLogger.d("启动应用到虚拟屏失败", it) }
            .getOrDefault(START_FAILED)
    }

    /**
     * 向虚拟屏注入一笔触摸。
     *
     * @param displayId 屏号
     * @param xs 各点横坐标
     * @param ys 各点纵坐标
     * @param times 各点相对按下的毫秒偏移
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun injectStroke(
        displayId: Int,
        xs: IntArray,
        ys: IntArray,
        times: LongArray,
    ): Boolean {
        val host = service ?: return false
        return runCatching { host.injectStroke(displayId, xs, ys, times) }
            .onFailure { AppLogger.d("虚拟屏触摸注入失败", it) }
            .getOrDefault(false)
    }

    /**
     * 向虚拟屏注入一次按键。
     *
     * @param displayId 屏号
     * @param keyCode 按键码
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun injectKey(displayId: Int, keyCode: Int, metaState: Int = 0): Boolean {
        val host = service ?: return false
        return runCatching { host.injectKey(displayId, keyCode, metaState) }
            .onFailure { AppLogger.d("虚拟屏按键注入失败", it) }
            .getOrDefault(false)
    }

    /**
     * 释放全部虚拟屏并断开用户服务。
     *
     * 任务结束或特权断开时调用；用户服务随最后一个连接关闭而退出，
     * 其上运行的应用一并结束。
     *
     * @author Joker.X
     */
    suspend fun release() {
        val host = service
        runCatching { host?.releaseAll() }.onFailure { AppLogger.d("释放全部虚拟屏失败", it) }
        service = null
        _lastError.value = null
        val current = connection
        connection = null
        runCatching { current?.unbind() }.onFailure { AppLogger.d("断开显示服务失败", it) }
    }

    /**
     * 确保用户服务已连接。
     *
     * @return 已连接的服务接口，特权不可用或拉起失败时为 null
     * @author Joker.X
     */
    private suspend fun await(): IDisplayHost? {
        service?.let { return it }
        return bindMutex.withLock {
            service?.let { return@withLock it }
            val bound = runCatching { Privilege.bindUserService(SPEC, daemon = false) }
                .onFailure {
                    AppLogger.d("拉起显示服务失败", it)
                    _lastError.value = "拉起显示服务失败：${it.message ?: it.javaClass.simpleName}"
                }
                .getOrNull() ?: return@withLock null
            val host = runCatching { IDisplayHost.Stub.asInterface(bound.binder) }
                .onFailure {
                    AppLogger.d("解析显示服务失败", it)
                    _lastError.value = "解析显示服务失败：${it.message ?: it.javaClass.simpleName}"
                }
                .getOrNull()
            if (host == null) {
                runCatching { bound.unbind() }
                return@withLock null
            }
            connection = bound
            service = host
            _lastError.value = null
            host
        }
    }

    /** 用户服务描述：以 shell 身份在独立进程运行，随最后一个连接关闭而销毁。 */
    private val SPEC = PrivilegeUserServiceSpec(
        serviceClassName = DisplayHostService::class.java.name,
        tag = "display-host",
        process = PrivilegeUserServiceProcess.SHELL,
    )
}
