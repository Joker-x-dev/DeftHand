package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject

/**
 * Skydive 命令事件与指令序列状态机。
 *
 * 负责批次校验、预览累积、安全挂起、串行投递以及结果回执，
 * 保证只有完整且未被取消的 ready 命令可以进入执行器。
 *
 * @param timing 协议时序参数
 * @param execute 设备命令执行器
 * @param stop 停止流并释放输入资源
 * @param resetCursor 复位光标并可选停止语音输入
 * @param endVoiceTurn 结束当前语音轮次的回调
 * @param holding 当前编辑器按键保持状态的来源
 * @author Joker.X
 */
internal class SkydiveCommandEvents(
    private val timing: SkydiveTiming,
    private val execute: suspend (
        command: JSONObject,
        commandId: Long,
        stamp: Long,
        previousTap: SkydiveTap?,
    ) -> SkydiveCommandResult,
    private val stop: (Boolean) -> CompletableDeferred<Unit>,
    private val resetCursor: (Boolean) -> Unit,
    private val endVoiceTurn: (() -> Unit)?,
    private val holding: () -> String?,
) {

    /** 最近处理的批次序号，未收到批次时为 null。 */
    private var lastBatch: Long? = null

    /** 已执行命令的递增序号。 */
    private var serial: Long = 0

    /** 是否仍有较早批次正在投递。 */
    private var busy: Boolean = false

    /** 当前安全检査标识，null 表示未处于安全检査。 */
    private var check: String? = null

    /** 指令序列修订号，中断或取消会递增。 */
    private var revisionCounter: Long = 0

    /** 串行投递尾节点。 */
    private var tail: Tail? = null

    /** 等待尾节点的待处理命令数量。 */
    private var waiting: Int = 0

    /** 延迟到当前手势结束后发送的回执队列。 */
    private val deferredReports = ArrayDeque<() -> Unit>()

    /** 正在累积中的命令预览，null 值表示已中断但仍保留标识。 */
    private val pending = LinkedHashMap<String, PendingEntry?>()

    /** 已结束命令标识集合。 */
    private val completed = LinkedHashSet<String>()

    /** 处于排队状态的修饰键保持命令标识。 */
    private val queuedHolds = LinkedHashSet<String>()

    /** 生成安全与命令标识集合中的热键名称。 */
    private val shortcutNames = setOf("select_all", "undo", "redo", "copy", "cut", "paste")

    /**
     * 串行投递队列节点。
     *
     * @param kind 队列类别
     * @param done 节点完成信号
     */
    private class Tail(val kind: String?, val done: CompletableDeferred<Unit>)

    /**
     * 命令预览状态。
     *
     * @param stamp 画面时间戳
     * @param type 命令类型
     * @param text 累积文本
     * @param points 累积标注点数
     */
    private class PendingEntry(
        var stamp: Any?,
        val type: Any?,
        var text: String = "",
        var points: Int = 0,
    )

    /**
     * 待投递的 ready 命令记录。
     *
     * @param id 命令标识
     * @param command 完整命令对象
     * @param stamp 画面时间戳
     * @param terminal 是否为终止命令
     */
    private class ReadyEntry(
        val id: String,
        val command: JSONObject? = null,
        val stamp: Any? = JsUndefined,
        val terminal: Boolean = false,
    )

    /** 是否处于安全检査暂停状态。 */
    val paused: Boolean
        get() = check != null

    /** 当前指令序列修订号。 */
    val revision: Long
        get() = revisionCounter

    /**
     * 校验并返回事件标识。
     *
     * @param id 原始标识
     * @return 合法标识
     */
    private fun identifier(id: Any?): String {
        if (id !is String || id.isEmpty() || id.length > 256) {
            throw SkydiveException("Invalid event identifier")
        }
        return id
    }

    /**
     * 中断当前指令序列并保留待取消预览标识。
     *
     * @param voiceStop 是否因语音停止触发
     */
    fun interrupt(voiceStop: Boolean = false) {
        revisionCounter++
        queuedHolds.clear()
        resetCursor(voiceStop && pending.isEmpty())
        // 仅保留标识，已投递预览的命令只能以 ready 结束或取消结束
        for (id in pending.keys) pending[id] = null
    }

    /**
     * 判断命令类型是否会打断当前输入序列。
     *
     * @param type 命令类型
     * @return 需要打断时返回 true
     */
    private fun breaksSequence(type: Any?): Boolean {
        if (type == null || type === JsUndefined) return true
        if (type == "computer.move" || type == "computer.drag" || type == "computer.release") return true
        if (type != "computer.hold" && type != "computer.press" &&
            type != "computer.hotkey" && type != "computer.sleep"
        ) return false
        return holding() == "editing" || tail?.kind == "editing" || queuedHolds.isNotEmpty()
    }

    /**
     * 将更新列表解析为待投递的 ready 命令。
     *
     * @param updates 批次更新列表
     * @param skip 是否跳过批次内全部命令
     * @return 待投递命令列表
     */
    private fun collect(updates: List<Any?>, skip: Boolean): List<ReadyEntry> {
        val ready = ArrayList<ReadyEntry>()
        for (rawUpdate in updates) {
            val update = rawUpdate as? JSONObject
                ?: throw SkydiveException("Invalid command batch")
            val op = update.raw("op")
            val id = identifier(update.raw("command_id"))
            val command = update.raw("command") as? JSONObject
            val commandType = if (command == null) JsUndefined else command.raw("type")
            val terminal = commandType == "computer.stop" || commandType == "computer.hangup"
            if (completed.contains(id)) throw SkydiveException("Command already ended")
            if (completed.size >= 65536 || (!pending.containsKey(id) && pending.size >= 128)) {
                throw SkydiveException("Command session limit reached")
            }
            if (skip && !(op == "ready" && terminal)) {
                if (op == "begin" || op == "delta") {
                    pending[id] = null
                } else {
                    if (op == "ready") ready.add(ReadyEntry(id))
                    pending.remove(id)
                    completed.add(id)
                }
                continue
            }
            // 区分未出现的标识与已被中断但仍保留的占位标识
            val previous: Any = if (pending.containsKey(id)) (pending[id] ?: TOMBSTONE) else UNSET
            val previousEntry = previous as? PendingEntry
            val ntp = update.raw("input_video_capture_ntp_ms")
            val stamp: Any? = when {
                ntp !== JsUndefined && ntp != null -> ntp
                previousEntry != null -> previousEntry.stamp
                else -> JsUndefined
            }
            if (op == "cancelled") {
                if (breaksSequence(previousEntry?.type)) interrupt()
                pending.remove(id)
                completed.add(id)
                continue
            }
            if (previous === TOMBSTONE && !terminal) {
                if (op == "delta") continue
                if (op != "ready") throw SkydiveException("Invalid command update")
                pending.remove(id)
                completed.add(id)
                ready.add(ReadyEntry(id))
                continue
            }
            if (op == "begin" && previous === UNSET) {
                pending[id] = PendingEntry(stamp, update.raw("command_type"))
                continue
            }
            if (op == "delta" && previousEntry?.type == "computer.ink" && update.raw("field") == "points") {
                val append = asJsArray(update.raw("append"))
                if (append == null || append.any { it !is String }) {
                    throw SkydiveException("Invalid ink preview")
                }
                previousEntry.points += append.size
                if (previousEntry.points > 4096) throw SkydiveException("Invalid ink preview")
                continue
            }
            if (op == "delta" && previousEntry != null && update.raw("field") == "text") {
                val append = update.raw("append")
                if (append is String) {
                    if (previousEntry.type !== JsUndefined &&
                        previousEntry.type != "computer.text" &&
                        previousEntry.type != "computer.label" &&
                        previousEntry.type != "computer.ink"
                    ) throw SkydiveException("Unexpected typing preview")
                    if (previousEntry.text.length + append.length > 8192) {
                        throw SkydiveException("Oversized typing command")
                    }
                    previousEntry.text += append
                    continue
                }
            }
            if (op != "ready") throw SkydiveException("Invalid command update")
            pending.remove(id)
            completed.add(id)
            if (command == null ||
                (previousEntry != null && previousEntry.type !== JsUndefined &&
                    !jsStrictEquals(previousEntry.type, commandType)) ||
                (previousEntry != null && previousEntry.text.isNotEmpty() &&
                    commandType != "computer.text" && commandType != "computer.label" &&
                    commandType != "computer.ink")
            ) throw SkydiveException("Missing or conflicting command")
            if (commandType == "computer.hold") queuedHolds.add(id)
            ready.add(ReadyEntry(id, command, stamp, terminal))
            if (terminal && (commandType == "computer.hangup" || endVoiceTurn == null)) break
        }
        return ready
    }

    /**
     * 计算当前批次需要串行投递时的队列类别。
     *
     * @param ready 待投递命令列表
     * @return 队列类别，无需串行时返回 null
     */
    private fun continuation(ready: List<ReadyEntry>): String? {
        val types = ready.filter { it.command != null }.map { it.command!!.raw("type") }
        if (types.isEmpty() || (busy && tail == null)) return null
        if (ready.any { it.terminal }) return null
        if (tail?.kind == "sleep" || (tail == null && holding() == null && types.contains("computer.sleep"))) {
            return "sleep"
        }
        if ((tail == null || tail!!.kind == "ink") &&
            types.all { it == "computer.ink" || it == "computer.annotations.clear" }
        ) return "ink"
        var kind: String = tail?.kind ?: holding() ?: "start"
        for (entry in ready) {
            val command = entry.command ?: continue
            val type = command.raw("type")
            // 依赖前序按键结果的批次不在此处解释修饰键状态
            if (kind == "editing" && (type == "computer.sleep" || type == "computer.release" || type == "computer.press")) {
                continue
            }
            val key = command.raw("key")
            val name = command.raw("name")
            if ((kind == "start" || kind == "editing") &&
                (type == "computer.hold" ||
                    (type == "computer.press" && key is String && SkydiveDecoder.chord(key, emptyList()) != null) ||
                    (type == "computer.hotkey" && name is String && shortcutNames.contains(name)))
            ) {
                kind = "editing"
            } else if (kind == "editing" && type == "computer.text") {
                kind = "done"
            } else if (kind == "start" && type == "computer.move") {
                kind = "aim"
            } else if ((kind == "start" || kind == "aim") && type == "computer.drag") {
                kind = "held"
            } else if (kind == "held" && (type == "computer.sleep" || type == "computer.move")) {
                continue
            } else if ((kind == "held" && type == "computer.release") || (kind == "aim" && type == "computer.click")) {
                kind = "done"
            } else {
                return null
            }
        }
        return kind
    }

    /**
     * 接收并处理一个命令事件。
     *
     * @param event 命令事件对象
     * @param report 结果回执回调，null 表示返回批量结果
     * @param skip 是否跳过本批次全部命令
     * @return 无回执回调时返回批量结果对象，否则返回 null
     */
    suspend fun receive(
        event: JSONObject,
        report: ((JSONObject, Boolean) -> Unit)?,
        skip: Boolean = false,
    ): JSONObject? {
        val type = event.raw("type")
        if (type == "computer.safety.started") {
            if (check != null) throw SkydiveException("Overlapping safety checks")
            check = identifier(event.raw("check_id"))
            interrupt()
            return null
        }
        if (type == "computer.safety.finished") {
            if (check == null || !jsStrictEquals(check, event.raw("check_id")) || event.raw("outcome") != "allowed") {
                stop(false).await()
                throw SkydiveException("Safety check did not allow execution")
            }
            check = null
            return null
        }
        if (check != null) throw SkydiveException("Command delivery paused")
        val batch = jsSafeLong(event.raw("batch_seq"))
        val updates = asJsArray(event.raw("updates"))
        if (type != "computer.commands" || batch == null || batch < 0 ||
            (lastBatch != null && batch != lastBatch!! + 1) || updates == null || updates.size > 128
        ) throw SkydiveException("Invalid command batch")
        lastBatch = batch
        val started = if (skip) -1L else revisionCounter
        val ready = collect(updates, skip)
        val kind = continuation(ready)
        if (kind == null) return deliver(ready, report, started)
        if (waiting + ready.size > 128) throw SkydiveException("Too many pending command updates")
        waiting += ready.size
        val prior = tail
        val current = Tail(kind, CompletableDeferred())
        tail = current
        try {
            prior?.done?.await()
            return deliver(ready, report, started)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            interrupt()
            throw error
        } finally {
            waiting -= ready.size
            if (tail === current) tail = null
            current.done.complete(Unit)
        }
    }

    /**
     * 顺序执行本批次 ready 命令并发送回执。
     *
     * @param ready 待投递命令列表
     * @param report 结果回执回调，null 表示返回批量结果
     * @param started 批次开始时的修订号
     * @return 无回执回调时返回批量结果对象，否则返回 null
     */
    private suspend fun deliver(
        ready: List<ReadyEntry>,
        report: ((JSONObject, Boolean) -> Unit)?,
        started: Long,
    ): JSONObject? {
        val occupied = busy
        busy = true
        val results = ArrayList<JSONObject>()
        val wheel = HashSet<Long>()
        var tap: SkydiveTap? = null

        /** 记录命令执行结果并按占用状态决定即时或延迟回执。 */
        fun acknowledge(commandId: String, status: String, terminal: Boolean = false) {
            val result = JSONObject().put("command_id", commandId).put("status", status)
            if (status == "skipped") result.put("code", "stale_context")
            if (status == "failed") result.put("code", "invalid_command")
            if (report == null) {
                results.add(result)
            } else if (occupied && !terminal) {
                if (deferredReports.size >= 128) {
                    throw SkydiveException("Command session limit reached")
                }
                deferredReports.addLast { report(result, false) }
            } else {
                report(result, terminal)
            }
        }

        /** 立即撤销输入并等待流释放后再确认成功回执。 */
        suspend fun finish(id: String) {
            interrupt()
            val released = stop(true)
            try {
                acknowledge(id, "succeeded", true)
            } finally {
                released.await()
            }
        }

        try {
            for (entry in ready) {
                val id = entry.id
                val command = entry.command
                val stamp = entry.stamp
                val terminal = entry.terminal
                if (command?.raw("type") == "computer.hold") queuedHolds.remove(id)
                val previousTap = tap
                tap = null
                val type = command?.raw("type")
                if (command == null || (started != revisionCounter && !terminal)) {
                    acknowledge(id, "skipped")
                    continue
                }
                // 语音停止事件结束当前序列，挂断则立即释放整个会话
                if (type == "computer.stop" && endVoiceTurn != null) {
                    interrupt(voiceStop = true)
                    endVoiceTurn()
                    acknowledge(id, "succeeded")
                    continue
                }
                if (terminal) {
                    finish(id)
                    break
                }
                val stampValue = jsSafeLong(stamp)
                    ?: throw SkydiveException("Invalid command update")
                // 同一画面上的滚轮增量只执行一次
                if (occupied || (type == "computer.scroll" && wheel.contains(stampValue))) {
                    if (breaksSequence(type)) interrupt()
                    acknowledge(id, "skipped")
                    continue
                }
                val result = execute(command, ++serial, stampValue, previousTap)
                tap = result.tap
                if (result.yielded) {
                    finish(id)
                    break
                }
                if (type == "computer.scroll" && !result.noop) wheel.add(stampValue)
                // 先提交当前结果，避免后续不支持的命令抹掉已执行动作的回执
                acknowledge(
                    id,
                    if (result.invalid) "failed" else if (result.interrupted) "skipped" else "succeeded",
                )
            }
            if (report == null) {
                return JSONObject()
                    .put("type", "computer.command.results")
                    .put("results", JSONArray(results))
                    .put("held_modifiers", JSONArray())
            }
            return null
        } finally {
            if (!occupied) {
                busy = false
                val deferred = deferredReports.toList()
                deferredReports.clear()
                for (send in deferred) send()
            }
        }
    }

    /**
     * 解析 JSON 数组字段。
     *
     * @param value 原始字段值
     * @return 元素列表，非数组时返回 null
     */
    private fun asJsArray(value: Any?): List<Any?>? {
        return when (value) {
            is JSONArray -> ArrayList<Any?>(value.length()).apply {
                for (index in 0 until value.length()) add(value.opt(index))
            }
            is List<*> -> value
            else -> null
        }
    }

    /** 待处理映射中缺失键的哨兵。 */
    private companion object {
        /** 表示标识存在且已被中断的占位值。 */
        private val TOMBSTONE: Any = Any()

        /** 表示标识从未出现的占位值。 */
        private val UNSET: Any = Any()
    }
}
