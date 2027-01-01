package com.joker.defthand.feature.record.impl.service

import android.os.Build
import android.content.Context
import android.graphics.PointF
import android.hardware.input.IInputManager
import android.hardware.input.InputManagerHidden
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import com.joker.defthand.core.automation.privilege.toHidden
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import priv.kit.core.Privilege
import priv.kit.core.binder.PrivilegeBinderWrapper
import priv.kit.core.command.PrivilegeCommand

/** 特权 shell 的 input 可执行文件路径。 */
private const val INPUT_BINARY = "/system/bin/input"

/** 降级滑动命令的超时时间。 */
private const val SHELL_INPUT_TIMEOUT_MILLIS = 20_000L

/** 单次注入的最长时长，避免异常录制数据导致回放长时间阻塞。 */
private const val MAX_INJECT_DURATION_MILLIS = 10_000L

/**
 * 录制回放的触摸注入。
 *
 * 回放不经过无障碍手势，而是由特权服务（Root 或 Shizuku）把输入事件直接交给系统：
 * 默认按采样点逐个注入按下、移动与抬起事件，因此弧线、圆圈等自由轨迹可以还原，
 * 且不受无障碍整段单指下发的限制；事件注入不可用时降级为特权 shell 的直线滑动。
 *
 * 逐事件注入会按手势时长阻塞，调用方必须放在 IO 线程执行。
 *
 * @author Joker.X
 */
object RecordTouchInjector {

    /** 未匹配到触摸设备时使用默认设备号。 */
    private const val DEFAULT_DEVICE_ID = 0

    private const val DEFAULT_SIZE = 1.0f
    private const val DEFAULT_META_STATE = 0
    private const val DEFAULT_PRECISION = 1.0f
    private const val DEFAULT_EDGE_FLAGS = 0

    /** 系统触摸设备号，用于让注入事件带有正确的设备来源。 */
    private val touchDeviceId: Int by lazy {
        for (deviceId in InputDevice.getDeviceIds()) {
            val device = InputDevice.getDevice(deviceId) ?: continue
            if (device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)) return@lazy deviceId
        }
        DEFAULT_DEVICE_ID
    }

    /**
     * 按采样点注入一条路径。
     *
     * 单点表示点击或长按；多点按顺序注入移动事件并按总时长均匀分配触发时刻。
     * 仅未取得输入服务时允许调用 [swipeLinear]，避免重复执行部分完成的手势。
     *
     * 等待使用可取消的延迟，取消或发生异常时同样会补发抬起事件，避免系统残留按下状态。
     *
     * @param points 屏幕坐标下的路径采样点
     * @param duration 从起点到终点的总时长
     * @return 成功为 true，已尝试但失败为 false，未取得输入服务为 null
     * @author Joker.X
     */
    suspend fun injectPath(points: List<PointF>, duration: Long): Boolean? {
        if (points.isEmpty()) return false
        val manager = resolveInputManager() ?: return null
        val safeDuration = duration.coerceIn(1L, MAX_INJECT_DURATION_MILLIS)
        if (points.size == 1) return press(manager, points.first(), safeDuration)
        val downTime = SystemClock.uptimeMillis()
        val first = points.first()
        // 按下事件可能部分送达，失败时禁止重复注入
        if (!injectMotion(manager, MotionEvent.ACTION_DOWN, downTime, downTime, first, 1.0f)) {
            return false
        }
        val segments = points.size - 1
        var success = true
        var reached = first
        try {
            for (index in 1 until points.size) {
                val point = points[index]
                // 按总时长均匀分配采样点的触发时刻，还原手势速度；等待可被取消
                val target = downTime + safeDuration * index / segments
                val wait = target - SystemClock.uptimeMillis()
                if (wait > 0) delay(wait)
                success = injectMotion(
                    manager = manager,
                    action = MotionEvent.ACTION_MOVE,
                    downTime = downTime,
                    eventTime = SystemClock.uptimeMillis(),
                    point = point,
                    pressure = 1.0f,
                ) && success
                reached = point
            }
        } finally {
            // 正常结束、取消或异常都要抬起触点，避免系统残留按下状态
            success = injectMotion(
                manager = manager,
                action = MotionEvent.ACTION_UP,
                downTime = downTime,
                eventTime = SystemClock.uptimeMillis(),
                point = reached,
                pressure = 0.0f,
            ) && success
        }
        return success
    }

    /**
     * 用特权 shell 做直线滑动。
     *
     * shell `input` 只能表达直线，仅在逐事件注入不可用时作为兜底，避免回放整体失败。
     *
     * @param startX 起点横坐标
     * @param startY 起点纵坐标
     * @param endX 终点横坐标
     * @param endY 终点纵坐标
     * @param duration 滑动时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun swipeLinear(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        duration: Long,
    ): Boolean {
        if (!runCatching { Privilege.pingServer() }.getOrDefault(false)) return false
        val command = PrivilegeCommand(
            listOf(
                INPUT_BINARY,
                "swipe",
                startX.toInt().toString(),
                startY.toInt().toString(),
                endX.toInt().toString(),
                endY.toInt().toString(),
                duration.coerceIn(1L, MAX_INJECT_DURATION_MILLIS).toString(),
            ),
        )
        val process = runCatching {
            Privilege.startCommand(command, timeoutMillis = SHELL_INPUT_TIMEOUT_MILLIS)
        }.onFailure { AppLogger.d("启动降级滑动失败", it) }.getOrNull() ?: return false
        return try {
            process.awaitResult().exitCode == 0
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLogger.d("降级滑动执行失败", e)
            false
        } finally {
            runCatching { process.close() }
        }
    }

    /** 单点按下并保持到时长结束，用于点击与长按；取消或异常时补发抬起。 */
    private suspend fun press(manager: IInputManager, point: PointF, duration: Long): Boolean {
        val downTime = SystemClock.uptimeMillis()
        if (!injectMotion(manager, MotionEvent.ACTION_DOWN, downTime, downTime, point, 1.0f)) return false
        var released = false
        try {
            val wait = duration - (SystemClock.uptimeMillis() - downTime)
            if (wait > 0) delay(wait)
        } finally {
            // 正常结束、取消或异常都要抬起触点，避免系统残留按下状态
            released = injectMotion(
                manager = manager,
                action = MotionEvent.ACTION_UP,
                downTime = downTime,
                eventTime = SystemClock.uptimeMillis(),
                point = point,
                pressure = 0.0f,
            )
        }
        return released
    }

    /**
     * 解析特权代理的系统输入服务。
     *
     * 每次注入都重新解析，避免特权服务重连后仍持有失效的 Binder。
     *
     * @return 输入服务，特权服务未连接时为 null
     * @author Joker.X
     */
    private fun resolveInputManager(): IInputManager? = runCatching {
        val binder = PrivilegeBinderWrapper.fromSystemService(Context.INPUT_SERVICE)
        binder?.let { IInputManager.Stub.asInterface(it) }
    }.onFailure { AppLogger.d("获取输入服务失败", it) }.getOrNull()

    /** 构造并注入一个触摸事件。 */
    private fun injectMotion(
        manager: IInputManager,
        action: Int,
        downTime: Long,
        eventTime: Long,
        point: PointF,
        pressure: Float,
    ): Boolean {
        val event = MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            point.x,
            point.y,
            pressure,
            DEFAULT_SIZE,
            DEFAULT_META_STATE,
            DEFAULT_PRECISION,
            DEFAULT_PRECISION,
            touchDeviceId,
            DEFAULT_EDGE_FLAGS,
        )
        return try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var displayId = Display.INVALID_DISPLAY
                if ((event.source and InputDevice.SOURCE_CLASS_POINTER) != 0) {
                    displayId = Display.DEFAULT_DISPLAY
                }
                event.toHidden.setDisplayId(displayId)
            }
            manager.injectInputEvent(
                event,
                InputManagerHidden.INJECT_INPUT_EVENT_MODE_WAIT_FOR_FINISH,
            )
        } catch (e: Throwable) {
            AppLogger.d("录制触摸注入失败", e)
            false
        } finally {
            event.recycle()
        }
    }
}
