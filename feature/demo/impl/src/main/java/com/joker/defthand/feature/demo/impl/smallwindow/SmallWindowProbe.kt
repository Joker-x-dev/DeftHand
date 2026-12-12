package com.joker.defthand.feature.demo.impl.smallwindow

import android.util.Log
import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.automation.display.DisplayHost
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.feature.ai.impl.runtime.action.AiActionMarker
import com.joker.defthand.feature.ai.impl.runtime.action.AiActionMarkerBus
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.service.AiPipWindowService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 小窗链路自检。
 *
 * 直接复用生产的 [AiDisplaySession] 与 [AiPipWindowService]，按
 * 「绑定特权服务 → 建虚拟屏 → 启动应用到该屏 → 拉起悬浮窗 → 收帧 → 注入」逐步执行；
 * 每一步都写日志，失败时保留原始异常，便于定位卡在哪一环。
 *
 * @author Joker.X
 */
object SmallWindowProbe {

    private const val TAG = "SmallWindowProbe"

    /** 日志上限。 */
    private const val MAX_LOGS = 200

    /** ADB 连接端口，与 `adb tcpip` 暴露的端口一致。 */
    private const val ADB_PORT = 5555

    /** 等待画面的轮询次数。 */
    private const val FRAME_WAIT_ROUNDS = 30

    private val _logs = MutableStateFlow<List<String>>(emptyList())

    /** 自检日志。 */
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _displayId = MutableStateFlow(-1)

    /** 当前虚拟屏屏号。 */
    val displayId: StateFlow<Int> = _displayId.asStateFlow()

    private val _running = MutableStateFlow(false)

    /** 是否正在自检。 */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /**
     * 清空日志。
     *
     * @author Joker.X
     */
    fun clear() {
        _logs.value = emptyList()
    }

    /**
     * 追加日志。
     *
     * @param message 日志内容
     * @author Joker.X
     */
    fun log(message: String) {
        Log.d(TAG, message)
        _logs.value = (_logs.value + message).takeLast(MAX_LOGS)
    }

    /**
     * 向小窗发送一个模拟动作落点。
     *
     * 用于在没有真实任务时验证小窗内的点击反馈绘制与坐标映射；
     * 落点坐标取目标屏中心附近，滑动则给出两个点。
     *
     * @param kind 动作类型，取「点击」「滑动」「输入」
     * @author Joker.X
     */
    fun emitMockMark(kind: String) {
        val width = AiDisplaySession.displayWidth.coerceAtLeast(1)
        val height = AiDisplaySession.displayHeight.coerceAtLeast(1)
        val centerX = width / 2f
        val centerY = height / 2f
        val points = if (kind == "滑动") {
            listOf(
                Offset(centerX, centerY + height / 6f),
                Offset(centerX, centerY - height / 6f),
            )
        } else {
            listOf(Offset(centerX, centerY))
        }
        AiActionMarkerBus.emit(AiActionMarker(points = points, label = "", kind = kind))
        log("已发送模拟落点：$kind")
    }

    /**
     * 执行完整自检。
     *
     * @param targetPackage 启动到虚拟屏的应用包名
     * @author Joker.X
     */
    suspend fun runSelfTest(targetPackage: String) {
        if (_running.value) return
        _running.value = true
        clear()
        try {
            log("SDK=${android.os.Build.VERSION.SDK_INT} 包名=${com.joker.defthand.core.foundation.context.AppRuntimeContext.application.packageName}")
            if (!stepBind()) return
            if (!stepCreateDisplay()) return
            stepStartApp(targetPackage)
            stepShowWindow()
            stepWaitFrames()
            stepInjectKey()
            log("自检结束：屏号=${_displayId.value}")
        } finally {
            _running.value = false
        }
    }

    /**
     * 绑定特权显示服务，必要时先用 Root / ADB 通道拉起特权进程。
     *
     * @return 绑定成功时为 true
     * @author Joker.X
     */
    private suspend fun stepBind(): Boolean {
        if (runCatching { DisplayHost.ensureBound() }.getOrDefault(false)) {
            log("绑定成功：特权显示服务已连接")
            return true
        }
        log("首次绑定失败：${DisplayHost.lastError.value ?: "未知原因"}")
        val rootStart = runCatching { PrivilegeState.startByRoot() }.getOrElse { Result.failure(it) }
        if (rootStart.isFailure) {
            log("Root 拉起失败：${rootStart.exceptionOrNull()?.message ?: "未知原因"}")
            log("尝试通过 ADB 通道（127.0.0.1:$ADB_PORT）拉起特权服务…")
            val adbStart = runCatching { PrivilegeState.startByAdb(ADB_PORT) }
                .getOrElse { Result.failure(it) }
            if (adbStart.isFailure) {
                log("ADB 拉起失败：${adbStart.exceptionOrNull()?.message ?: "未知原因"}")
                return false
            }
        }
        val bound = runCatching { DisplayHost.ensureBound() }.getOrDefault(false)
        if (!bound) {
            log("重新绑定失败：${DisplayHost.lastError.value ?: "未知原因"}")
            return false
        }
        log("绑定成功：特权显示服务已连接")
        return true
    }

    /**
     * 建立虚拟屏。
     *
     * @return 建屏成功时为 true
     * @author Joker.X
     */
    private suspend fun stepCreateDisplay(): Boolean {
        val created = runCatching { AiDisplaySession.acquire() }.getOrDefault(false)
        if (!created) {
            log("建屏失败：${DisplayHost.lastError.value ?: "详见日志"}")
            return false
        }
        _displayId.value = AiDisplaySession.currentDisplayId
        log("建屏成功：display=${_displayId.value}")
        return true
    }

    /**
     * 把目标应用启动到虚拟屏。
     *
     * @param packageName 目标应用包名
     * @author Joker.X
     */
    private suspend fun stepStartApp(packageName: String) {
        val ok = runCatching { AiDisplaySession.startApp(packageName) }.getOrDefault(false)
        log("启动 $packageName：$ok")
    }

    /**
     * 拉起悬浮窗。
     *
     * @author Joker.X
     */
    private fun stepShowWindow() {
        AiPipWindowService.start()
        log("已请求拉起悬浮小窗")
    }

    /**
     * 等待画面帧并统计。
     *
     * @author Joker.X
     */
    private suspend fun stepWaitFrames() {
        var frames = 0
        repeat(FRAME_WAIT_ROUNDS) {
            delay(200L)
            if (AiDisplaySession.frames.value != null) frames++
        }
        log("等待 ${FRAME_WAIT_ROUNDS * 200} ms，有效预览帧=$frames")
    }

    /**
     * 向虚拟屏注入一次返回键。
     *
     * @author Joker.X
     */
    private suspend fun stepInjectKey() {
        val ok = runCatching { AiDisplaySession.back() }.getOrDefault(false)
        log("注入返回键：$ok")
    }

    /**
     * 释放会话与悬浮窗。
     *
     * @author Joker.X
     */
    suspend fun release() {
        AiPipWindowService.stop()
        runCatching { AiDisplaySession.release() }
        _displayId.value = -1
        log("已释放小窗与会话")
    }
}
