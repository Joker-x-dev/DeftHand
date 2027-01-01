package com.joker.defthand.feature.voicecontrol.impl.runtime.action

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.Display
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.A11yTextInput
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import org.json.JSONObject

/**
 * 语音操控动作回执。
 *
 * @param method 协议动作名
 * @param success 是否执行成功
 * @author Joker.X
 */
internal data class VoiceControlActionOutcome(
    val method: String,
    val success: Boolean,
)

/**
 * 语音操控动作执行器。
 *
 * 把 Joyride 协议动作转换为本机无障碍手势、特权输入与文本写入，
 * 坐标以当前画面宽度与高度为基准，并在派发前校验窗口代次与手势阶段。
 * 每次成功动作在本地结果确定后输出动作反馈，不等待远端回执。
 *
 * @param displayId 当前目标显示标识
 * @param generation 当前窗口代次
 * @param frameWidth 当前画面宽度，用于坐标缩放
 * @param frameHeight 当前画面高度，用于坐标缩放
 * @param targetWidth 当前目标屏像素宽度
 * @param targetHeight 当前目标屏像素高度
 * @param onFeedback 成功动作的反馈回调，参数为动作类型与画面坐标点列
 * @author Joker.X
 */
internal class VoiceControlActionDriver(
    private val displayId: () -> Int,
    private val generation: () -> Long,
    private val frameWidth: () -> Int,
    private val frameHeight: () -> Int,
    private val targetWidth: () -> Int,
    private val targetHeight: () -> Int,
    private val onFeedback: (kind: VoiceControlFeedbackKind, points: List<Pair<Float, Float>>) -> Unit,
) : AutoCloseable {

    /** 排除未确认身份和正在断开的高级连接。 */
    private val authorizedPrivilege
        get() = privilegeContextFlow.value?.takeIf { CapabilityState.isGranted(Capability.PRIVILEGE) }

    /** 主线程处理器，手势派发与回调在该线程执行。 */
    private val main = Handler(Looper.getMainLooper())

    /** 当前按住的手势触点。 */
    private var held: HeldTouch? = null

    /** 最近处理的手势标识，用于拒绝过期取消。 */
    private var lastGestureId = 0L

    /** 最近一次动作落点，用于文本输入的反馈位置。 */
    private var lastPoint: Pair<Float, Float>? = null

    /** 是否已关闭。 */
    @Volatile
    private var closed = false

    /** 按住手势状态。 */
    private inner class HeldTouch(
        val id: Long,
        var x: Float,
        var y: Float,
    ) {
        /** 当前延续手势。 */
        var stroke: GestureDescription.StrokeDescription =
            GestureDescription.StrokeDescription(pathAt(x, y), 0, 16, true)

        /** 是否等待手势完成回调。 */
        var pending = false

        /** 是否已取消。 */
        var cancelled = false

        /** 超过最大按住时长后自动取消。 */
        val expiry: Runnable = Runnable { if (held === this) cancelGesture(id) }

        /** 发送当前手势段。 */
        fun send(done: (Boolean) -> Unit) {
            pending = true
            dispatch(stroke) { ok ->
                pending = false
                if (!ok) clear()
                if (cancelled && ok) release {}
                done(ok && !cancelled)
            }
        }

        /** 清理按住状态与超时任务。 */
        fun clear() {
            main.removeCallbacks(expiry)
            if (held === this) held = null
        }

        /** 发送抬起手势，延续同一指针。 */
        fun release(done: (Boolean) -> Unit) {
            clear()
            dispatch(stroke.continueStroke(pathAt(x, y), 0, 1, false), done)
        }
    }

    /**
     * 在画面坐标缩放后校验并派发一个协议动作。
     *
     * @param method 协议动作名
     * @param params 动作参数
     * @return 执行结果
     */
    suspend fun dispatch(method: String, params: JSONObject): VoiceControlActionOutcome {
        if (closed) return VoiceControlActionOutcome(method, false)
        return withContext(Dispatchers.Main) {
            runCatching {
                if (method == "drag" && params.optString("phase") == "cancel") {
                    cancelGesture(params.optLong("gesture_id", -1))
                    true
                } else {
                    val width = frameWidth()
                    val height = frameHeight()
                    val inputWindow = params.optLong("input_window", -1)
                    if (width <= 0 || height <= 0 || inputWindow != generation() || displayId() < 0) {
                        false
                    } else if (method == "press_key" || method == "type_text") {
                        perform(method, params, width, height)
                    } else {
                        perform(method, params, width, height)
                    }
                }
            }.getOrDefault(false)
        }.let { success ->
            if (success && method != "skydive_cursor" && method != "skydive_label" &&
                method != "skydive_ink" && method != "skydive_scroll" &&
                !(method == "drag" && params.optString("phase") == "cancel")) {
                emitFeedback(method, params)
            }
            VoiceControlActionOutcome(method, success)
        }
    }

    /** 执行具体动作。 */
    private suspend fun perform(
        method: String,
        params: JSONObject,
        width: Int,
        height: Int,
    ): Boolean = when (method) {
        "skydive_cursor" -> true
        "click" -> {
            val point = scalePoint(params.optInt("x", -1), params.optInt("y", -1), width, height)
                ?: return false
            val duration = if (params.optString("mouse_button") == "right") 600L else 45L
            tapAt(point.first, point.second, duration)
        }

        "long_press" -> {
            val point = scalePoint(params.optInt("x", -1), params.optInt("y", -1), width, height)
                ?: return false
            tapAt(point.first, point.second, 500L)
        }

        "drag" -> applyDrag(params, width, height)
        "type_text" -> A11yTextInput.input(params.optString("text"))
        "press_key" -> applyKey(params.optString("key"))
        "skydive_label", "skydive_ink" -> true
        "skydive_scroll" -> applyScroll(params, width, height)
        else -> false
    }

    /** 派发点击或长按手势。 */
    private suspend fun tapAt(x: Float, y: Float, duration: Long): Boolean {
        val targetDisplay = displayId()
        val context = authorizedPrivilege
        if (targetDisplay == Display.DEFAULT_DISPLAY && context != null) {
            return context.tap(x, y, duration)
        }
        val stroke = GestureDescription.StrokeDescription(pathAt(x, y), 0, duration.coerceAtLeast(1L))
        return dispatchGesture(stroke)
    }

    /** 按协议阶段处理拖动手势。 */
    private suspend fun applyDrag(params: JSONObject, width: Int, height: Int): Boolean {
        val phase = params.optString("phase")
        val id = params.optLong("gesture_id", -1)
        val touch = held
        if (touch != null && (touch.pending || touch.cancelled || id != touch.id || id <= 0 ||
                (phase != "move" && phase != "up"))) {
            return false
        }
        if (phase == "down" && id <= lastGestureId) return false
        return when (phase) {
            "down" -> {
                val point = scalePoint(
                    params.optInt("x", params.optInt("from_x", -1)),
                    params.optInt("y", params.optInt("from_y", -1)),
                    width,
                    height,
                ) ?: return false
                lastGestureId = id
                val next = HeldTouch(id, point.first, point.second)
                held = next
                main.postDelayed(next.expiry, HOLD_LIMIT_MS)
                suspendDispatch { done -> next.send(done) }
            }

            "move" -> {
                if (touch == null) return false
                val point = scalePoint(
                    params.optInt("x", params.optInt("from_x", -1)),
                    params.optInt("y", params.optInt("from_y", -1)),
                    width,
                    height,
                ) ?: return false
                if (point.first == touch.x && point.second == touch.y) return true
                val path = pathAt(touch.x, touch.y).apply { lineTo(point.first, point.second) }
                touch.stroke = touch.stroke.continueStroke(path, 0, 32, true)
                touch.x = point.first
                touch.y = point.second
                suspendDispatch { done -> touch.send(done) }
            }

            "up" -> {
                val point = scalePoint(
                    params.optInt("x", params.optInt("from_x", -1)),
                    params.optInt("y", params.optInt("from_y", -1)),
                    width,
                    height,
                ) ?: return false
                if (touch == null || touch.x != point.first || touch.y != point.second) return false
                suspendDispatch { done -> touch.release(done) }
            }

            "" -> {
                val from = scalePoint(
                    params.optInt("from_x", -1),
                    params.optInt("from_y", -1),
                    width,
                    height,
                ) ?: return false
                val to = scalePoint(
                    params.optInt("to_x", -1),
                    params.optInt("to_y", -1),
                    width,
                    height,
                ) ?: return false
                val path = pathAt(from.first, from.second).apply { lineTo(to.first, to.second) }
                dispatchGesture(GestureDescription.StrokeDescription(path, 0, 200L))
            }

            else -> false
        }
    }

    /** 处理滚动动作，优先使用特权滚动，否则转换为滑动。 */
    private suspend fun applyScroll(params: JSONObject, width: Int, height: Int): Boolean {
        val point = scalePoint(params.optInt("x", -1), params.optInt("y", -1), width, height)
            ?: return false
        val dx = params.optInt("dx", 0)
        val dy = params.optInt("dy", 0)
        if (dx == 0 && dy == 0) return false
        val fromX = (point.first - dx).coerceIn(0f, width - 1f)
        val fromY = (point.second - dy).coerceIn(0f, height - 1f)
        val context = authorizedPrivilege
        if (displayId() == Display.DEFAULT_DISPLAY && context != null) {
            return context.swipe(point.first, point.second, fromX, fromY, 200L)
        }
        val path = pathAt(point.first, point.second).apply { lineTo(fromX, fromY) }
        return dispatchGesture(GestureDescription.StrokeDescription(path, 0, 200L))
    }

    /** 处理按键动作，返回键映射系统返回，其余按键使用特权按键。 */
    private suspend fun applyKey(key: String): Boolean {
        val normalized = key.lowercase()
        return when (normalized) {
            "back", "esc", "escape", "browser_back", "browserback", "alt+left" ->
                if (displayId() == Display.DEFAULT_DISPLAY) {
                    A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                } else {
                    authorizedPrivilege?.keyevent(android.view.KeyEvent.KEYCODE_BACK) ?: false
                }

            else -> {
                val keyCode = keyCodeOf(normalized) ?: return false
                authorizedPrivilege?.keyevent(keyCode) ?: false
            }
        }
    }

    /** 把常见字母数字键名映射为 Android 键码。 */
    private fun keyCodeOf(key: String): Int? {
        if (key.length == 1) {
            val char = key[0]
            return when {
                char in 'a'..'z' ->android.view.KeyEvent.KEYCODE_A + (char - 'a')
                char in '0'..'9' -> android.view.KeyEvent.KEYCODE_0 + (char - '0')
                char == ' ' -> android.view.KeyEvent.KEYCODE_SPACE
                else -> null
            }
        }
        return when (key) {
            "enter", "return" -> android.view.KeyEvent.KEYCODE_ENTER
            "space" -> android.view.KeyEvent.KEYCODE_SPACE
            "tab" -> android.view.KeyEvent.KEYCODE_TAB
            "delete", "backspace" -> android.view.KeyEvent.KEYCODE_DEL
            "forward_delete" -> android.view.KeyEvent.KEYCODE_FORWARD_DEL
            "home" -> android.view.KeyEvent.KEYCODE_HOME
            "search" -> android.view.KeyEvent.KEYCODE_SEARCH
            else -> null
        }
    }

    /** 取消当前按住手势。 */
    private fun cancelGesture(id: Long) {
        if (id >= 0L) {
            if (id < lastGestureId) return
            lastGestureId = id
        }
        val touch = held ?: return
        if (touch.cancelled) return
        touch.cancelled = true
        main.removeCallbacks(touch.expiry)
        if (!touch.pending) touch.release {}
    }

    /** 把画面坐标缩放到目标屏坐标并校验边界。 */
    private fun scalePoint(x: Int, y: Int, width: Int, height: Int): Pair<Float, Float>? {
        if (x < 0 || y < 0 || x >= width || y >= height) return null
        val sx = targetWidth().toFloat() / width
        val sy = targetHeight().toFloat() / height
        return (x * sx to y * sy).also { lastPoint = it }
    }

    /** 派发点击手势并等待结果。 */
    private suspend fun dispatchGesture(stroke: GestureDescription.StrokeDescription): Boolean =
        suspendDispatch { done -> dispatch(stroke, done) }

    /** 在挂起函数里等待手势回调。 */
    private suspend fun suspendDispatch(block: ((Boolean) -> Unit) -> Unit): Boolean =
        suspendCancellableCoroutine { continuation ->
            block { success -> if (continuation.isActive) continuation.resume(success) }
        }

    /** 派发单个手势并回调结果。 */
    private fun dispatch(
        stroke: GestureDescription.StrokeDescription,
        done: (Boolean) -> Unit,
    ) {
        if (closed) return done(false)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val targetDisplay = displayId()
        if (targetDisplay != Display.DEFAULT_DISPLAY) {
            // 虚拟屏手势由目标注入器接管，当前执行器仅负责主屏手势。
            done(false)
            return
        }
        // 无障碍手势回调不保证到达，派发结果以系统是否接受为准。
        val accepted = runCatching { A11yRuntime.dispatchGesture(gesture) }.getOrDefault(false)
        main.post { done(accepted) }
    }

    /** 输出成功动作的反馈标记。 */
    private fun emitFeedback(method: String, params: JSONObject) {
        val width = frameWidth()
        val height = frameHeight()
        if (width <= 0 || height <= 0) return
        when (method) {
            "click", "long_press" -> {
                val point = scalePoint(params.optInt("x", -1), params.optInt("y", -1), width, height) ?: return
                onFeedback(VoiceControlFeedbackKind.CLICK, listOf(point))
            }

            "drag" -> {
                val phase = params.optString("phase")
                if (phase == "" ) {
                    val from = scalePoint(
                        params.optInt("from_x", -1), params.optInt("from_y", -1), width, height,
                    ) ?: return
                    val to = scalePoint(
                        params.optInt("to_x", -1), params.optInt("to_y", -1), width, height,
                    ) ?: return
                    onFeedback(VoiceControlFeedbackKind.SWIPE, listOf(from, to))
                }
            }

            "type_text" -> {
                lastPoint?.let { point -> onFeedback(VoiceControlFeedbackKind.INPUT, listOf(point)) }
            }
        }
    }

    /** 关闭执行器并取消未完成手势。 */
    override fun close() {
        closed = true
        main.post {
            held?.let { touch ->
                touch.cancelled = true
                main.removeCallbacks(touch.expiry)
                if (!touch.pending) touch.release {}
            }
        }
    }

    private companion object {
        /** 按住手势最大延续时长。 */
        const val HOLD_LIMIT_MS = 10_000L

        /** 构造单点路径。 */
        fun pathAt(x: Float, y: Float): Path = Path().apply { moveTo(x, y) }
    }
}

/**
 * 语音操控动作反馈类型。
 *
 * @author Joker.X
 */
internal enum class VoiceControlFeedbackKind {
    /** 点击或长按。 */
    CLICK,
    /** 滑动。 */
    SWIPE,
    /** 文本输入。 */
    INPUT,
    /** 连点。 */
    BURST,
}
