package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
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
 * Skydive 协议脚本宿主。
 *
 * 在单线程队列中持有 QuickJS 上下文与打包的协议脚本，只接收原生侧投递的 JSON 事件，
 * 通过回调输出待发送消息与待执行动作；脚本来源仅限 assets，不接受远端代码。
 *
 * @param context 应用上下文，用于读取协议脚本资源
 * @param onSend 向数据通道发送已序列化事件
 * @param onActivate 请求启动屏幕采集与媒体传输
 * @param onEnd 会话结束回调
 * @param onDispatch 执行本地动作并回传布尔结果
 * @author Joker.X
 */
internal class VoiceControlProtocolEngine(
    context: Context,
    private val onSend: (String) -> Unit,
    private val onActivate: () -> Unit,
    private val onEnd: (VoiceControlProtocolOutcome) -> Unit,
    private val onDispatch: (method: String, params: JSONObject, reply: (Boolean) -> Unit) -> Unit,
) : AutoCloseable {

    private companion object {
        /** 日志标签。 */
        const val TAG = "VoiceControlProtocol"
    }

    /** 协议脚本执行线程。 */
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "VoiceControl-protocol") }
        .asCoroutineDispatcher()

    /** 协议宿主协程作用域。 */
    private val scope = CoroutineScope(worker + SupervisorJob())

    /** 主线程处理器。 */
    private val main = Handler(Looper.getMainLooper())

    /** 已登记的定时器任务。 */
    private val alarms = mutableMapOf<Long, Runnable>()

    /** QuickJS 上下文。 */
    private var js: QuickJs? = null

    /** 编译后的消息泵脚本。 */
    private lateinit var pump: ByteArray

    /** 当前投递给脚本的原始消息文本。 */
    private var current = ""

    /** 是否已关闭。 */
    @Volatile
    private var closed = false

    init {
        // 首次创建时初始化 QuickJS 并加载打包的协议脚本。
        scope.launch {
            try {
                val engine = QuickJs.create(worker)
                js = engine
                engine.function("randomUUID") { UUID.randomUUID().toString() }
                engine.function("takeMessage") { current }
                engine.function("utf8Size") { (it[0] as String).toByteArray().size }
                engine.function("activate") {
                    if (!closed) main.post(onActivate)
                    Unit
                }
                engine.function("endCall") { args ->
                    val outcome = when {
                        args[1] == true -> VoiceControlProtocolOutcome.ACCESS_DENIED
                        args[0] == true -> VoiceControlProtocolOutcome.FAILED
                        else -> VoiceControlProtocolOutcome.FINISHED
                    }
                    if (!closed) main.post { onEnd(outcome) }
                    Unit
                }
                engine.function("sendMessage") { if (!closed) onSend(it[0] as String) }
                engine.function("alarm") { args ->
                    val id = (args[0] as Number).toLong()
                    val task = Runnable { post("alarm", id = id) }
                    alarms[id] = task
                    main.postDelayed(task, (args[1] as Number).toLong())
                    Unit
                }
                engine.function("cancelAlarm") { args ->
                    alarms.remove((args[0] as Number).toLong())?.let { main.removeCallbacks(it) }
                    Unit
                }
                engine.function("dispatch") { args ->
                    val id = (args[0] as Number).toLong()
                    val method = args[1] as String
                    val params = JSONObject(args[2] as String)
                    main.post {
                        if (!closed) {
                            onDispatch(method, params) { result -> reply(id, result) }
                        }
                    }
                    Unit
                }
                // 协议脚本打包在 assets/skydive 下，移除 Node 模块导入与导出关键字后统一加载。
                val code = listOf("commands", "android", "session", "peer").joinToString("\n") { name ->
                    asset(context, "skydive/$name.mjs").lineSequence()
                        .filterNot { it.startsWith("import ") }
                        .joinToString("\n") { it.removePrefix("export ") }
                }
                engine.evaluate<Unit>(
                    "const timing = " + asset(context, "skydive/timing.json") + ";\n" + code + "\nvoid 0;",
                )
                pump = engine.compile("pump()", "message.js")
            } catch (failure: Exception) {
                Log.e(TAG, "Protocol initialization failed " + failure.javaClass.simpleName)
                main.post { onEnd(VoiceControlProtocolOutcome.FAILED) }
            }
        }
    }

    /**
     * 向协议脚本投递消息。
     *
     * @param type 消息类型
     * @param value 消息值，null 表示 JSON null
     * @param id 关联标识，用于 alarm 与 reply
     */
    fun post(type: String, value: Any? = null, id: Long = 0) {
        if (closed) return
        scope.launch {
            if (closed) return@launch
            if (type == "alarm") alarms.remove(id)
            current = JSONObject().put("type", type).put("value", value).put("id", id).toString()
            try {
                js?.evaluate<Unit>(pump)
            } catch (_: Exception) {
                main.post { onEnd(VoiceControlProtocolOutcome.FAILED) }
            } finally {
                current = ""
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
        post(
            "start",
            JSONObject().put("id", sessionId).put("task", task).put("ink", ink),
        )
    }

    /**
     * 投递信令通道收到的远端事件 JSON。
     *
     * @param eventJson 远端事件文本
     */
    fun postEvent(eventJson: String) {
        post("event", eventJson)
    }

    /**
     * 投递视频帧元数据。
     *
     * @param frame 帧元数据对象
     */
    fun postFrame(frame: JSONObject) {
        post("frame", frame)
    }

    /** 通知协议脚本窗口或焦点已变化，作废旧帧与未完成手势。 */
    fun interrupt() {
        post("interrupt")
    }

    /**
     * 回传本地动作执行结果。
     *
     * @param id 请求标识
     * @param value 执行结果
     */
    fun reply(id: Long, value: Boolean) {
        post("reply", value, id)
    }

    /** 关闭协议宿主并释放脚本线程。 */
    override fun close() {
        closed = true
        scope.launch {
            alarms.values.forEach { main.removeCallbacks(it) }
            js?.close()
            worker.close()
        }
    }

    /**
     * 读取打包资源文本。
     *
     * @param context 应用上下文
     * @param name 资源相对路径
     * @return 文本内容
     */
    private fun asset(context: Context, name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }
}
