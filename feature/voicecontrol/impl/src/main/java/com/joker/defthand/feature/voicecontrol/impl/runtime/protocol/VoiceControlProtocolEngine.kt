package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Skydive 协议宿主结束原因。
 *
 * @author Joker.X
 */
internal enum class VoiceControlProtocolOutcome {

    /** 远端正常结束会话。 */
    FINISHED,

    /** 协议或连接异常导致会话失败。 */
    FAILED,

    /** 账号无 Skydive 访问资格。 */
    ACCESS_DENIED,
}

/**
 * Skydive 协议内核宿主。
 *
 * 在单线程协程队列中装配 Android 画面流与有类型会话状态机，接收原生侧投递的
 * 远端事件、画面元数据、中断与本地动作回执，并通过回调输出待发送协议消息、
 * 采集激活信号与本地动作请求。
 *
 * @param onSend 向数据通道发送已序列化协议事件
 * @param onActivate 请求启动屏幕采集与媒体传输
 * @param onEnd 会话结束回调，单次会话仅通知一次
 * @param onDispatch 执行本地动作并回传布尔结果
 * @param timing 协议时序参数
 * @param dispatcher 协议任务执行器，默认使用独立协议线程
 * @param now 当前时间毫秒源，用于会话握手超时校验
 * @author Joker.X
 */
internal class VoiceControlProtocolEngine(
    private val onSend: (String) -> Unit,
    private val onActivate: () -> Unit,
    private val onEnd: (VoiceControlProtocolOutcome) -> Unit,
    private val onDispatch: (method: String, params: JSONObject, reply: (Boolean) -> Unit) -> Unit,
    private val timing: SkydiveTiming = SkydiveTiming(),
    dispatcher: Executor = Executors.newSingleThreadExecutor { Thread(it, "VoiceControl-protocol") },
    now: () -> Long = { System.currentTimeMillis() },
) : AutoCloseable {

    /** 协议任务调度器。 */
    private val worker = dispatcher.asCoroutineDispatcher()

    /** 协议宿主协程作用域。 */
    private val scope = CoroutineScope(worker + SupervisorJob())

    /** 协议定时与时间调度器。 */
    private val scheduler = object : SkydiveScheduler {
        /** 返回当前协议时间。 */
        override fun now(): Long = now()

        /** 在协议作用域内延迟执行任务并返回取消句柄。 */
        override fun schedule(delayMs: Long, task: () -> Unit): SkydiveCancellable {
            val job = scope.launch {
                delay(delayMs)
                task()
            }
            return SkydiveCancellable { job.cancel() }
        }
    }

    /** 是否处于语音模式，仅语音模式发送麦克风并等待会话创建事件。 */
    private var voice: Boolean = false

    /** 是否声明标注扩展。 */
    private var ink: Boolean = false

    /** 当前 Android 画面流。 */
    private var stream: SkydiveAndroidStream? = null

    /** 当前有类型协议会话。 */
    private var session: SkydiveTypedSession? = null

    /** 最近一帧带类型与数据标记的画面元数据。 */
    private var picture: JSONObject? = null

    /** 本地动作请求序号。 */
    private var serial: Long = 0

    /** 等待本地动作结果的挂起请求。 */
    private val pending = HashMap<Long, CompletableDeferred<Any?>>()

    /** 是否已关闭协议宿主。 */
    @Volatile
    private var closed: Boolean = false

    /** 是否已通知会话结束，保证结束回调只触发一次。 */
    private val ended = AtomicBoolean(false)

    /**
     * 向协议任务队列投递串行任务。
     *
     * @param block 在协议线程执行的挂起任务
     */
    private fun enqueue(block: suspend () -> Unit) {
        if (closed) return
        scope.launch {
            if (closed) return@launch
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                finish(error)
            }
        }
    }

    /**
     * 启动协议会话。
     *
     * @param sessionId 信令返回的会话标识
     * @param task 任务文本，空字符串表示语音模式
     * @param ink 是否启用标注扩展
     */
    fun start(sessionId: String, task: String, ink: Boolean) {
        enqueue { startInternal(sessionId, task, ink) }
    }

    /**
     * 投递信令通道收到的远端事件 JSON。
     *
     * @param eventJson 远端事件文本
     */
    fun postEvent(eventJson: String) {
        enqueue {
            val current = session ?: throw SkydiveException("Skydive answer required")
            current.receive(eventJson)
        }
    }

    /**
     * 投递视频帧元数据。
     *
     * @param frame 帧元数据对象
     */
    fun postFrame(frame: JSONObject) {
        enqueue {
            val current = stream ?: throw SkydiveException("Stream closed")
            // 协议内核仅转发带视频编码类型与数据标记的元数据，像素数据保留在原生编码器
            picture = frame.copyJson()
                .put("mimeType", "video/avc")
                .put("data", true)
            current.next(video = true)
        }
    }

    /** 通知协议内核窗口或焦点已变化，作废旧帧与未完成手势。 */
    fun interrupt() {
        enqueue { stream?.redirect(forgetPictures = true) }
    }

    /**
     * 回传本地动作执行结果。
     *
     * @param id 请求标识
     * @param value 执行结果
     */
    fun reply(id: Long, value: Boolean) {
        if (closed) return
        scope.launch {
            val deferred = synchronized(pending) { pending.remove(id) }
            deferred?.complete(value)
        }
    }

    /** 关闭协议宿主并释放协议线程，不触发会话结束回调。 */
    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        val deferreds = synchronized(pending) {
            val values = pending.values.toList()
            pending.clear()
            values
        }
        deferreds.forEach { it.cancel() }
        (worker as? ExecutorCoroutineDispatcher)?.close()
    }

    /**
     * 执行会话启动流程，打开画面流并装配有类型会话。
     *
     * @param sessionId 信令返回的会话标识
     * @param task 任务文本，空字符串表示语音模式
     * @param requestedInk 是否启用标注扩展
     */
    private suspend fun startInternal(sessionId: String, task: String, requestedInk: Boolean) {
        ink = requestedInk
        voice = task.isEmpty()
        val opened = SkydiveAndroidStream.open(
            app = "phone",
            call = { method, params -> call(method, params) },
            timing = timing,
            scheduler = scheduler,
            scope = scope,
            onFailure = { error -> finish(error) },
        )
        stream = opened
        val typed = SkydiveTypedSession(
            initialInstruction = if (voice) JsUndefined else task,
            voice = voice,
            send = { event -> onSend(event.toString()) },
            ready = { onActivate() },
            close = { error -> finish(error) },
            commands = { event, report, skip -> opened.receive(event, report, skip) },
            redirect = { opened.redirect() },
            linkChanged = { _ -> opened.redirect(forgetPictures = true) },
            onLabel = { label, stamp -> opened.announce(label, stamp) },
            timing = timing,
            scheduler = scheduler,
        )
        session = typed
        typed.answer(
            JSONObject()
                .put("session", JSONObject().put("id", sessionId))
                .put("transport", JSONObject().put("type", "webrtc").put("sdp", "native")),
        )
    }

    /**
     * 模拟原生设备 RPC 通道，处理画面接口与本地动作转发。
     *
     * @param method 设备方法名
     * @param params 合并应用标识后的请求参数
     * @return 画面、确认值或本地动作执行结果，缺失画面返回 null
     */
    private suspend fun call(method: String, params: JSONObject): Any? {
        return when (method) {
            "skydive_frame" -> picture
            "skydive_key_frame", "skydive_stop" -> true
            "skydive_open" -> JSONObject()
                .put("app", "phone")
                .put("stream_id", UUID.randomUUID().toString())
                .put("cursor", true)
                .put("foreground", true)
                .put("live_voice", voice)
                .put("ink", ink)
            else -> {
                val id = ++serial
                val deferred = CompletableDeferred<Any?>()
                synchronized(pending) {
                    if (closed) throw SkydiveException("Stream closed")
                    pending[id] = deferred
                }
                try {
                    onDispatch(method, params) { result -> reply(id, result) }
                } catch (error: Throwable) {
                    synchronized(pending) { pending.remove(id) }
                    throw error
                }
                deferred.await()
            }
        }
    }

    /**
     * 按异常类型映射协议结束结果并触发单次结束回调。
     *
     * @param error 结束原因，null 表示正常结束
     */
    private fun finish(error: Throwable?) {
        if (closed) return
        if (!ended.compareAndSet(false, true)) return
        val outcome = when {
            error == null -> VoiceControlProtocolOutcome.FINISHED
            error is SkydiveException && error.code == "SKYDIVE_ACCESS" ->
                VoiceControlProtocolOutcome.ACCESS_DENIED
            else -> VoiceControlProtocolOutcome.FAILED
        }
        onEnd(outcome)
    }
}
