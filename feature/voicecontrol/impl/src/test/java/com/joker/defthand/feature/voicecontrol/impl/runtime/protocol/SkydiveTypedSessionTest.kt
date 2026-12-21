/**
 * Skydive 有类型会话状态机单元测试
 *
 * 覆盖握手校验、启动错误分类、回执精确匹配、工具声明失败、批处理结束与断开恢复行为。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 会话状态机行为测试集合。
 */
class SkydiveTypedSessionTest {
    /**
     * 会话测试夹具。
     *
     * @param scope 测试协程作用域
     * @param handler 命令批处理回调，默认立即报告单条成功结果
     */
    private class Harness(
        val scope: TestScope,
        handler: (suspend (JSONObject, ((JSONObject, Boolean) -> Unit)?, Boolean) -> JSONObject?)? = null,
    ) {
        val sent: MutableList<JSONObject> = mutableListOf()
        val calls: MutableList<String> = mutableListOf()
        val stages: MutableList<String> = mutableListOf()
        private val scheduler = scope.skydiveScheduler()
        val client: SkydiveTypedSession = SkydiveTypedSession(
            initialInstruction = "Open Display",
            voice = false,
            send = { sent.add(it) },
            ready = { calls.add("ready") },
            close = { calls.add("close") },
            commands = { event, report, skip ->
                calls.add(event.optString("type"))
                if (handler != null) {
                    handler(event, report, skip)
                } else {
                    report?.invoke(jsonOf("command_id" to "one", "status" to "succeeded"), false)
                    null
                }
            },
            redirect = { calls.add("redirect") },
            linkChanged = { connected -> calls.add(if (connected) "resume" else "pause") },
            onStage = { stages.add(it) },
            timing = SkydiveTiming(),
            scheduler = scheduler,
            randomUuid = sequentialUuid("id"),
        )

        /** 发送合法的 webrtc answer 请求。 */
        fun answer() {
            client.answer(jsonOf(
                "session" to jsonOf("id" to "one"),
                "transport" to jsonOf("type" to "webrtc", "sdp" to "test"),
            ))
        }

        /** 接收服务端会话创建事件。 */
        suspend fun created(id: String = "one") {
            client.receive(jsonOf("type" to "session.created", "session" to jsonOf("id" to id)).toString())
        }

        /** 按首条输入事件构造输入回执并应用覆盖字段。 */
        suspend fun accept(overrides: JSONObject = JSONObject()) {
            val event = jsonOf(
                "type" to "input.accepted",
                "delivery" to "inference_transport",
                "client_event_id" to sent[0].raw("event_id"),
                "submission_id" to sent[0].raw("submission_id"),
            )
            client.receive(withOverrides(event, overrides).toString())
        }
    }

    /** 构造命令批事件。 */
    private fun batch(sequence: Int, vararg updates: JSONObject): JSONObject =
        jsonOf("type" to "computer.commands", "batch_seq" to sequence, "updates" to JSONArray(updates.toList()))

    /** 校验 answer 字段与语音空指令约束。 */
    @Test
    fun answerValidation() = runTest {
        assertFailsWith<SkydiveException> {
            SkydiveTypedSession(" ", false, {}, {}, {}, { _, _, _ -> null }, {}, {}, timing = SkydiveTiming(), scheduler = skydiveScheduler())
        }
        assertFailsWith<SkydiveException> {
            SkydiveTypedSession("Open", true, {}, {}, {}, { _, _, _ -> null }, {}, {}, timing = SkydiveTiming(), scheduler = skydiveScheduler())
        }
        val harness = Harness(this)
        assertFailsWith<SkydiveException> { harness.client.answer(null) }
        assertFailsWith<SkydiveException> { harness.client.answer(jsonOf("transport" to jsonOf("type" to "webrtc", "sdp" to "test"))) }
        val invalidBodies = listOf(
            jsonOf("session" to jsonOf("id" to "one"), "transport" to jsonOf("type" to "answer", "sdp" to "test")),
            jsonOf("session" to jsonOf("id" to "one"), "transport" to jsonOf("type" to "webrtc", "sdp" to " ")),
            jsonOf("session" to jsonOf("id" to " "), "transport" to jsonOf("type" to "webrtc", "sdp" to "test")),
            jsonOf("session" to jsonOf("id" to "one"), "transport" to jsonOf("type" to "webrtc", "sdp" to "test", "dcid" to 1)),
        )
        for (body in invalidBodies) assertFailsWith<SkydiveException> { harness.client.answer(body) }
        val response = harness.client.answer(jsonOf(
            "session" to jsonOf("id" to "one"),
            "transport" to jsonOf("type" to "webrtc", "sdp" to "test"),
        ))
        assertEquals("answer", response.getString("type"))
        assertEquals("test", response.getString("sdp"))
        assertFailsWith<SkydiveException> { harness.client.answer(jsonOf("session" to jsonOf("id" to "one"), "transport" to jsonOf("type" to "webrtc", "sdp" to "test"))) }
    }

    /** 语音会话在服务端创建后进入就绪状态，断开时发送关闭事件。 */
    @Test
    fun liveVoiceStartsOnMatchingSession() = runTest {
        val sent = mutableListOf<JSONObject>()
        val calls = mutableListOf<String>()
        val voice = SkydiveTypedSession(
            initialInstruction = JsUndefined,
            voice = true,
            send = { sent.add(it) },
            ready = { calls.add("ready") },
            close = { calls.add("close") },
            commands = { _, _, _ -> null },
            redirect = {},
            linkChanged = {},
            timing = SkydiveTiming(),
            scheduler = skydiveScheduler(),
            randomUuid = sequentialUuid("id"),
        )
        voice.answer(jsonOf("session" to jsonOf("id" to "one"), "transport" to jsonOf("type" to "webrtc", "sdp" to "test")))
        assertEquals(0, sent.size)
        voice.receive(jsonOf("type" to "session.created", "session" to jsonOf("id" to "one")).toString())
        assertEquals(listOf("ready"), calls)
        assertEquals(0, sent.size)
        voice.disconnect()
        assertEquals(1, sent.size)
        assertEquals("session.close", sent[0].getString("type"))
        assertTrue(sent[0].getString("event_id").isNotEmpty())
    }

    /** 启动前服务错误按关键词分类并映射平台错误码。 */
    @Test
    fun startupErrorsAreSanitizedAndClassified() = runTest {
        val harness = Harness(this)
        harness.answer()
        val error = assertFailsWith<SkydiveServiceException> {
            harness.client.receive(jsonOf(
                "type" to "error",
                "error" to jsonOf("code" to "invalid_session", "message" to "private platform detail"),
            ).toString())
        }
        assertEquals("SKYDIVE_PLATFORM", error.code)
        assertEquals("Skydive service error (platform,session,invalid)", error.message)
        harness.created()
        assertTrue(harness.sent.isEmpty())
        assertTrue(harness.calls.isEmpty())
    }

    /** 仅在启动前将权限类错误映射为访问拒绝。 */
    @Test
    fun accessErrorsOnlyMapBeforeCreation() = runTest {
        val cases = listOf(
            Triple("permission_denied", false, "SKYDIVE_ACCESS"),
            Triple("entitlement_required", false, "SKYDIVE_ACCESS"),
            Triple("skydive_not_enabled", false, "SKYDIVE_ACCESS"),
            Triple("access_denied", false, "SKYDIVE_ACCESS"),
            Triple("quota_exceeded", false, null),
            Triple("invalid_access_token", false, null),
            Triple("permission_denied", true, null),
        )
        for ((message, started, expectedCode) in cases) {
            val harness = Harness(this)
            harness.answer()
            if (started) {
                harness.created()
                harness.accept()
            }
            val error = assertFailsWith<SkydiveServiceException> {
                harness.client.receive(jsonOf("type" to "error", "code" to message).toString())
            }
            assertEquals(expectedCode, error.code, message)
        }
    }

    /** 会话标识不匹配或过早到达的事件会被拒绝且不产生输入。 */
    @Test
    fun mismatchedSessionAndPrematureEventsAreRejected() = runTest {
        val wrongSession = "{\"type\":\"session.created\",\"session\":{\"id\":\"two\"}}"
        val events = listOf(
            wrongSession,
            batch(0).toString(),
            jsonOf("type" to "tool.call", "call_id" to "x").toString(),
            jsonOf("type" to "input.accepted", "delivery" to "inference_transport", "client_event_id" to "id1").toString(),
            jsonOf("type" to "closed", "reason" to "server_closed").toString(),
        )
        for (event in events) {
            val harness = Harness(this)
            harness.answer()
            assertFailsWith<SkydiveException> { harness.client.receive(event) }
            harness.created()
            assertTrue(harness.sent.isEmpty(), event)
            assertTrue(harness.calls.isEmpty(), event)
        }
    }

    /** 输入回执必须逐字段匹配当前待确认的提交。 */
    @Test
    fun inputReceiptMatchesSubmissionExactly() = runTest {
        val invalidReceipts: () -> List<JSONObject> = {
            listOf(
                jsonOf("type" to "input.accepted", "delivery" to "queued", "client_event_id" to "id1", "submission_id" to "id2"),
                jsonOf("type" to "input.accepted", "delivery" to "inference_transport", "client_event_id" to "other", "submission_id" to "id2"),
                jsonOf("type" to "input.accepted", "delivery" to "inference_transport", "client_event_id" to "id1", "submission_id" to "other"),
                jsonOf("type" to "session.created", "session" to jsonOf("id" to "one")),
            )
        }
        for (receipt in invalidReceipts()) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            assertFailsWith<SkydiveException> { harness.client.receive(receipt.toString()) }
            harness.accept()
            harness.client.receive(batch(1).toString())
            assertEquals(1, harness.sent.size)
            assertTrue(harness.calls.isEmpty())
        }
    }

    /** 输入确认后仅启动一次采集，命令结果使用独立事件标识。 */
    @Test
    fun acknowledgementStartsCaptureOnceAndResultsHaveOwnEvents() = runTest {
        val harness = Harness(this)
        val answer = harness.client.answer(jsonOf(
            "session" to jsonOf("id" to "one"),
            "transport" to jsonOf("type" to "webrtc", "sdp" to "test"),
        ))
        assertEquals("answer", answer.getString("type"))
        assertEquals("test", answer.getString("sdp"))
        harness.created()
        val first = harness.sent[0]
        assertEquals("input.text.append", first.getString("type"))
        assertEquals("typed", first.getString("source"))
        assertEquals("Open Display", first.getString("text"))
        assertTrue(first.getString("event_id").isNotEmpty())
        assertTrue(first.getString("submission_id").isNotEmpty())
        assertTrue(harness.calls.isEmpty())
        harness.accept(jsonOf("submission_id" to JsUndefined))
        harness.client.receive(jsonOf("type" to "telemetry.frame").toString())
        harness.client.receive(jsonOf("type" to "computer.label.updated", "label" to "ignored").toString())
        harness.client.receive(batch(1).toString())
        assertEquals(2, harness.sent.size)
        val result = harness.sent[1]
        assertEquals("computer.command.results", result.getString("type"))
        assertNotEquals(first.getString("event_id"), result.getString("event_id"))
        assertFailsWith<SkydiveException> { harness.accept() }
        harness.client.receive(batch(2).toString())
        assertEquals(listOf("ready", "computer.commands"), harness.calls)
    }

    /** 未声明工具调用返回固定失败结果且不中断打字指令。 */
    @Test
    fun undeclaredToolsFailWithoutInterruptingTypedSession() = runTest {
        val harness = Harness(this)
        harness.answer()
        harness.created()
        harness.accept()
        val delivery = harness.client.append("Go back")
        harness.client.receive(jsonOf("type" to "tool.call", "call_id" to "test", "name" to "js").toString())
        val result = harness.sent[2]
        val expected = jsonOf(
            "type" to "tool.result.submit",
            "call_id" to "test",
            "status" to "failed",
            "output" to "Tool not declared by Skydive.",
            "event_id" to result.getString("event_id"),
        )
        assertEquals(expected.toString(), result.toString())
        assertNotEquals(harness.sent[1].getString("event_id"), result.getString("event_id"))
        harness.client.receive(jsonOf(
            "type" to "input.accepted",
            "delivery" to "inference_transport",
            "client_event_id" to result.getString("event_id"),
        ).toString())
        assertEquals("resultReceipt", harness.stages.last())
        assertFailsWith<SkydiveException> { harness.client.append("still pending") }
        harness.accept(jsonOf(
            "client_event_id" to harness.sent[1].getString("event_id"),
            "submission_id" to harness.sent[1].getString("submission_id"),
        ))
        delivery.await()
        harness.client.receive(batch(1).toString())
        assertEquals(listOf("ready", "redirect", "computer.commands"), harness.calls)
        assertEquals("computer.command.results", harness.sent[3].getString("type"))
    }

    /** 非法工具调用标识不会发送任何回复。 */
    @Test
    fun malformedToolCallsCannotReply() = runTest {
        val invalidIds: List<Any?> = listOf(JsUndefined, 3, " ", "x".repeat(257))
        for (callId in invalidIds) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            harness.accept()
            val event = jsonOf("type" to "tool.call")
            if (callId !== JsUndefined) event.put("call_id", callId)
            assertFailsWith<SkydiveException> { harness.client.receive(event.toString()) }
            harness.client.receive(batch(1).toString())
            assertEquals(1, harness.sent.size)
            assertEquals(listOf("ready"), harness.calls)
        }
    }

    /** 结果回执不能启动采集也不能确认后续打字指令。 */
    @Test
    fun resultReceiptsDoNotStartCaptureOrConfirmFollowUps() = runTest {
        val harness = Harness(this)
        harness.answer()
        harness.created()
        harness.accept()
        harness.client.receive(batch(1).toString())
        val delivery = harness.client.append("Go back")
        val result = jsonOf(
            "type" to "input.accepted",
            "delivery" to "inference_transport",
            "client_event_id" to harness.sent[1].getString("event_id"),
        )
        harness.client.receive(result.toString())
        assertFailsWith<SkydiveException> { harness.client.append("still pending") }
        harness.accept(jsonOf(
            "client_event_id" to harness.sent[2].getString("event_id"),
            "submission_id" to harness.sent[2].getString("submission_id"),
        ))
        delivery.await()
        assertEquals(listOf("ready", "computer.commands", "redirect"), harness.calls)
        assertFailsWith<SkydiveException> { harness.client.receive(result.toString()) }
    }

    /** 终态批次先发送各自结果再触发一次关闭，之后忽略输入。 */
    @Test
    fun terminalUpdatePublishesOwnResultBeforeSingleClose() = runTest {
        val harness = Harness(this) { _, report, _ ->
            report?.invoke(jsonOf("command_id" to "move", "status" to "succeeded"), false)
            report?.invoke(jsonOf("command_id" to "click", "status" to "skipped", "code" to "stale_context"), false)
            report?.invoke(jsonOf("command_id" to "stop", "status" to "succeeded"), true)
            null
        }
        harness.answer()
        harness.created()
        harness.accept()
        harness.client.receive(batch(1).toString())
        harness.client.receive(batch(2).toString())
        harness.client.disconnect()
        assertEquals(listOf("ready", "computer.commands", "close"), harness.calls)
        val types = harness.sent.map { it.optString("type") }
        assertEquals(
            listOf(
                "input.text.append",
                "computer.command.results",
                "computer.command.results",
                "computer.command.results",
                "session.close",
            ),
            types,
        )
        assertEquals(harness.sent.size, harness.sent.map { it.getString("event_id") }.toSet().size)
        val results = harness.sent.subList(1, 4).map { it.getJSONArray("results").getJSONObject(0).toString() }
        assertEquals(
            listOf(
                jsonOf("command_id" to "move", "status" to "succeeded").toString(),
                jsonOf("command_id" to "click", "status" to "skipped", "code" to "stale_context").toString(),
                jsonOf("command_id" to "stop", "status" to "succeeded").toString(),
            ),
            results,
        )
    }

    /** 等待输入期间关闭会话会丢弃迟到结果且不再发送命令结果。 */
    @Test
    fun closeDuringInputDropsLateResult() = runTest {
        val pending = CompletableDeferred<JSONObject>()
        val harness = Harness(this) { _, report, _ ->
            report?.invoke(pending.await(), false)
            null
        }
        harness.answer()
        harness.created()
        harness.accept()
        val result = async { harness.client.receive(batch(1).toString()) }
        runCurrent()
        harness.client.receive(jsonOf("type" to "closed", "reason" to "server_closed").toString())
        pending.complete(jsonOf("command_id" to "late", "status" to "succeeded"))
        result.await()
        harness.client.receive(batch(2).toString())
        assertEquals(1, harness.sent.size)
        assertEquals(listOf("ready", "computer.commands", "close"), harness.calls)
    }

    /** 非法消息与不支持事件终止会话且错误不反射原始内容。 */
    @Test
    fun malformedMessagesStopSessionWithoutReflectingPayload() = runTest {
        val data = listOf(
            "private sample",
            "α".repeat(32769),
            jsonOf("type" to "error", "message" to "private sample").toString(),
            jsonOf("type" to "unsupported").toString(),
        )
        for (item in data) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            harness.accept()
            val error = assertFailsWith<SkydiveException> { harness.client.receive(item) }
            assertFalse(error.message.orEmpty().contains("private sample"))
            harness.client.receive(batch(1).toString())
            assertEquals(listOf("ready"), harness.calls)
        }
    }

    /** 握手超时只发生在确认前，确认后定时器取消。 */
    @Test
    fun handshakeExpiresOnlyBeforeAcknowledgement() = runTest {
        val limit = SkydiveTiming().skydiveHandshakeMs
        for (approved in listOf(false, true)) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            advanceTimeBy(limit - 1)
            runCurrent()
            assertEquals(emptyList(), harness.calls)
            if (approved) harness.accept()
            advanceTimeBy(1)
            runCurrent()
            if (!approved) harness.accept()
            assertEquals(listOf(if (approved) "ready" else "close"), harness.calls)
            harness.client.stop()
        }
    }

    /** 本地停止只发送一次关闭事件并忽略迟到回执。 */
    @Test
    fun localStopSendsSingleCloseAndDropsLateMessages() = runTest {
        val harness = Harness(this)
        harness.answer()
        harness.created()
        harness.client.disconnect()
        harness.client.disconnect()
        harness.accept()
        harness.client.receive(batch(1).toString())
        assertEquals(listOf("input.text.append", "session.close"), harness.sent.map { it.getString("type") })
        assertTrue(harness.sent[1].getString("event_id").isNotEmpty())
        assertTrue(harness.calls.isEmpty())
    }

    /** 追加输入复用会话、刷新回执并等待确认后结果。 */
    @Test
    fun steeringReusesSessionWithFreshReceipt() = runTest {
        val harness = Harness(this)
        assertFailsWith<SkydiveException> { harness.client.append("early") }
        harness.answer()
        harness.created()
        harness.accept()
        assertFailsWith<SkydiveException> { harness.client.append("  ") }
        val delivered = harness.client.append("Go back")
        assertFailsWith<SkydiveException> { harness.client.append("again") }
        assertEquals(listOf("ready", "redirect"), harness.calls)
        assertEquals(2, harness.sent.size)
        assertEquals("Go back", harness.sent[1].getString("text"))
        assertNotEquals(harness.sent[0].getString("event_id"), harness.sent[1].getString("event_id"))
        assertNotEquals(harness.sent[0].getString("submission_id"), harness.sent[1].getString("submission_id"))
        harness.accept(jsonOf(
            "client_event_id" to harness.sent[1].getString("event_id"),
            "submission_id" to harness.sent[1].getString("submission_id"),
        ))
        delivered.await()
        harness.client.receive(batch(1).toString())
        assertEquals(listOf("ready", "redirect", "computer.commands"), harness.calls)
        harness.client.disconnect()
        assertFailsWith<SkydiveException> { harness.client.append("late") }
    }

    /** 短暂断链只暂停一次并在恢复后继续完成排队输入。 */
    @Test
    fun briefDisconnectPausesAndRecoversWithoutReplay() = runTest {
        val harness = Harness(this)
        harness.answer()
        harness.created()
        harness.accept()
        harness.client.connection("disconnected")
        harness.client.connection("disconnected")
        val queued = async { harness.client.append("wait") }
        runCurrent()
        advanceTimeBy(SkydiveTiming().skydiveHandshakeMs - 1)
        runCurrent()
        harness.client.connection("connected")
        harness.client.connection("connected")
        assertEquals(listOf("ready", "pause", "resume"), harness.calls)
        assertEquals(1, harness.sent.size)
        advanceTimeBy(SkydiveTiming().skydiveHandshakeMs)
        assertEquals(listOf("ready", "pause", "resume", "redirect"), harness.calls)
        assertEquals(2, harness.sent.size)
        harness.accept(jsonOf(
            "client_event_id" to harness.sent[1].getString("event_id"),
            "submission_id" to harness.sent[1].getString("submission_id"),
        ))
        queued.await()
        harness.client.disconnect()
    }

    /** 断链超时、链路失败、服务端关闭与本地停止都会立即终止会话。 */
    @Test
    fun outageDeadlineAndFailedLinksAreFinal() = runTest {
        for (action in listOf("timeout", "failed", "closed", "stop")) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            harness.accept()
            harness.client.connection("disconnected")
            when (action) {
                "timeout" -> {
                    advanceTimeBy(SkydiveTiming().skydiveHandshakeMs - 1)
                    runCurrent()
                    harness.client.connection("disconnected")
                    assertEquals(listOf("ready", "pause"), harness.calls)
                    advanceTimeBy(1)
                    runCurrent()
                }
                "stop" -> harness.client.disconnect()
                else -> harness.client.connection(action)
            }
            val expected = if (action == "stop") listOf("ready", "pause") else listOf("ready", "pause", "close")
            assertEquals(expected, harness.calls)
            harness.client.connection("connected")
            advanceTimeBy(SkydiveTiming().skydiveHandshakeMs)
            runCurrent()
            harness.client.receive(batch(1).toString())
            assertEquals(expected, harness.calls)
            val closes = harness.sent.count { it.optString("type") == "session.close" }
            assertEquals(if (action == "stop") 1 else 0, closes)
        }
    }

    /** 待确认输入在回执失效、断链、停止或超时时仅失败一次。 */
    @Test
    fun pendingInstructionEndsOnceOnFailure() = runTest {
        for (action in listOf("stale", "disconnected", "stop", "timeout")) {
            val harness = Harness(this)
            harness.answer()
            harness.created()
            harness.accept()
            val pending = async { harness.client.append("Go back") }
            runCurrent()
            val completion = pending.await()
            when (action) {
                "stale" -> assertFailsWith<SkydiveException> { harness.accept() }
                "stop" -> harness.client.disconnect()
                "disconnected" -> harness.client.connection("disconnected")
                "timeout" -> {
                    advanceTimeBy(SkydiveTiming().skydiveHandshakeMs)
                    runCurrent()
                }
            }
            val error = assertFailsWith<SkydiveException> { completion.await() }
            assertTrue(error.message.orEmpty().contains("before input receipt"), action)
            harness.client.receive(batch(1).toString())
            assertFalse(harness.calls.contains("computer.commands"), action)
            assertEquals(2, harness.sent.count { it.optString("type") == "input.text.append" }, action)
        }
    }
}
