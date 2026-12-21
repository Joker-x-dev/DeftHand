/**
 * Skydive 协议内核宿主单元测试
 *
 * 覆盖协议线程装配、画面帧注入、本地动作分发回执与结束原因映射。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 协议内核宿主行为测试集合。
 */
class VoiceControlProtocolEngineTest {
    /**
     * 引擎测试夹具，收集协议输出与结束回调。
     *
     * @param task 启动任务文本，空字符串表示语音模式
     * @param ink 是否启用标注扩展
     */
    private class Harness(task: String = "Open Display", ink: Boolean = false) : AutoCloseable {
        /** 协议线程发出的远端事件文本队列。 */
        val sent = LinkedBlockingQueue<String>()

        /** 采集激活通知闩锁。 */
        val activated = CountDownLatch(1)

        /** 最近一次本地动作方法名。 */
        val dispatchMethod = AtomicReference<String>()

        /** 本地动作分发完成闩锁。 */
        val dispatched = CountDownLatch(1)

        /** 最近一次本地动作参数。 */
        val dispatchParams = AtomicReference<JSONObject>()

        /** 最近一次本地动作回执函数。 */
        val dispatchReply = AtomicReference<(Boolean) -> Unit>()

        /** 会话结束结果队列。 */
        val outcomes = LinkedBlockingQueue<VoiceControlProtocolOutcome>()

        /** 被测协议引擎。 */
        val engine = VoiceControlProtocolEngine(
            onSend = { sent.add(it) },
            onActivate = { activated.countDown() },
            onEnd = { outcomes.add(it) },
            onDispatch = { method, params, reply ->
                if (method == "skydive_cursor") {
                    // 光标展示不阻塞后续点击动作
                    reply(true)
                } else {
                    dispatchMethod.set(method)
                    dispatchParams.set(params)
                    dispatchReply.set(reply)
                    dispatched.countDown()
                }
            },
            timing = SkydiveTiming(),
        )

        init {
            engine.start("session-1", task, ink)
        }

        /** 取出下一条协议输出并解析为对象。 */
        fun takeEvent(): JSONObject {
            val text = sent.poll(5, TimeUnit.SECONDS)
                ?: error("Timed out waiting for protocol event, outcomes=${outcomes.toList()}")
            return JSONObject(text)
        }

        /** 关闭引擎。 */
        override fun close() {
            engine.close()
        }
    }

    /** 启动会话后完成握手、注入画面并为本地动作回传执行结果。 */
    @Test
    fun sessionFlowDispatchesInputAndReturnsResults() = runBlocking {
        Harness().use { harness ->
            harness.engine.postEvent(jsonOf("type" to "session.created", "session" to jsonOf("id" to "session-1")).toString())
            val input = harness.takeEvent()
            assertEquals("input.text.append", input.getString("type"))
            assertEquals("Open Display", input.getString("text"))
            harness.engine.postEvent(
                jsonOf(
                    "type" to "input.accepted",
                    "delivery" to "inference_transport",
                    "client_event_id" to input.getString("event_id"),
                    "submission_id" to input.getString("submission_id"),
                ).toString(),
            )
            assertTrue(harness.activated.await(5, TimeUnit.SECONDS))

            val stamp = 4_000_000_000_000L
            harness.engine.postFrame(
                jsonOf(
                    "frame_id" to 1L,
                    "width" to 540,
                    "height" to 1212,
                    "input_window" to 7L,
                    "input_video_capture_ntp_ms" to stamp,
                ),
            )
            val updates = listOf(
                jsonOf(
                    "op" to "ready",
                    "command_id" to "move",
                    "input_video_capture_ntp_ms" to stamp,
                    "command" to jsonOf(
                        "type" to "computer.move",
                        "x" to jsonOf("absolute" to 17),
                        "y" to jsonOf("absolute" to 100),
                    ),
                ),
                jsonOf(
                    "op" to "ready",
                    "command_id" to "tap",
                    "input_video_capture_ntp_ms" to stamp,
                    "command" to jsonOf("type" to "computer.click", "button" to "left"),
                ),
            )
            harness.engine.postEvent(
                jsonOf("type" to "computer.commands", "batch_seq" to 0, "updates" to JSONArray(updates)).toString(),
            )

            // 协议线程分发点击，测试线程回传动作成功结果
            assertTrue(harness.dispatched.await(5, TimeUnit.SECONDS))
            val method = harness.dispatchMethod.get()
            assertEquals("click", method)
            val params = harness.dispatchParams.get()
            assertNotNull(params)
            assertEquals("phone", params.raw("app"))
            assertEquals(7L, jsSafeLong(params.raw("input_window")))
            assertEquals(17.0, jsNumber(params.raw("x")))
            assertEquals(100.0, jsNumber(params.raw("y")))
            assertEquals("left", params.raw("mouse_button"))
            harness.dispatchReply.get()?.invoke(true)

            // 会话按单条结果逐事件回传，移动与点击各对应一条结果
            val first = harness.takeEvent()
            val second = harness.takeEvent()
            for ((event, commandId) in listOf(first to "move", second to "tap")) {
                assertEquals("computer.command.results", event.getString("type"))
                val array = event.getJSONArray("results")
                assertEquals(1, array.length())
                assertEquals(commandId, array.getJSONObject(0).raw("command_id"))
                assertEquals("succeeded", array.getJSONObject(0).raw("status"))
                assertEquals(0, event.getJSONArray("held_modifiers").length())
            }
            assertTrue(harness.outcomes.isEmpty())
        }
    }

    /** 启动前权限错误映射为访问拒绝结束原因。 */
    @Test
    fun startupAccessErrorMapsToAccessDenied() = runBlocking {
        Harness(task = "").use { harness ->
            harness.engine.postEvent(
                jsonOf("type" to "error", "code" to "permission_denied", "message" to "no access").toString(),
            )
            assertEquals(
                VoiceControlProtocolOutcome.ACCESS_DENIED,
                harness.outcomes.poll(5, TimeUnit.SECONDS),
            )
            assertTrue(harness.outcomes.isEmpty())
        }
    }

    /** 显式关闭引擎不触发会话结束回调。 */
    @Test
    fun closeDoesNotNotifyEnd() = runBlocking {
        val harness = Harness()
        harness.close()
        Thread.sleep(100)
        assertTrue(harness.outcomes.isEmpty())
    }
}
