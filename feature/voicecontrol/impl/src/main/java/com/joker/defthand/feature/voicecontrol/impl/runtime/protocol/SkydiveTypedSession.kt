package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject

/**
 * Skydive 有类型会话状态机。
 *
 * 负责单次输入指令握手、输入回执确认、断线恢复等待、服务端错误分类以及结果回执登记，
 * 保证同一时刻只有一条待确认指令，并在会话结束前拒绝未完成输入。
 *
 * @param initialInstruction 初始输入指令，语音模式下必须为 [JsUndefined]
 * @param voice 是否处于语音模式
 * @param send 发送协议事件
 * @param ready 通知宿主可以开始媒体采集
 * @param close 结束会话并回调错误，null 表示正常关闭
 * @param commands 命令事件处理器
 * @param redirect 重新协商前清理画面资源
 * @param linkChanged 链路恢复状态变化回调
 * @param onStage 协议阶段标记回调
 * @param onLabel 画面标签更新回调
 * @param timing 协议时序参数
 * @param scheduler 定时与时间源
 * @param randomUuid 事件标识生成器
 * @author Joker.X
 */
internal class SkydiveTypedSession(
    initialInstruction: Any,
    private val voice: Boolean,
    private val send: (JSONObject) -> Unit,
    private val ready: () -> Unit,
    private val close: (Throwable?) -> Unit,
    private val commands: suspend (JSONObject, ((JSONObject, Boolean) -> Unit)?, Boolean) -> JSONObject?,
    private val redirect: () -> Unit,
    private val linkChanged: (Boolean) -> Unit,
    private val onStage: ((String) -> Unit)? = null,
    private val onLabel: (suspend (String, Any?) -> Unit)? = null,
    private val timing: SkydiveTiming,
    private val scheduler: SkydiveScheduler,
    private val randomUuid: () -> String = { UUID.randomUUID().toString() },
) {

    private companion object {
        /** 输入文本长度上限。 */
        const val MAX_INSTRUCTION_LENGTH = 8192

        /** 会话与调用标识长度上限。 */
        const val MAX_IDENTIFIER_LENGTH = 256

        /** 待确认结果回执数量上限。 */
        const val MAX_RESULTS = 65536

        /** 单条消息 UTF-8 字节长度上限。 */
        const val MAX_EVENT_BYTES = 65536

        /** 未收到会话创建前的握手超时描述。 */
        const val INPUT_HANDSHAKE_TIMEOUT = "Skydive input handshake timed out"

        /** 断线重连超时描述。 */
        const val PEER_DISCONNECTED = "Skydive peer disconnected"

        /** 服务端错误分类关键词顺序。 */
        val SERVICE_ERROR_CATEGORIES = listOf(
            "access", "denied", "forbidden", "unauthorized", "entitlement", "authentication",
            "quota", "limit", "platform", "macos", "android", "keyboard", "keys", "drawing",
            "previews", "reasoning", "extensions", "timing", "monotonic", "freshness", "model",
            "context", "input", "audio", "video", "transport", "computer", "session", "unsupported",
            "invalid", "missing", "required", "unknown", "expected", "allowed", "unavailable",
            "command", "status", "result", "results", "interrupted", "cancelled", "failed", "code",
            "timestamp", "error", "value",
        )

        /** 访问资格错误关键词匹配规则。 */
        val ACCESS_ERROR_PATTERN = Regex(
            "\\b(entitlement|forbidden|not entitled|access denied|permission denied|no access|" +
                "not have access|(?:don|doesn) t have access|skydive access required|" +
                "skydive (is )?not enabled)\\b",
        )

        /** 服务端允许关闭会话的原因。 */
        const val SERVER_CLOSED_REASON = "server_closed"

        /** 支持的命令事件类型。 */
        val COMMAND_EVENT_TYPES = setOf(
            "computer.commands",
            "computer.safety.started",
            "computer.safety.finished",
        )
    }

    /**
     * 未确认输入回执。
     *
     * @param eventId 客户端输入事件标识
     * @param submissionId 提交标识
     * @param completion 输入确认信号，初始指令提交时为空
     */
    private class Receipt(
        val eventId: String,
        val submissionId: String,
        val completion: CompletableDeferred<Unit>?,
    )

    /** 待发送或校验的初始指令。 */
    private var instruction: Any = if (voice) JsUndefined else initialInstruction

    /** 当前会话标识，收到 answer 前为空。 */
    private var identity: String? = null

    /** 当前等待确认的输入回执。 */
    private var receipt: Receipt? = null

    /** 会话是否已激活。 */
    private var active = false

    /** 会话是否已结束。 */
    private var ended = false

    /** 链路是否处于断线恢复状态。 */
    private var disconnected = false

    /** 尚未收到确认的结果事件标识集合。 */
    private val results = LinkedHashSet<String>()

    /** 当前握手或重连超时任务句柄。 */
    private var timeout: SkydiveCancellable? = null

    /** 断线恢复等待信号。 */
    private var reconnect: CompletableDeferred<Unit>? = null

    init {
        if (!voice) {
            validateInstruction(initialInstruction)
        } else if (initialInstruction !== JsUndefined) {
            throw SkydiveException("Voice requires an empty initial instruction")
        }
        timeout = deadline()
    }

    /**
     * 构建对远端 answer 的响应对象并绑定会话标识。
     *
     * @param body 远端 answer 请求体
     * @return answer 响应对象
     * @throws SkydiveException 会话状态或 answer 字段非法时抛出
     */
    fun answer(body: JSONObject?): JSONObject {
        val session = body?.raw("session") as? JSONObject
        val transport = body?.raw("transport") as? JSONObject
        val sdp = transport?.raw("sdp")
        val dcid = transport?.raw("dcid")
        if (ended || identity != null || transport?.raw("type") != "webrtc" ||
            sdp !is String || sdp.trim().isEmpty() ||
            (dcid !== JsUndefined && !jsStrictEquals(dcid, 0))
        ) {
            throw SkydiveException("Invalid Skydive answer")
        }
        identity = identifier(session?.raw("id"), "session")
        return JSONObject()
            .put("type", "answer")
            .put("sdp", sdp)
    }

    /**
     * 发送新的有类型输入指令并返回等待确认的信号。
     *
     * @param text 待发送指令文本
     * @return 输入回执确认信号
     * @throws SkydiveException 会话不可用、已有待确认输入或指令非法时抛出
     */
    suspend fun append(text: String): CompletableDeferred<Unit> {
        if (ended || !active) throw SkydiveException("No active Skydive session")
        // 等待正在进行的 ICE 恢复，避免在链路未恢复时提前发送
        reconnect?.await()
        if (ended || disconnected) throw SkydiveException("Skydive peer disconnected")
        if (receipt != null) throw SkydiveException("Skydive input already pending")
        validateInstruction(text)
        redirect()
        timeout?.cancel()
        timeout = deadline()
        val completion = CompletableDeferred<Unit>()
        try {
            submit(text, completion)
        } catch (error: Throwable) {
            stop()
            close(SkydiveException("Could not send Skydive instruction"))
            if (error is CancellationException) throw error
        }
        return completion
    }

    /**
     * 结束会话、释放待确认输入并清理超时与结果状态。
     */
    fun stop() {
        timeout?.cancel()
        timeout = null
        ended = true
        reconnect?.complete(Unit)
        results.clear()
        receipt?.completion?.completeExceptionally(
            SkydiveException("Skydive ended before input receipt"),
        )
        receipt = null
        instruction = JsUndefined
    }

    /**
     * 主动关闭会话，并在会话激活时通知远端释放显示资源。
     */
    fun disconnect() {
        val notify = !ended && (active || receipt != null)
        stop()
        // 数据通道已失败时仍需尽力释放远端显示
        if (notify) {
            try {
                send(JSONObject().put("type", "session.close").put("event_id", randomUuid()))
            } catch (_: Exception) {
                // 关闭通知发送失败不影响本地会话已结束状态
            }
        }
    }

    /**
     * 处理链路连接状态变化。
     *
     * @param state 链路状态
     */
    fun connection(state: String) {
        if (ended) return
        if (state == "connected" && disconnected) {
            timeout?.cancel()
            timeout = null
            disconnected = false
            reconnect?.complete(Unit)
            reconnect = null
            linkChanged(true)
        } else if (state == "disconnected" && active && receipt == null) {
            if (disconnected) return
            disconnected = true
            reconnect = CompletableDeferred()
            timeout?.cancel()
            timeout = deadline(PEER_DISCONNECTED)
            linkChanged(false)
        } else if (state == "failed" || state == "disconnected" || state == "closed") {
            stop()
            close(SkydiveException("Skydive peer $state"))
        }
    }

    /**
     * 接收并处理来自数据通道的会话消息。
     *
     * @param data 已解析为字符串的消息内容
     * @throws SkydiveException 消息格式、会话状态或服务端错误非法时抛出
     */
    suspend fun receive(data: Any?) {
        if (ended) return
        try {
            if (data !is String || data.toByteArray(Charsets.UTF_8).size > MAX_EVENT_BYTES) {
                throw SkydiveException("Invalid Skydive event")
            }
            val event = try {
                JSONObject(data)
            } catch (_: Exception) {
                throw SkydiveException("Invalid Skydive JSON")
            }
            val type = event.raw("type")
            if (type == "error") throw serviceError(event, !active && receipt == null)
            if (type == "closed") {
                if (!active || event.raw("reason") != SERVER_CLOSED_REASON) {
                    throw SkydiveException("Unexpected Skydive closure")
                }
                stop()
                close(null)
                return
            }
            val currentId = identity ?: throw SkydiveException("Skydive answer required")
            if (type == "session.created") {
                handleSessionCreated(event, currentId)
                return
            }
            if (type == "input.accepted") {
                handleInputAccepted(event)
                return
            }
            if (!active) throw SkydiveException("Skydive instruction not accepted")
            if (type == "telemetry.frame") return
            if (type == "computer.label.updated") {
                handleLabelUpdated(event)
                return
            }
            if (type == "tool.call") {
                sendResult(
                    JSONObject()
                        .put("type", "tool.result.submit")
                        .put("call_id", identifier(event.raw("call_id"), "call"))
                        .put("status", "failed")
                        .put("output", "Tool not declared by Skydive."),
                )
                return
            }
            if (type !in COMMAND_EVENT_TYPES) throw SkydiveException("Unsupported Skydive event")
            commands(
                event,
                { result, terminal ->
                    if (!ended) {
                        if (result.raw("status") == "skipped") onStage?.invoke("skipped")
                        sendResult(
                            JSONObject()
                                .put("type", "computer.command.results")
                                .put("results", JSONArray().put(result))
                                .put("held_modifiers", JSONArray()),
                        )
                        if (terminal) {
                            disconnect()
                            close(null)
                        }
                    }
                },
                receipt != null || disconnected,
            )
        } catch (error: Throwable) {
            stop()
            throw error
        }
    }

    /**
     * 处理会话创建事件。
     *
     * @param event 会话创建事件
     * @param currentId 当前绑定会话标识
     */
    private fun handleSessionCreated(event: JSONObject, currentId: String) {
        val created = event.raw("session") as? JSONObject
        if (active || receipt != null || created?.raw("id") != currentId) {
            throw SkydiveException("Skydive session mismatch")
        }
        if (voice) {
            timeout?.cancel()
            timeout = null
            active = true
            ready()
            return
        }
        submit(instruction as String, null)
        instruction = JsUndefined
    }

    /**
     * 处理输入接收确认事件。
     *
     * @param event 输入确认事件
     */
    private fun handleInputAccepted(event: JSONObject) {
        val delivery = event.raw("delivery")
        val clientEventId = event.raw("client_event_id")
        val submissionId = event.raw("submission_id")
        val target = receipt
        // 结果回执不携带提交标识，直接按事件标识确认
        if (active && delivery == "inference_transport" &&
            event.nullable("submission_id") == null && results.remove(clientEventId)
        ) {
            onStage?.invoke("resultReceipt")
            return
        }
        if (voice && active && target == null && delivery == "inference_transport") return
        if (target == null || delivery != "inference_transport" ||
            clientEventId != target.eventId ||
            (submissionId !== JsUndefined && submissionId != target.submissionId)
        ) {
            val stage = when {
                delivery != "inference_transport" -> "otherDelivery"
                results.contains(clientEventId) -> "resultWithSubmission"
                target != null -> "mismatchedReceipt"
                else -> "unmatchedReceipt"
            }
            onStage?.invoke(stage)
            throw SkydiveException("Invalid Skydive input receipt")
        }
        target.completion?.complete(Unit)
        receipt = null
        timeout?.cancel()
        timeout = null
        if (!active) {
            active = true
            ready()
        }
    }

    /**
     * 处理画面标签更新事件。
     *
     * @param event 标签更新事件
     */
    private suspend fun handleLabelUpdated(event: JSONObject) {
        val rawLabel = event.raw("label")
        val label: Any? = when {
            rawLabel is JSONObject -> {
                val text = rawLabel.raw("text")
                if (text === JsUndefined || text == null) rawLabel else text
            }
            rawLabel === JsUndefined || rawLabel == null -> event.raw("text")
            else -> rawLabel
        }
        if (receipt == null && !disconnected && label is String &&
            label.trim().isNotEmpty() && label.length <= MAX_INSTRUCTION_LENGTH
        ) {
            onLabel?.invoke(label, event.raw("input_video_capture_ntp_ms"))
        }
    }

    /**
     * 登记待确认回执并发送状态事件。
     *
     * @param body 事件主体
     */
    private fun sendResult(body: JSONObject) {
        val eventId = randomUuid()
        results.add(eventId)
        if (results.size > MAX_RESULTS) throw SkydiveException("Command session limit reached")
        send(mergeJson(body, JSONObject().put("event_id", eventId)))
    }

    /**
     * 创建握手或重连超时任务。
     *
     * @param reason 超时错误描述
     * @return 超时任务句柄
     */
    private fun deadline(
        reason: String = INPUT_HANDSHAKE_TIMEOUT,
    ): SkydiveCancellable {
        return scheduler.schedule(timing.skydiveHandshakeMs) {
            stop()
            close(SkydiveException(reason))
        }
    }

    /**
     * 生成输入事件标识并发送输入追加事件。
     *
     * @param text 输入文本
     * @param completion 输入确认信号
     */
    private fun submit(text: String, completion: CompletableDeferred<Unit>?) {
        val eventId = randomUuid()
        val submissionId = randomUuid()
        receipt = Receipt(eventId, submissionId, completion)
        send(
            JSONObject()
                .put("type", "input.text.append")
                .put("source", "typed")
                .put("text", text)
                .put("event_id", eventId)
                .put("submission_id", submissionId),
        )
    }

    /**
     * 转换服务端错误事件为脱敏协议异常。
     *
     * @param event 服务端错误事件
     * @param beforeCreation 是否发生在会话创建之前
     * @return 服务端协议异常
     */
    private fun serviceError(event: JSONObject, beforeCreation: Boolean): SkydiveServiceException {
        val errorValue = event.raw("error")
        val code: Any?
        val message: Any?
        if (errorValue === JsUndefined || errorValue == null) {
            code = event.raw("code")
            message = event.raw("message")
        } else if (errorValue is JSONObject) {
            code = errorValue.raw("code")
            message = errorValue.raw("message")
        } else {
            code = JsUndefined
            message = JsUndefined
        }
        val reason = listOf(code, message, errorValue)
            .filterIsInstance<String>()
            .joinToString(" ")
            .lowercase()
        val terms = reason.split(Regex("[^a-z]+"))
        val categories = SERVICE_ERROR_CATEGORIES.filter { terms.contains(it) }
        val summary = "Skydive service error" +
            if (categories.isEmpty()) "" else " (${categories.joinToString(",")})"
        val errorCode = when {
            beforeCreation && categories.contains("platform") -> "SKYDIVE_PLATFORM"
            beforeCreation && ACCESS_ERROR_PATTERN.containsMatchIn(terms.joinToString(" ")) -> "SKYDIVE_ACCESS"
            else -> null
        }
        return SkydiveServiceException(summary, errorCode)
    }

    /**
     * 校验输入指令文本。
     *
     * @param value 待校验指令
     */
    private fun validateInstruction(value: Any?) {
        if (value !is String || value.trim().isEmpty() || value.length > MAX_INSTRUCTION_LENGTH) {
            throw SkydiveException("A typed Skydive instruction is required")
        }
    }

    /**
     * 校验并返回会话或调用标识。
     *
     * @param value 原始标识
     * @param kind 标识类别名称
     * @return 合法标识
     */
    private fun identifier(value: Any?, kind: String): String {
        if (value !is String || value.trim().isEmpty() || value.length > MAX_IDENTIFIER_LENGTH) {
            throw SkydiveException("Invalid Skydive $kind ID")
        }
        return value
    }
}
