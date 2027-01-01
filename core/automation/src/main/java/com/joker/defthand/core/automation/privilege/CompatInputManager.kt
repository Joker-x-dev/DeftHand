package com.joker.defthand.core.automation.privilege

import android.os.Build
import android.content.Context
import android.hardware.input.IInputManager
import android.hardware.input.InputManagerHidden
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import com.joker.defthand.core.foundation.util.log.AppLogger
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权输入注入。
 *
 * 自动化模式下点击与滑动不经过无障碍手势，而是由特权服务直接把输入事件交给系统，
 * 因此不会触发无障碍限制，也不会在屏幕上留下触摸轨迹。
 *
 * Android 12 起系统输入服务提供了 `tap` / `swipe` / `keyevent` shell 命令，
 * 低版本回退到基于 `IInputManager` 的事件注入。
 *
 * @author Joker.X
 */
class CompatInputManager {

    /** 系统输入管理 Binder。 */
    val value: IInputManager = IInputManager.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.INPUT_SERVICE)) {
            "无法获取 input 系统服务"
        },
    )

    private val legacy = LegacyInputInjector(value)

    /**
     * 注入一次点击。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param duration 按压时长，0 表示单击
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun tap(x: Float, y: Float, duration: Long = 0): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (duration > 0) {
            swipe(x, y, x, y, duration)
        } else {
            value.asBinder().shellCommand("tap", x.toString(), y.toString()).ok
        }
    } else {
        legacy.tap(x, y, duration)
    }

    /**
     * 注入一次滑动。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param duration 滑动时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            value.asBinder().shellCommand(
                "swipe",
                x1.toString(),
                y1.toString(),
                x2.toString(),
                y2.toString(),
                duration.toString(),
            ).ok
        } else {
            legacy.swipe(x1, y1, x2, y2, duration)
        }

    /**
     * 注入一次按键。
     *
     * @param keyCode 按键码
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun keyevent(keyCode: Int): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        value.asBinder().shellCommand("keyevent", keyCode.toString()).ok
    } else {
        legacy.keyevent(keyCode)
    }
}

/**
 * Android 8 至 11 的输入注入兼容实现。
 *
 * 参考 `cmds/input` 的 Input.java：手动构造并注入按下/移动/抬起事件。
 *
 * @param value 系统输入管理 Binder
 * @author Joker.X
 */
private class LegacyInputInjector(private val value: IInputManager) {

    companion object {
        private const val DEFAULT_DEVICE_ID = 0
        private const val DEFAULT_SIZE = 1.0f
        private const val DEFAULT_META_STATE = 0
        private const val DEFAULT_PRECISION_X = 1.0f
        private const val DEFAULT_PRECISION_Y = 1.0f
        private const val DEFAULT_EDGE_FLAGS = 0
    }

    /**
     * 注入点击。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param duration 按压时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun tap(x: Float, y: Float, duration: Long): Boolean = if (duration > 0) {
        swipe(x, y, x, y, duration)
    } else {
        sendTap(x, y)
    }

    /**
     * 注入滑动。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param duration 滑动时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long): Boolean {
        val safeDuration = if (duration < 0) 300L else duration
        val downTime = SystemClock.uptimeMillis()
        var success = injectMotionEvent(
            inputSource = InputDevice.SOURCE_TOUCHSCREEN,
            action = MotionEvent.ACTION_DOWN,
            downTime = downTime,
            eventTime = downTime,
            x = x1,
            y = y1,
            pressure = 1.0f,
        )
        var now = SystemClock.uptimeMillis()
        val endTime = downTime + safeDuration
        while (now < endTime) {
            val elapsedTime = now - downTime
            val alpha = elapsedTime.toFloat() / safeDuration
            success = injectMotionEvent(
                inputSource = InputDevice.SOURCE_TOUCHSCREEN,
                action = MotionEvent.ACTION_MOVE,
                downTime = downTime,
                eventTime = now,
                x = lerp(x1, x2, alpha),
                y = lerp(y1, y2, alpha),
                pressure = 1.0f,
            ) && success
            now = SystemClock.uptimeMillis()
        }
        return injectMotionEvent(
            inputSource = InputDevice.SOURCE_TOUCHSCREEN,
            action = MotionEvent.ACTION_UP,
            downTime = downTime,
            eventTime = now,
            x = x2,
            y = y2,
            pressure = 0.0f,
        ) && success
    }

    /**
     * 注入按键。
     *
     * @param keyCode 按键码
     * @return 注入成功时为 true
     * @author Joker.X
     */
    fun keyevent(keyCode: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val event = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_DOWN,
            keyCode,
            0,
            0,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            0,
            InputDevice.SOURCE_KEYBOARD,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            event.toHidden.setDisplayId(Display.INVALID_DISPLAY)
        }
        val downSuccess = injectInputEvent(event)
        val upSuccess = injectInputEvent(KeyEvent.changeAction(event, KeyEvent.ACTION_UP))
        return downSuccess && upSuccess
    }

    /**
     * 注入一次点按的按下与抬起。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun sendTap(x: Float, y: Float): Boolean {
        val now = SystemClock.uptimeMillis()
        val downSuccess = injectMotionEvent(
            inputSource = InputDevice.SOURCE_TOUCHSCREEN,
            action = MotionEvent.ACTION_DOWN,
            downTime = now,
            eventTime = now,
            x = x,
            y = y,
            pressure = 1.0f,
        )
        val upSuccess = injectMotionEvent(
            inputSource = InputDevice.SOURCE_TOUCHSCREEN,
            action = MotionEvent.ACTION_UP,
            downTime = now,
            eventTime = now,
            x = x,
            y = y,
            pressure = 0.0f,
        )
        return downSuccess && upSuccess
    }

    /**
     * 构造并注入触摸事件。
     *
     * @param inputSource 输入源
     * @param action 事件动作
     * @param downTime 按下时间
     * @param eventTime 事件时间
     * @param x 横坐标
     * @param y 纵坐标
     * @param pressure 压力值
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun injectMotionEvent(
        inputSource: Int,
        action: Int,
        downTime: Long,
        eventTime: Long,
        x: Float,
        y: Float,
        pressure: Float,
    ): Boolean {
        val event = MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            x,
            y,
            pressure,
            DEFAULT_SIZE,
            DEFAULT_META_STATE,
            DEFAULT_PRECISION_X,
            DEFAULT_PRECISION_Y,
            getInputDeviceId(inputSource),
            DEFAULT_EDGE_FLAGS,
        )
        return try {
            event.source = inputSource
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var displayId = Display.INVALID_DISPLAY
                if ((inputSource and InputDevice.SOURCE_CLASS_POINTER) != 0) {
                    displayId = Display.DEFAULT_DISPLAY
                }
                event.toHidden.setDisplayId(displayId)
            }
            injectInputEvent(event)
        } finally {
            event.recycle()
        }
    }

    /**
     * 注入输入事件。
     *
     * @param event 输入事件
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun injectInputEvent(event: InputEvent): Boolean {
        return try {
            value.injectInputEvent(
                event,
                InputManagerHidden.INJECT_INPUT_EVENT_MODE_WAIT_FOR_FINISH,
            )
        } catch (e: Throwable) {
            AppLogger.d("输入事件注入失败", e)
            false
        }
    }

    /**
     * 查找支持该输入源的设备 ID。
     *
     * @param inputSource 输入源
     * @return 设备 ID
     * @author Joker.X
     */
    private fun getInputDeviceId(inputSource: Int): Int {
        for (deviceId in InputDevice.getDeviceIds()) {
            val inputDevice = InputDevice.getDevice(deviceId) ?: continue
            if (inputDevice.supportsSource(inputSource)) return deviceId
        }
        return DEFAULT_DEVICE_ID
    }

    /**
     * 线性插值。
     *
     * @param a 起点
     * @param b 终点
     * @param alpha 插值比例
     * @return 插值结果
     * @author Joker.X
     */
    private fun lerp(a: Float, b: Float, alpha: Float): Float = (b - a) * alpha + a
}
