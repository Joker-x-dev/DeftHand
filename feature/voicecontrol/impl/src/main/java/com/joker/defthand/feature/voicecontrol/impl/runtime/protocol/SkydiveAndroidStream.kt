package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Android 端 Skydive 画面流与会话输入执行器。
 *
 * 负责画面读取、指针与键盘动作、拖拽手势、标注输出、安全中断及停止清理，
 * 不重放任何已发送的设备输入。
 *
 * @author Joker.X
 */
internal class SkydiveAndroidStream private constructor(
    initialApp: String,
    private val call: suspend (method: String, params: JSONObject) -> Any?,
    private val onFailure: ((Throwable) -> Unit)?,
    private val retainDisplay: Boolean,
    private val onLabel: ((String) -> Unit)?,
    private val timing: SkydiveTiming,
    private val scheduler: SkydiveScheduler,
    private val scope: CoroutineScope,
    private val logger: (String) -> Unit,
) {

    /** 当前作用的应用标识。 */
    private var app: Any? = initialApp

    /** 是否已停止画面流。 */
    @Volatile
    private var stopped: Boolean = false

    /** 停止流程的完成信号，首次停止时创建。 */
    private var stopDeferred: CompletableDeferred<Unit>? = null

    /** 是否正在读取下一帧。 */
    private var reading: Boolean = false

    /** 是否正在执行设备命令。 */
    private var acting: Boolean = false

    /** 当前光标位置。 */
    private var cursor: SkydivePoint? = null

    /** 当前画面元数据。 */
    private var frame: SkydivePicture? = null

    /** 当前画面流标识。 */
    private var streamId: String? = null

    /** 是否在画面中显示光标。 */
    private var showCursor: Boolean = false

    /** 是否为前台应用。 */
    private var foreground: Boolean = false

    /** 是否支持滚轮动作。 */
    private var wheel: Boolean = false

    /** 进行中的拖拽状态。 */
    private var drag: DragState? = null

    /** 进行中的编辑状态。 */
    private var edit: EditState? = null

    /** 进行中的休眠句柄。 */
    private var sleeping: SleepHandle? = null

    /** 修饰键保持超时任务。 */
    private var modifierTimer: SkydiveCancellable? = null

    /** 已按下的虚拟修饰键。 */
    private var modifiers: List<String> = emptyList()

    /** 是否为实时语音会话。 */
    private var liveVoice: Boolean = false

    /** 是否支持标注画布。 */
    private var ink: Boolean = false

    /** 最近执行的命令序号。 */
    private var sequence: Long = -1

    /** 已合并的刷新帧请求。 */
    private var refresh: CompletableDeferred<Any?>? = null

    /** 输入代次，输入动作与窗口变化时递增。 */
    private var inputEpoch: Long = 0

    /** 最近一次合法画面采集时间戳。 */
    private var lastStamp: Long = -1

    /** 是否有待重采样的视频帧请求。 */
    private var resample: Boolean = false

    /** 按采集时间戳索引的可用画面。 */
    private val pictures = LinkedHashMap<Long, SkydivePicture>()

    /** 命令事件状态机。 */
    private lateinit var events: SkydiveCommandEvents

    /**
     * 拖拽手势状态。
     *
     * @property gestureId 手势对应的命令标识
     * @property inputWindow 手势对应的输入窗口
     * @property stamp 手势开始画面时间戳
     * @property timer 手势保持超时任务
     */
    private class DragState(
        val gestureId: Long,
        val inputWindow: Any?,
        val stamp: Long,
        val timer: SkydiveCancellable?,
    )

    /**
     * 编辑输入状态。
     *
     * @property stamp 编辑所在画面时间戳
     * @property picture 编辑所在画面
     * @property replacement 选区或删除状态
     * @property finished 是否已结束编辑序列
     */
    private class EditState(
        val stamp: Long,
        val picture: SkydivePicture,
        val replacement: String?,
        val finished: Boolean,
    )

    /**
     * 可中止的休眠句柄。
     *
     * 保证定时器到期、外部中止与协程取消之间的恢复只执行一次。
     */
    private class SleepHandle {
        /** 是否已被外部中止。 */
        @Volatile
        var aborted: Boolean = false

        /** 休眠结果，true 表示正常到期，false 表示被中止。 */
        val result = CompletableDeferred<Boolean>()

        /** 取消定时任务的回调。 */
        private var cancelTask: (() -> Unit)? = null

        /**
         * 绑定定时任务取消回调。
         * @param cancel 取消定时任务回调
         */
        @Synchronized
        fun bindCancel(cancel: () -> Unit) {
            cancelTask = cancel
        }

        /** 中止休眠并取消定时任务。 */
        fun abort() {
            if (aborted) return
            aborted = true
            val cancel = synchronized(this) {
                val pending = cancelTask
                cancelTask = null
                pending
            }
            cancel?.invoke()
            result.complete(false)
        }
    }

    /**
     * 执行器内部动作参数。
     *
     * @property cursor 动作完成后的光标位置
     * @property method 设备方法名，null 表示仅移动光标
     * @property params 设备方法参数
     */
    private class Op(
        var cursor: SkydivePoint? = null,
        var method: String? = null,
        var params: JSONObject? = null,
    )

    /** 发送设备 RPC 请求，自动补充应用标识。 */
    private suspend fun rpc(method: String, params: JSONObject): Any? {
        val merged = params.copyJson()
        val appValue = app
        when {
            appValue === JsUndefined -> merged.remove("app")
            appValue == null -> merged.put("app", JSONObject.NULL)
            else -> merged.put("app", appValue)
        }
        return call(method, merged)
    }

    /** 校验画面流仍处于活动状态。 */
    private fun active() {
        if (stopped) throw SkydiveException("Stream closed")
    }

    /** 结束进行中的拖拽并取消其超时任务。 */
    private fun endDrag() {
        val current = drag ?: return
        current.timer?.cancel()
        drag = null
    }

    /** 释放虚拟修饰键并取消保持超时任务。 */
    private fun releaseModifiers() {
        modifierTimer?.cancel()
        modifierTimer = null
        modifiers = emptyList()
    }

    /**
     * 停止画面流，首次调用触发停止 RPC，后续调用复用同一完成信号。
     *
     * @param completed 是否由命令正常完成触发
     * @return 停止流程完成信号
     */
    @Synchronized
    fun stopAsync(completed: Boolean = false): CompletableDeferred<Unit> {
        stopDeferred?.let { return it }
        stopped = true
        releaseModifiers()
        sleeping?.abort()
        endDrag()
        val deferred = CompletableDeferred<Unit>()
        stopDeferred = deferred
        val id = streamId
        if (id == null) {
            deferred.complete(Unit)
            return deferred
        }
        val job = scope.launch {
            try {
                val params = JSONObject().put("stream_id", id)
                if (completed && retainDisplay) params.put("retain_display", true)
                rpc("skydive_stop", params)
                deferred.complete(Unit)
            } catch (error: CancellationException) {
                deferred.complete(Unit)
                throw error
            } catch (error: Throwable) {
                deferred.completeExceptionally(error)
            }
        }
        job.invokeOnCompletion { cause ->
            if (!deferred.isCompleted) {
                if (cause == null) deferred.complete(Unit) else deferred.completeExceptionally(cause)
            }
        }
        return deferred
    }

    /**
     * 处理失败：发布失败回调、等待停止完成并重新抛出原始异常。
     *
     * @param error 原始异常
     * @return 不会正常返回
     */
    private suspend fun fail(error: Throwable): Nothing {
        // 先发布失败再释放编码器，避免麦克风读取抢先报告正常关闭
        if (!stopped) onFailure?.invoke(error)
        stopAsync().await()
        throw error
    }

    /**
     * 执行打开流程并初始化窗口状态。
     */
    private suspend fun openInternal() {
        val state = try {
            rpc("skydive_open", JSONObject())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!RETRY_MESSAGE.containsMatchIn(error.message.orEmpty())) throw error
            rpc("skydive_open", JSONObject())
        }
        val stateObject = state as? JSONObject
            ?: throw SkydiveException(DISPLAY_REQUIRED)
        val id = stateObject.raw("stream_id")
        if (id !is String || id.isEmpty()) throw SkydiveException(DISPLAY_REQUIRED)
        app = stateObject.raw("app")
        streamId = id
        showCursor = stateObject.raw("cursor") === true
        foreground = stateObject.raw("foreground") === true
        liveVoice = foreground && stateObject.raw("live_voice") === true
        ink = foreground && stateObject.raw("ink") === true
        wheel = !foreground && stateObject.raw("wheel") === true
    }

    /**
     * 请求关键帧，并发调用合并为同一请求。
     *
     * @return 关键帧请求结果
     */
    suspend fun requestKeyFrame(): Any? {
        active()
        refresh?.let { return it.await() }
        val deferred = CompletableDeferred<Any?>()
        refresh = deferred
        try {
            val result = rpc(
                "skydive_key_frame",
                JSONObject().put("stream_id", streamId ?: throw SkydiveException("Stream closed")),
            )
            deferred.complete(result)
            return result
        } catch (error: CancellationException) {
            deferred.cancel(error)
            throw error
        } catch (error: Throwable) {
            deferred.completeExceptionally(error)
            throw error
        } finally {
            if (refresh === deferred) refresh = null
        }
    }

    /**
     * 读取下一帧画面。
     *
     * @param video 是否读取视频关键帧
     * @param keyFrame 是否强制读关键帧
     * @param publish 发布前回调，返回 false 时不发布画面
     * @return 画面对象、停止结果或未变化结果
     */
    suspend fun next(
        video: Boolean = false,
        keyFrame: Boolean = false,
        publish: (() -> Boolean)? = null,
    ): Any {
        val mimeType = if (video) "video/avc" else "image/jpeg"
        active()
        if (reading) throw SkydiveException("A frame is already pending")
        reading = true
        val epoch = inputEpoch
        var requestedKeyFrame = keyFrame
        if (video && resample) requestedKeyFrame = true
        try {
            val response = rpc(
                "skydive_frame",
                JSONObject()
                    .put("stream_id", streamId ?: throw SkydiveException("Stream closed"))
                    .put("mimeType", mimeType)
                    .put("key_frame", requestedKeyFrame)
                    .put("after", frame?.deviceFrame ?: -1L),
            )
            val image = response as? JSONObject ?: throw SkydiveException("Invalid frame")
            active()
            if (image.raw("stopped") === true) return JSONObject().put("stopped", true)
            if (jsTruthy(image.raw("unchanged"))) return image
            val frameId = jsSafeLong(image.raw("frame_id"))
            val width = image.raw("width")
            val height = image.raw("height")
            val widthValue = jsNumber(width)
            val heightValue = jsNumber(height)
            val inputWindow = image.raw("input_window")
            val previous = frame
            val previousWindow: Any? = if (previous == null) JsUndefined else previous.inputWindow
            val refreshed = image.raw("sync_requested") === true &&
                (video || !jsStrictEquals(inputWindow, previousWindow))
            if (frameId == null || frameId < (previous?.deviceFrame ?: -1L) ||
                (!requestedKeyFrame && !refreshed && frameId == previous?.deviceFrame) ||
                !jsInteger(width) || !jsInteger(height) ||
                widthValue == null || heightValue == null || widthValue <= 0 || heightValue <= 0 ||
                !jsTruthy(image.raw("data")) || image.raw("mimeType") != mimeType
            ) throw SkydiveException("Invalid frame")
            if (previous != null && (widthValue != previous.width || heightValue != previous.height)) {
                val imageWindow = jsSafeLong(inputWindow)
                val previousWindow = jsSafeLong(previous.inputWindow)
                val windowAdvanced = imageWindow != null && when {
                    previousWindow != null -> imageWindow > previousWindow
                    previous.inputWindow == null -> imageWindow > 0
                    else -> false
                }
                if (!(foreground && video && windowAdvanced)) throw SkydiveException("Display geometry changed")
            }
            if (!jsStrictEquals(inputWindow, previousWindow)) {
                pictures.clear()
                events.interrupt()
            }
            val id = if (video) frameId!! else Math.max(frameId!!, (previous?.frameId ?: -1L) + 1)
            if (jsSafeLong(id) == null) throw SkydiveException("Frame sequence exhausted")
            val nextFrame = SkydivePicture(
                frameId = id,
                deviceFrame = frameId,
                width = widthValue,
                height = heightValue,
                inputWindow = inputWindow,
            )
            frame = nextFrame
            if (publish != null && !publish()) return JSONObject().put("unchanged", true)
            resample = video && epoch != inputEpoch
            if (resample) return JSONObject().put("unchanged", true)
            val stamp = jsSafeLong(image.raw("input_video_capture_ntp_ms"))
            val fresh = stamp != null && stamp > lastStamp
            if (fresh) lastStamp = stamp!!
            if (epoch == inputEpoch && fresh) {
                pictures[stamp!!] = nextFrame
                if (pictures.size > 64) {
                    val keys = pictures.keys.iterator()
                    val oldest = keys.next()
                    // 仅固定拖拽起始画面，淘汰其余最早画面
                    val evict = if (drag != null && oldest == drag?.stamp) keys.next() else oldest
                    pictures.remove(evict)
                }
            }
            return if (video) image else mergeJson(image).put("frame_id", id)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return fail(error)
        } finally {
            reading = false
        }
    }

    /**
     * 执行单条命令输入。
     *
     * @param input 命令输入对象，包含命令序号、画面标识与动作字段
     * @param typedText 结构化文本输入，null 表示未提供
     * @param phase 拖拽阶段
     * @param tapPicture 双击配对使用的画面
     * @return 命令执行结果对象
     */
    suspend fun execute(
        input: JSONObject,
        typedText: String? = null,
        phase: String? = null,
        tapPicture: SkydivePicture? = null,
    ): JSONObject {
        active()
        if (acting) throw SkydiveException("A command is already pending")
        val captureRaw = input.raw("input_video_capture_ntp_ms")
        val captureProvided = captureRaw !== JsUndefined
        val capture = jsSafeLong(captureRaw)
        val storedPicture = if (capture != null) pictures[capture] else null
        val editPicture = if (capture != null && edit?.stamp == capture) edit?.picture else null
        val picture = if (!captureProvided) frame else tapPicture ?: storedPicture ?: editPicture
        if (picture == null || (!captureProvided && !jsStrictEquals(picture.frameId, input.raw("frame_id")))) {
            throw SkydiveException("Stale picture")
        }
        val frameId = picture.frameId
        val commandId = jsSafeLong(input.raw("command_id"))
        if (commandId == null || commandId <= sequence) throw SkydiveException("Out-of-order command")
        val command = input.raw("command")
        val xRaw = input.raw("x")
        val yRaw = input.raw("y")
        val origin: SkydivePoint? = if (xRaw === JsUndefined && yRaw === JsUndefined) {
            cursor ?: run {
                if (command is String && command.startsWith("scroll")) {
                    val currentFrame = frame ?: throw SkydiveException("Cannot read frame")
                    SkydivePoint(Math.floor(currentFrame.width / 2), Math.floor(currentFrame.height / 2))
                } else {
                    null
                }
            }
        } else {
            SkydiveDecoder.point(xRaw, yRaw, frame)
        }
        val op = if (phase != null && phase != "move") {
            Op(cursor = origin)
        } else if (typedText == null) {
            when (val action = SkydiveDecoder.action(command, origin, frame, wheel)) {
                is SkydiveAction.CursorOnly -> Op(cursor = action.point)
                is SkydiveAction.Method -> Op(cursor = action.cursor, method = action.method, params = action.params)
            }
        } else {
            Op(method = "type_text", params = JSONObject().put("text", typedText))
        }
        if (phase != null) {
            val activeDrag = drag ?: throw SkydiveException("Cannot read drag")
            val params = JSONObject()
            op.cursor?.let {
                params.put("x", jsNumberValue(it.x))
                params.put("y", jsNumberValue(it.y))
            }
            params.put("gesture_id", activeDrag.gestureId)
            params.put("phase", phase)
            op.method = "drag"
            op.params = params
        }
        val started = events.revision
        sequence = commandId
        acting = true
        try {
            if (op.method != null || (showCursor && op.cursor != null)) {
                val params = if (op.method != null) {
                    op.params?.copyJson() ?: JSONObject()
                } else {
                    JSONObject().apply {
                        op.cursor?.let {
                            put("x", jsNumberValue(it.x))
                            put("y", jsNumberValue(it.y))
                        }
                    }
                }
                params.put("stream_id", streamId ?: throw SkydiveException("Stream closed"))
                if (foreground && op.method == "drag" &&
                    (phase != null || (command is String && command.startsWith("drag ")))
                ) params.put("pointer_drag", true)
                if (picture.inputWindow !== JsUndefined) params.putRaw("input_window", picture.inputWindow)
                // 已投递的选区命令仍需在破坏性按键与插入前校验选区状态
                val replacement = edit?.replacement
                if (replacement != null &&
                    (typedText != null ||
                        (op.method == "press_key" && params.raw("key") in KEY_CHECKS))
                ) {
                    params.put("require_selection", true)
                    if (replacement == "deleted" && (typedText != null || params.raw("key") == "ctrl+v")) {
                        params.put("after_delete", true)
                    }
                }
                val accepted = rpc(op.method ?: "skydive_cursor", params)
                if (accepted === false) {
                    pictures.clear()
                    events.interrupt()
                    return JSONObject()
                        .put("type", "command_result")
                        .put("command_id", commandId)
                        .put("frame_id", frameId)
                        .put("interrupted", true)
                }
            }
            if (op.method != null && (phase == null || phase == "up")) {
                inputEpoch++
                pictures.clear()
            }
            active()
            // UP 本身可能切换窗口，绝不恢复已失效的光标
            if (started != events.revision && phase != null && phase != "up") {
                return JSONObject().put("interrupted", true)
            }
            if (started == events.revision) cursor = op.cursor ?: origin
            val result = JSONObject()
                .put("type", "command_result")
                .put("command_id", commandId)
                .put("frame_id", frameId)
            cursor?.let {
                result.put("cursor", JSONObject().put("x", jsNumberValue(it.x)).put("y", jsNumberValue(it.y)))
            }
            return result
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return fail(error)
        } finally {
            acting = false
        }
    }

    /**
     * 执行相对休眠，可被停止、引导或窗口变化中止。
     *
     * @param ms 休眠毫秒数
     * @return 正常完成返回 true，被中止返回 false
     */
    private suspend fun pause(ms: Long): Boolean {
        val handle = SleepHandle()
        sleeping = handle
        try {
            val task = scheduler.schedule(ms) { handle.result.complete(true) }
            handle.bindCancel { task.cancel() }
            return handle.result.await()
        } catch (error: CancellationException) {
            handle.abort()
            throw error
        } finally {
            if (sleeping === handle) sleeping = null
        }
    }

    /**
     * 处理单条 ready 命令并返回执行结果。
     *
     * @param body 命令对象
     * @param commandId 命令序号
     * @param stamp 输入画面时间戳
     * @param tap 上一条待配对双击记录
     * @return 命令执行结果
     */
    suspend fun dispatch(
        body: JSONObject,
        commandId: Long,
        stamp: Long,
        tap: SkydiveTap?,
    ): SkydiveCommandResult {
        if (stopped) return SkydiveCommandResult(interrupted = true)
        val source = sourceOf(commandId, stamp)
        val type = body.raw("type")
        // 相对休眠不改变当前画面，也不延长手势保持时限
        if (type == "computer.sleep") {
            val ms = jsSafeLong(body.raw("ms"))
            if (ms == null || ms < 0 || ms >= timing.skydiveHoldMs) {
                throw SkydiveInvalidCommand("Invalid sleep duration")
            }
            if (drag != null && !pictures.containsKey(stamp)) {
                events.interrupt()
                return SkydiveCommandResult(interrupted = true)
            }
            if (!pause(ms)) return SkydiveCommandResult(interrupted = true)
            if (tap != null && !tap.paused && tap.stamp == stamp && ms <= timing.doubleTapLimitMs) {
                return SkydiveCommandResult(tap = tap.copy(paused = true))
            }
            return SkydiveCommandResult()
        }
        // 双击使用的画面保持私有，不重新放回 pictures
        val left = foreground && type == "computer.click" && body.raw("button") == "left"
        if (left && tap != null && tap.stamp == stamp) {
            val decoded = SkydiveDecoder.desktopCommand(body, cursor, frame)
            val age = scheduler.now() - tap.at
            if (age < 0 || age > timing.doubleTapLimitMs) return SkydiveCommandResult(interrupted = true)
            val remaining = timing.doubleTapGapMs - age
            if (remaining > 0 && !pause(remaining)) return SkydiveCommandResult(interrupted = true)
            val elapsed = scheduler.now() - tap.at
            if (elapsed < 0 || elapsed > timing.doubleTapLimitMs || tap.revision != events.revision ||
                !jsStrictEquals(tap.picture.inputWindow, frame?.inputWindow) ||
                tap.origin !== cursor || stopped
            ) return SkydiveCommandResult(interrupted = true)
            return resultFrom(
                execute(
                    mergeJson(desktopJson(decoded), source),
                    null,
                    null,
                    tap.picture,
                ),
            )
        }
        // 依赖性的编辑步骤可复用同一画面，但不用于其他手势或第二次插入
        val keyboard = if (drag != null) null else SkydiveDecoder.editorKey(body, modifiers)
        val key = keyboard?.key
        if (keyboard == null && type != "computer.text") edit = null
        if (edit?.finished == true && type != "computer.release") edit = null
        if (!pictures.containsKey(stamp) && edit?.stamp != stamp) {
            events.interrupt()
            return SkydiveCommandResult(interrupted = true)
        }
        val held = keyboard?.held
        if (held != null) {
            if (held.isEmpty()) {
                releaseModifiers()
            } else {
                // 追加修饰键不能延长原有保持期限
                if (modifierTimer == null) {
                    modifierTimer = scheduler.schedule(timing.skydiveHoldMs) { events.interrupt() }
                }
                modifiers = held
            }
            return SkydiveCommandResult()
        }
        if (key != null) {
            // 一次受校验的删除消耗整个选区，同一编辑中不再重复破坏性删除
            if (edit?.replacement == "deleted" && (key == "BackSpace" || key == "Delete")) {
                return SkydiveCommandResult(noop = true)
            }
            val picture = pictures[stamp] ?: edit?.picture
                ?: throw SkydiveException("Stale picture")
            val started = events.revision
            val result = resultFrom(
                execute(mergeJson(source, JSONObject().put("command", "key " + key))),
            )
            if (started == events.revision && !result.interrupted) {
                val deleting = key == "BackSpace" || key == "Delete"
                val replacement = when {
                    key == "ctrl+a" -> "selected"
                    deleting && edit?.replacement != null -> "deleted"
                    else -> null
                }
                val finished = key in FINISHED_KEYS
                edit = EditState(stamp, picture, replacement, finished)
            }
            return result
        }
        // 桌面拖拽立即按下，后续移动与释放共享同一触摸
        if (type == "computer.drag") {
            val xRaw = body.raw("x")
            val yRaw = body.raw("y")
            if (cursor == null || drag != null || body.raw("button") != "left" ||
                xRaw !== JsUndefined || yRaw !== JsUndefined
            ) throw SkydiveInvalidCommand("Invalid drag start")
            // 手势预算在 DOWN 越过设备边界前开始计时
            val timer = scheduler.schedule(timing.skydiveHoldMs) { events.interrupt() }
            drag = DragState(commandId, frame?.inputWindow ?: JsUndefined, stamp, timer)
            return resultFrom(execute(source, null, "down"))
        }
        if (type == "computer.release") {
            val currentDrag = drag
            if (currentDrag == null || cursor == null) return SkydiveCommandResult(interrupted = true)
            val keyRaw = body.raw("key")
            val characterRaw = body.raw("character")
            val buttonRaw = body.raw("button")
            val xRaw = body.raw("x")
            val yRaw = body.raw("y")
            if (present(keyRaw) || present(characterRaw) ||
                (present(buttonRaw) && buttonRaw != "left") || present(xRaw) || present(yRaw)
            ) throw SkydiveInvalidCommand("Invalid pointer release")
            // UP 发出后由 Android 负责截止时间，延迟回执不能撤销 UP
            currentDrag.timer?.cancel()
            val result = resultFrom(execute(source, null, "up"))
            endDrag()
            return result
        }
        if (drag != null && type != "computer.move") {
            throw SkydiveInvalidCommand("Expected drag motion or release")
        }
        if (foreground && type == "computer.hotkey" && body.raw("name") == "spotlight") {
            return resultFrom(execute(mergeJson(source, JSONObject().put("command", "key spotlight"))))
        }
        if (type == "computer.ink" || type == "computer.annotations.clear") {
            if (!ink) throw SkydiveInvalidCommand("No ink surface")
            val picture = pictures[stamp] ?: throw SkydiveException("Stale picture")
            val params = JSONObject().put("stream_id", streamId ?: throw SkydiveException("Stream closed"))
            if (picture.inputWindow !== JsUndefined) params.putRaw("input_window", picture.inputWindow)
            val shown = rpc("skydive_ink", mergeJson(params, SkydiveDecoder.desktopInk(body, picture)))
            return SkydiveCommandResult(interrupted = shown !== true)
        }
        if (type == "computer.label") {
            // 标注仅输出，不视为键盘输入或批准
            val text = body.raw("text")
            if (text !is String || text.trim().isEmpty() || text.length > 8192) {
                return SkydiveCommandResult(invalid = true)
            }
            if (foreground) {
                val picture = pictures[stamp] ?: throw SkydiveException("Stale picture")
                val params = JSONObject().put("stream_id", streamId ?: throw SkydiveException("Stream closed"))
                if (picture.inputWindow !== JsUndefined) params.putRaw("input_window", picture.inputWindow)
                params.put("text", text)
                val shown = rpc("skydive_label", params)
                return SkydiveCommandResult(interrupted = shown !== true)
            }
            if (onLabel == null) return SkydiveCommandResult(invalid = true)
            onLabel.invoke(text)
            return SkydiveCommandResult(yielded = true)
        }
        if (type == "computer.text") {
            val text = body.raw("text")
            if (text !is String || text.isEmpty() || text.length > 8192) {
                throw SkydiveInvalidCommand("Invalid text")
            }
            return try {
                resultFrom(execute(source, typedText = text))
            } finally {
                edit = null
            }
        }
        val decoded = SkydiveDecoder.desktopCommand(body, cursor, frame)
        if (decoded.noop) return SkydiveCommandResult(noop = true)
        if (left) {
            val picture = pictures[stamp]
            val revision = events.revision
            val result = resultFrom(execute(mergeJson(desktopJson(decoded), source)))
            if (!result.interrupted && revision == events.revision) {
                val pic = picture ?: throw SkydiveException("Stale picture")
                if (pic.safeInputWindow() != null) {
                    return result.copy(
                        tap = SkydiveTap(
                            picture = pic,
                            stamp = stamp,
                            revision = revision,
                            origin = cursor ?: throw SkydiveException("Stale picture"),
                            at = scheduler.now(),
                        ),
                    )
                }
            }
            return result
        }
        val movePhase = if (drag != null) "move" else null
        return resultFrom(execute(mergeJson(desktopJson(decoded), source), null, movePhase))
    }

    /**
     * 构造命令输入来源字段。
     *
     * @param commandId 命令序号
     * @param stamp 画面时间戳
     * @return 来源字段对象
     */
    private fun sourceOf(commandId: Long, stamp: Long): JSONObject =
        JSONObject().put("command_id", commandId).put("input_video_capture_ntp_ms", stamp)

    /**
     * 将桌面指令解码结果转换为输入对象。
     *
     * @param decoded 桌面指令解码结果
     * @return 包含 command 字段的输入对象
     */
    private fun desktopJson(decoded: SkydiveDesktopCommand): JSONObject {
        val json = JSONObject()
        decoded.command?.let { json.put("command", it) }
        if (decoded.noop) json.put("noop", true)
        return json
    }

    /**
     * 将执行结果对象转换为内部结果模型。
     *
     * @param json 执行结果对象
     * @param tap 待配对双击记录
     * @return 内部命令执行结果
     */
    private fun resultFrom(json: JSONObject, tap: SkydiveTap? = null): SkydiveCommandResult =
        SkydiveCommandResult(
            tap = tap,
            yielded = json.raw("yielded") === true,
            invalid = json.raw("invalid") === true,
            interrupted = json.raw("interrupted") === true,
            noop = json.raw("noop") === true,
        )

    /**
     * 判断字段是否存在且非 null。
     *
     * @param value 原始字段值
     * @return 存在且非 null 返回 true
     */
    private fun present(value: Any?): Boolean = value !== JsUndefined && value != null

    /**
     * 创建命令事件状态机及其回调。
     *
     * @return 初始化完成的事件状态机
     */
    private fun createEvents(): SkydiveCommandEvents = SkydiveCommandEvents(
        timing = timing,
        execute = { command, commandId, stamp, previousTap ->
            try {
                dispatch(command, commandId, stamp, previousTap)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (error !is SkydiveInvalidCommand) throw error
                // 仅本地解码失败可恢复，传输失败保持致命
                val type = command.raw("type")
                val kind = if (type is String && type in COMMAND_KINDS) type else "other"
                val name = command.raw("name")
                val reason = when {
                    kind == "computer.scroll" ->
                        if (error.message == "Invalid scroll distance") "distance" else "fields"
                    kind == "computer.hotkey" && name is String && name in HOTKEY_NAMES -> name
                    else -> ""
                }
                if (modifiers.isEmpty() && type == "computer.hold") {
                    pictures.clear()
                    inputEpoch++
                }
                logger("Skydive rejected command: " + kind + " " + reason)
                events.interrupt()
                SkydiveCommandResult(invalid = true)
            }
        },
        stop = { completed -> stopAsync(completed) },
        resetCursor = { cleanVoiceStop -> handleResetCursor(cleanVoiceStop) },
        endVoiceTurn = if (liveVoice) {
            {
                // 下一条语音指令需要停止后的独立画面
                pictures.clear()
                inputEpoch++
                resample = true
            }
        } else {
            null
        },
        holding = {
            when {
                drag != null -> "held"
                modifiers.isNotEmpty() -> "editing"
                else -> null
            }
        },
    )

    /**
     * 复位光标、修饰键、编辑状态与进行中手势。
     *
     * @param cleanVoiceStop 是否为无待处理命令的语音停止
     */
    private fun handleResetCursor(cleanVoiceStop: Boolean) {
        if (modifiers.isNotEmpty() && pictures.isNotEmpty()) {
            pictures.clear()
            inputEpoch++
        }
        releaseModifiers()
        sleeping?.abort()
        edit = null
        // Home 在语音轮次之间保留光标的稳定位置，新输入窗口使用前仍会复位
        if (!cleanVoiceStop || !showCursor || acting || drag != null || frame?.safeInputWindow() == null) {
            cursor = null
        }
        val currentDrag = drag
        if (currentDrag != null) {
            endDrag()
            inputEpoch++
            pictures.clear()
            if (!stopped) {
                scope.launch {
                    try {
                        val params = JSONObject()
                            .put("stream_id", streamId ?: return@launch)
                            .put("gesture_id", currentDrag.gestureId)
                            .put("phase", "cancel")
                        if (currentDrag.inputWindow !== JsUndefined) {
                            params.putRaw("input_window", currentDrag.inputWindow)
                        }
                        rpc("drag", params)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        if (!stopped) {
                            onFailure?.invoke(error)
                            try {
                                stopAsync().await()
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 接收命令事件并处理，失败时停止画面流。
     *
     * @param event 命令事件对象
     * @param report 结果回执回调
     * @param skip 是否跳过本批次全部命令
     * @return 无回执回调时返回批量结果对象
     */
    suspend fun receive(
        event: JSONObject,
        report: ((JSONObject, Boolean) -> Unit)?,
        skip: Boolean = false,
    ): JSONObject? {
        active()
        try {
            return events.receive(event, report, skip)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return fail(error)
        }
    }

    /**
     * 引导会话使旧画面失效，按需清空已发布画面。
     *
     * @param forgetPictures 是否清空已发布画面
     */
    fun redirect(forgetPictures: Boolean = false) {
        active()
        if (forgetPictures) pictures.clear()
        events.interrupt()
    }

    /**
     * 输出服务标注文字。
     *
     * @param text 标注文字
     * @param stamp 目标画面时间戳，缺失时使用最近合法时间戳
     */
    suspend fun announce(text: String, stamp: Any? = JsUndefined) {
        val key = if (stamp === JsUndefined) lastStamp else jsSafeLong(stamp) ?: return
        if (!foreground || stopped || !pictures.containsKey(key) || events.paused) return
        val picture = pictures[key] ?: return
        val params = JSONObject().put("stream_id", streamId ?: throw SkydiveException("Stream closed"))
        if (picture.inputWindow !== JsUndefined) params.putRaw("input_window", picture.inputWindow)
        params.put("text", text)
        rpc("skydive_label", params)
    }

    /**
     * 读取设备音频会话信息。
     *
     * @return 音频 RPC 返回结果
     */
    suspend fun audio(): Any? {
        active()
        return rpc("skydive_audio", JSONObject().put("stream_id", streamId ?: throw SkydiveException("Stream closed")))
    }

    /**
     * 停止画面流并等待停止流程完成。
     *
     * @param completed 是否由命令正常完成触发
     */
    suspend fun stop(completed: Boolean = false) {
        stopAsync(completed).await()
    }

    /**
     * 画面流打开入口。
     *
     * @param app 作用应用标识
     * @param call 设备 RPC 调用器
     * @param onFailure 失败回调
     * @param retainDisplay 正常完成时是否保留显示
     * @param onLabel 非前台标注输出回调
     * @param timing 协议时序参数
     * @param scheduler 定时器实现
     * @param scope 协程作用域
     * @param logger 日志输出回调
     * @return 已打开的 Android 画面流
     */
    companion object {
        /** 冷启动窗口尚未就绪时可重试的错误匹配。 */
        private val RETRY_MESSAGE = Regex("window is not accessible yet|App control is starting")

        /** 缺少可用实时显示时的错误信息。 */
        private const val DISPLAY_REQUIRED =
            "A live agent display is required. Check the installed service and app location."

        /** 可记录拒绝类别的结构化命令类型。 */
        private val COMMAND_KINDS = setOf(
            "computer.click", "computer.press", "computer.scroll", "computer.hotkey", "computer.move",
            "computer.drag", "computer.release", "computer.text", "computer.wait", "computer.sleep",
            "computer.hold", "computer.inspect", "computer.confirm", "computer.double_click",
        )

        /** 需记录具体名称的热键。 */
        private val HOTKEY_NAMES = setOf("spotlight", "copy", "paste", "select_all", "back")

        /** 受选区校验保护的按键集合。 */
        private val KEY_CHECKS = setOf("BackSpace", "Delete", "ctrl+x", "ctrl+v", "ctrl+c")

        /** 结束编辑序列的按键集合。 */
        private val FINISHED_KEYS = setOf("ctrl+c", "ctrl+x", "ctrl+v", "ctrl+z", "ctrl+shift+z")

        /**
         * 打开 Android 画面流并观测首个窗口状态。
         *
         * @param app 作用应用标识
         * @param call 设备 RPC 调用器
         * @param onFailure 失败回调
         * @param retainDisplay 正常完成时是否保留显示
         * @param onLabel 非前台标注输出回调
         * @param timing 协议时序参数
         * @param scheduler 定时器实现
         * @param scope 协程作用域
         * @param logger 日志输出回调
         * @return 已打开的 Android 画面流
         */
        suspend fun open(
            app: String,
            call: suspend (method: String, params: JSONObject) -> Any?,
            timing: SkydiveTiming,
            scheduler: SkydiveScheduler,
            scope: CoroutineScope,
            onFailure: ((Throwable) -> Unit)? = null,
            retainDisplay: Boolean = false,
            onLabel: ((String) -> Unit)? = null,
            logger: (String) -> Unit = {},
        ): SkydiveAndroidStream {
            if (app.isBlank()) throw SkydiveException("App required")
            val stream = SkydiveAndroidStream(
                initialApp = app,
                call = call,
                onFailure = onFailure,
                retainDisplay = retainDisplay,
                onLabel = onLabel,
                timing = timing,
                scheduler = scheduler,
                scope = scope,
                logger = logger,
            )
            try {
                stream.openInternal()
            } catch (error: CancellationException) {
                try {
                    withContext(NonCancellable) { stream.stopAsync().await() }
                } catch (_: Throwable) {
                }
                throw error
            } catch (error: Throwable) {
                stream.stopAsync().await()
                throw error
            }
            stream.events = stream.createEvents()
            return stream
        }
    }
}
