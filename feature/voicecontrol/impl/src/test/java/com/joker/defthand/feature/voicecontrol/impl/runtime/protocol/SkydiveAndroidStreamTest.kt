/**
 * Skydive Android 画面流状态机单元测试
 *
 * 覆盖画面刷新与校验、输入与画面绑定、生命周期失败、Live Voice 旋转、前景/后台标注、
 * 桌面解码与滚轮、安全暂停、批量跳过及预览终态等核心路径。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 画面流状态机行为测试集合。
 */
class SkydiveAndroidStreamTest {
    /**
     * 单次设备 RPC 调用记录。
     *
     * @property op 设备方法名
     * @property params 包含应用标识与流标识的请求参数
     */
    private class Call(val op: String, val params: JSONObject)

    /**
     * 画面流测试夹具。
     *
     * @property stream 已打开的画面流
     * @property calls 按调用顺序记录的设备请求
     */
    private class Fixture(val stream: SkydiveAndroidStream, val calls: MutableList<Call>) {
        /**
         * 直接向画面流提交文本命令。
         *
         * @param command 文本命令
         * @param commandId 命令序号
         * @param frameId 目标画面标识
         * @return 命令执行结果对象
         */
        suspend fun send(command: String, commandId: Long, frameId: Long = 1L): JSONObject =
            stream.execute(
                jsonOf(
                    "command_id" to commandId,
                    "frame_id" to frameId,
                    "command" to command,
                ),
            )
    }

    /** 构造静态 JPEG 画面对象。 */
    private fun frame(id: Long): JSONObject = jsonOf(
        "frame_id" to id,
        "width" to 540,
        "height" to 1212,
        "mimeType" to "image/jpeg",
        "data" to "AQ==",
    )

    /** 构造视频画面对象，包含输入窗口与画面时间戳。 */
    private fun video(
        n: Long,
        window: Long = 7L,
        width: Int = 540,
        height: Int = 1212,
    ): JSONObject = jsonOf(
        "frame_id" to n,
        "width" to width,
        "height" to height,
        "mimeType" to "video/avc",
        "data" to "AQ==",
        "input_window" to window,
        "input_video_capture_ntp_ms" to 4_000_000_000_000L + n,
    )

    /** 构造命令批事件。 */
    private fun commandBatch(seq: Long, vararg updates: JSONObject): JSONObject =
        jsonOf("type" to "computer.commands", "batch_seq" to seq, "updates" to JSONArray(updates.toList()))

    /** 构造带画面时间戳的 ready 命令更新。 */
    private fun ready(commandId: String, command: JSONObject, n: Long = 1L): JSONObject = jsonOf(
        "op" to "ready",
        "command_id" to commandId,
        "command" to command,
        "input_video_capture_ntp_ms" to 4_000_000_000_000L + n,
    )

    /** 构造绝对坐标移动命令。 */
    private fun move(x: Long, y: Long): JSONObject = jsonOf(
        "type" to "computer.move",
        "x" to jsonOf("absolute" to x),
        "y" to jsonOf("absolute" to y),
    )

    /** 构造左键单击命令。 */
    private fun click(): JSONObject = jsonOf("type" to "computer.click", "button" to "left")

    /** 创建默认画面流测试夹具。 */
    private suspend fun TestScope.setup(
        overrides: Map<String, suspend () -> Any?> = emptyMap(),
        retainDisplay: Boolean = false,
        onLabel: ((String) -> Unit)? = null,
    ): Fixture {
        val calls = mutableListOf<Call>()
        var count = 0L
        val scheduler = skydiveScheduler()
        val stream = SkydiveAndroidStream.open(
            app = "example",
            call = rpc@{ method, params ->
                val op = params.raw("method") as? String ?: method
                calls.add(Call(op, params))
                overrides[op]?.let { return@rpc it() }
                if (op == "skydive_open") return@rpc jsonOf("app" to "org.example", "stream_id" to "a")
                if (op == "skydive_frame") return@rpc frame(++count)
                true
            },
            timing = SkydiveTiming(),
            scheduler = scheduler,
            scope = this,
            retainDisplay = retainDisplay,
            onLabel = onLabel,
        )
        return Fixture(stream, calls)
    }

    /** 创建前台 Live Voice 画面流测试夹具。 */
    private suspend fun TestScope.live(
        overrides: Map<String, suspend () -> Any?> = emptyMap(),
    ): Fixture {
        val base = mutableMapOf<String, suspend () -> Any?>()
        var n = 0L
        base["skydive_open"] = {
            jsonOf(
                "app" to "org.example",
                "stream_id" to "voice",
                "foreground" to true,
                "live_voice" to true,
                "ink" to true,
            )
        }
        base["skydive_frame"] = { video(++n) }
        base.putAll(overrides)
        return setup(base)
    }

    /** 从批量结果中提取首条结果。 */
    private fun firstResult(reply: JSONObject?): JSONObject =
        reply!!.getJSONArray("results").getJSONObject(0)

    /** 静态 JPEG 画面可通过刷新更新输入窗口，连续重复帧视为非法。 */
    @Test
    fun staticJpegRefreshCanChangeFocus() = runTest {
        var target = 1L
        val fx = setup(
            mapOf(
                "skydive_frame" to {
                    jsonOf(
                        "frame_id" to 1L,
                        "width" to 540,
                        "height" to 1212,
                        "mimeType" to "image/jpeg",
                        "data" to "AQ==",
                        "sync_requested" to true,
                        "input_window" to target,
                    )
                },
            ),
        )
        val first = fx.stream.next() as JSONObject
        assertEquals(1L, jsSafeLong(first.raw("input_window")))
        target = 2L
        val second = fx.stream.next() as JSONObject
        assertEquals(2L, jsSafeLong(second.raw("input_window")))
        val error = assertFailsWith<SkydiveException> { fx.stream.next() }
        assertTrue(error.message.orEmpty().contains("Invalid frame"))
    }

    /** 输入必须绑定当前画面、应用与画面时间戳，并按顺序执行。 */
    @Test
    fun inputBelongsToCurrentPicturePackageAndLease() = runTest {
        val fx = setup()
        assertTrue(assertFailsWith<SkydiveException> { fx.send("click", 0) }.message.orEmpty().contains("Stale"))
        fx.stream.next()
        assertTrue(assertFailsWith<SkydiveException> { fx.send("click", 1) }.message.orEmpty().contains("Move"))
        assertTrue(assertFailsWith<SkydiveException> { fx.send("move 540,0", 2) }.message.orEmpty().contains("outside"))
        fx.send("move 17,100", 3)
        fx.send("click", 4)
        val click = fx.calls.last()
        assertEquals("click", click.op)
        assertEquals(17.0, jsNumber(click.params.raw("x")))
        assertEquals(100.0, jsNumber(click.params.raw("y")))
        assertEquals("left", click.params.raw("mouse_button"))
        assertTrue(assertFailsWith<SkydiveException> { fx.send("click", 4) }.message.orEmpty().contains("order"))
        fx.stream.next()
        assertEquals("skydive_frame", fx.calls.last().op)
        assertEquals(1L, jsSafeLong(fx.calls.last().params.raw("after")))
        assertTrue(assertFailsWith<SkydiveException> { fx.send("click", 5) }.message.orEmpty().contains("Stale"))
        fx.send("scroll-350", 6, 2)
        val scroll = fx.calls.last()
        assertEquals(17L, jsSafeLong(scroll.params.raw("from_x")))
        assertEquals(350L, jsSafeLong(scroll.params.raw("from_y")))
        assertEquals(17L, jsSafeLong(scroll.params.raw("to_x")))
        assertEquals(0L, jsSafeLong(scroll.params.raw("to_y")))
        fx.send("drag 50,16", 7, 2)
        assertEquals(50L, jsSafeLong(fx.calls.last().params.raw("to_x")))
        fx.send("key Back", 8, 2)
        assertEquals("press_key", fx.calls.last().op)
        fx.send("text ☀️", 9, 2)
        assertEquals("☀️", fx.calls.last().params.raw("text"))
        assertTrue(assertFailsWith<SkydiveInvalidCommand> { fx.send("text x\nclick", 10, 2) }.message.orEmpty().contains("Invalid"))
        assertTrue(assertFailsWith<SkydiveInvalidCommand> { fx.send("display.release", 11, 2) }.message.orEmpty().contains("Unsupported"))
        fx.stream.stop()
        assertEquals("skydive_stop", fx.calls.last().op)
    }

    /** 待完成的画面读取不阻塞命令，停止后迟到画面被拒绝。 */
    @Test
    fun pendingFrameDoesNotSerializeInputAndStopDropsResult() = runTest {
        val pending = CompletableDeferred<Any?>()
        var first = true
        val fx = setup(
            mapOf(
                "skydive_frame" to {
                    if (first) {
                        first = false
                        frame(1)
                    } else {
                        pending.await()
                    }
                },
            ),
        )
        fx.stream.next()
        val read = async { runCatching { fx.stream.next() } }
        runCurrent()
        assertTrue(assertFailsWith<SkydiveException> { fx.stream.next() }.message.orEmpty().contains("pending"))
        fx.send("key Back", 1)
        fx.stream.stop()
        pending.complete(frame(2))
        runCurrent()
        assertTrue((read.await().exceptionOrNull() as? SkydiveException)?.message.orEmpty().contains("closed"))
        assertTrue(assertFailsWith<SkydiveException> { fx.send("key Back", 2) }.message.orEmpty().contains("closed"))
        assertEquals(1, fx.calls.count { it.op == "skydive_stop" })
    }

    /** 命令失败后停止画面流且不重放，缺少可用显示时拒绝打开。 */
    @Test
    fun inputFailureNeverReplaysAndOpenRequiresDisplay() = runTest {
        val fx = setup(mapOf("press_key" to { throw IllegalStateException("lost lease") }))
        fx.stream.next()
        val failed = assertFailsWith<IllegalStateException> { fx.send("key Back", 1) }
        assertEquals("lost lease", failed.message)
        assertTrue(assertFailsWith<SkydiveException> { fx.send("key Back", 2) }.message.orEmpty().contains("closed"))
        assertEquals(1, fx.calls.count { it.op == "press_key" })
        val openFailure = assertFailsWith<SkydiveException> {
            setup(mapOf("skydive_open" to { jsonOf("app" to "org.example") }))
        }
        assertTrue(openFailure.message.orEmpty().contains("live agent"))
    }

    /** 几何尺寸变化或帧号回退终止画面流。 */
    @Test
    fun geometryChangeAndRegressingIdsEndStream() = runTest {
        val cases = listOf(
            frame(1),
            jsonOf(
                "frame_id" to 2L,
                "width" to 1212,
                "height" to 540,
                "mimeType" to "image/jpeg",
                "data" to "AQ==",
            ),
        )
        for (bad in cases) {
            val frames = mutableListOf(frame(1), bad)
            val fx = setup(mapOf("skydive_frame" to { frames.removeAt(0) }))
            fx.stream.next()
            val error = assertFailsWith<SkydiveException> { fx.stream.next() }
            val message = error.message.orEmpty()
            assertTrue(message.contains("Invalid") || message.contains("geometry"), message)
            assertTrue(assertFailsWith<SkydiveException> { fx.stream.next() }.message.orEmpty().contains("closed"))
        }
    }

    /** 本地 JPEG 画面可直接提供校验后的点击坐标。 */
    @Test
    fun localJpegViewerSuppliesValidatedCoordinates() = runTest {
        val fx = setup()
        fx.stream.next()
        val outside = assertFailsWith<SkydiveInvalidCommand> {
            fx.stream.execute(
                jsonOf(
                    "frame_id" to 1L,
                    "command_id" to 1L,
                    "command" to "click",
                    "x" to -1,
                    "y" to 250,
                ),
            )
        }
        assertTrue(outside.message.orEmpty().contains("outside"))
        fx.stream.execute(
            jsonOf(
                "frame_id" to 1L,
                "command_id" to 1L,
                "command" to "click",
                "x" to 300,
                "y" to 250,
            ),
        )
        val click = fx.calls.last()
        assertEquals("click", click.op)
        assertEquals(300.0, jsNumber(click.params.raw("x")))
        assertEquals(250.0, jsNumber(click.params.raw("y")))
        fx.stream.stop()
    }

    /** Live Voice 旋转后旧画面输入失效，新窗口坐标生效。 */
    @Test
    fun liveRotationRetiresPortraitInput() = runTest {
        val frames = mutableListOf(
            video(1),
            video(2, 8L, 1212, 540),
            video(3, 9L),
        )
        val fx = live(mapOf("skydive_frame" to { frames.removeAt(0) }))
        fx.stream.next(video = true)
        fx.stream.next(video = true)
        val stale = fx.stream.receive(commandBatch(1, ready("old", move(41, 52), 1)), null)
        assertEquals("stale_context", firstResult(stale).raw("code"))
        fx.stream.receive(
            commandBatch(2, ready("wide", move(1100, 250), 2), ready("tap", click(), 2)),
            null,
        )
        fx.stream.next(video = true)
        fx.stream.receive(
            commandBatch(3, ready("tall", move(250, 1100), 3), ready("tap2", click(), 3)),
            null,
        )
        val clicks = fx.calls.filter { it.op == "click" }.map {
            Triple(
                jsNumber(it.params.raw("x")),
                jsNumber(it.params.raw("y")),
                jsSafeLong(it.params.raw("input_window")),
            )
        }
        assertEquals(listOf(Triple(1100.0, 250.0, 8L), Triple(250.0, 1100.0, 9L)), clicks)
        assertFalse(fx.calls.any { it.op == "skydive_stop" })
        fx.stream.stop()
    }

    /** Live 尺寸变化缺少新输入窗口时终止画面流。 */
    @Test
    fun liveResizeWithoutNewWindowFailsClosed() = runTest {
        val frames = mutableListOf(video(1), video(2, 7L, 1212, 540))
        val fx = live(mapOf("skydive_frame" to { frames.removeAt(0) }))
        fx.stream.next(video = true)
        val error = assertFailsWith<SkydiveException> { fx.stream.next(video = true) }
        assertTrue(error.message.orEmpty().contains("geometry"))
    }

    /** 前景标注直接发往当前窗口，不输入设备也不结束批次。 */
    @Test
    fun foregroundLabelsGoToCurrentWindow() = runTest {
        val fx = setup(
            mapOf(
                "skydive_open" to { jsonOf("app" to "org.example", "stream_id" to "a", "foreground" to true) },
                "skydive_frame" to { video(1) },
            ),
            onLabel = { error("foreground label must not yield") },
        )
        fx.stream.next(video = true)
        val label = { text: String -> jsonOf("type" to "computer.label", "text" to text) }
        val outcome = fx.stream.receive(
            commandBatch(
                1,
                ready("blank", label(" ")),
                ready("long", label("x".repeat(8193))),
                ready("ask", label("Which button?")),
                ready("position", move(10, 10)),
                ready("tap", click()),
            ),
            null,
        )
        val statuses = outcome!!.getJSONArray("results").let { array ->
            (0 until array.length()).map { array.getJSONObject(it).raw("status") }
        }
        assertEquals(listOf("failed", "failed", "succeeded", "succeeded", "succeeded"), statuses)
        assertEquals(listOf("skydive_open", "skydive_frame", "skydive_label", "click"), fx.calls.map { it.op })
        val labelParams = fx.calls[2].params
        assertEquals("org.example", labelParams.raw("app"))
        assertEquals("a", labelParams.raw("stream_id"))
        assertEquals(7L, jsSafeLong(labelParams.raw("input_window")))
        assertEquals("Which button?", labelParams.raw("text"))
        fx.stream.stop()
    }

    /** 仅终止批次末尾的非前台标注会让出输入并保留显示。 */
    @Test
    fun backgroundLabelYieldsAndRetainsDisplay() = runTest {
        val labels = mutableListOf<String>()
        val fx = setup(mapOf("skydive_frame" to { video(1) }), retainDisplay = true, onLabel = { labels.add(it) })
        val stamp = jsSafeLong((fx.stream.next(video = true) as JSONObject).raw("input_video_capture_ntp_ms"))!!
        fun begin(commandId: String): JSONObject = jsonOf(
            "op" to "begin",
            "command_id" to commandId,
            "command_type" to "computer.label",
            "input_video_capture_ntp_ms" to stamp,
        )
        fx.stream.receive(
            commandBatch(
                1,
                begin("old"),
                jsonOf("op" to "cancelled", "command_id" to "old"),
                begin("ask"),
                jsonOf("op" to "delta", "command_id" to "ask", "field" to "text", "append" to "preview"),
            ),
            null,
        )
        assertTrue(labels.isEmpty())
        val replies = mutableListOf<Pair<JSONObject, Boolean>>()
        fx.stream.receive(
            commandBatch(
                2,
                ready("ask", jsonOf("type" to "computer.label", "at" to jsonOf("x" to 1, "y" to 1), "text" to "Which button?")),
                ready("next", jsonOf("type" to "computer.press", "key" to "Enter")),
            ),
            { result, terminal -> replies.add(result to terminal) },
        )
        assertEquals(listOf("Which button?"), labels)
        assertEquals(1, replies.size)
        assertEquals("ask", replies[0].first.raw("command_id"))
        assertEquals("succeeded", replies[0].first.raw("status"))
        assertTrue(replies[0].second)
        assertEquals(listOf("skydive_open", "skydive_frame", "skydive_stop"), fx.calls.map { it.op })
        assertEquals(true, fx.calls.last().params.raw("retain_display"))
        assertTrue(assertFailsWith<SkydiveException> { fx.stream.receive(commandBatch(3, ready("late", click())), null) }
            .message.orEmpty().contains("closed"))
    }

    /** 前台绘制需要显式授权，并按顺序执行绘制与清除。 */
    @Test
    fun typedForegroundDrawingRequiresOffer() = runTest {
        val inkText = jsonOf(
            "type" to "computer.ink",
            "tool" to "text1",
            "points" to JSONArray(listOf("150,240")),
            "color" to "blue",
            "size" to 28,
            "text" to "391",
        )
        val stroke = jsonOf(
            "type" to "computer.ink",
            "tool" to "pen",
            "points" to JSONArray(listOf("105,90", "100,95", "105,100")),
            "color" to "blue",
            "size" to 4,
        )
        val clearInk = jsonOf("type" to "computer.annotations.clear")
        for (ink in listOf(true, false)) {
            val fx = live(
                mapOf(
                    "skydive_open" to {
                        jsonOf("app" to "org.example", "stream_id" to "typed", "foreground" to true, "ink" to ink)
                    },
                ),
            )
            fx.stream.next(video = true)
            val commands = listOf(stroke, inkText, clearInk)
            val statuses = commands.mapIndexed { index, command ->
                val reply = fx.stream.receive(commandBatch((index + 1).toLong(), ready(index.toString(), command)), null)
                firstResult(reply).raw("status")
            }
            if (ink) {
                assertEquals(listOf("succeeded", "succeeded", "succeeded"), statuses)
                val marks = fx.calls.drop(2).filter { it.op == "skydive_ink" }.map {
                    it.params.nullable("text") ?: if (it.params.nullable("clear") == true) true else "stroke"
                }
                assertEquals(listOf("stroke", "391", true), marks)
            } else {
                assertEquals(2, fx.calls.size)
                assertEquals(listOf("failed", "failed", "failed"), statuses)
            }
            fx.stream.stop()
        }
    }

    /** 标注输出仅对当前有效且未暂停的画面生效。 */
    @Test
    fun announceEligibilityTracksPicturesAndSafety() = runTest {
        val fx = live()
        fx.stream.announce("early")
        fx.stream.next(video = true)
        fx.stream.announce("Hello")
        fx.stream.receive(jsonOf("type" to "computer.safety.started", "check_id" to "hold"), null)
        fx.stream.announce("paused")
        fx.stream.receive(
            jsonOf("type" to "computer.safety.finished", "check_id" to "hold", "outcome" to "allowed"),
            null,
        )
        fx.stream.redirect(forgetPictures = true)
        fx.stream.announce("gone")
        fx.stream.next(video = true)
        fx.stream.announce("Here", 4_000_000_000_002L)
        val labels = fx.calls.filter { it.op == "skydive_label" }.map {
            it.params.raw("text") to jsSafeLong(it.params.raw("input_window"))
        }
        assertEquals(listOf("Hello" to 7L, "Here" to 7L), labels)
        fx.stream.stop()
    }

    /** 结构化文本保留换行与 Unicode，非法长度或类型仅拒绝当前命令。 */
    @Test
    fun structuredTextPreservesNewlinesAndValidatesLength() = runTest {
        val validFx = setup(mapOf("skydive_frame" to { video(1) }))
        validFx.stream.next(video = true)
        val text = "notes\nclick\r\n☀️"
        validFx.stream.receive(
            commandBatch(0, ready("write", jsonOf("type" to "computer.text", "text" to text))),
            null,
        )
        assertEquals(listOf("skydive_open", "skydive_frame", "type_text"), validFx.calls.map { it.op })
        assertEquals(text, validFx.calls.last().params.raw("text"))
        validFx.stream.stop()
        val invalidTexts: List<Any?> = listOf("", null, 42, "a".repeat(8193))
        for (invalid in invalidTexts) {
            val fx = setup(mapOf("skydive_frame" to { video(1) }))
            fx.stream.next(video = true)
            val reply = fx.stream.receive(
                commandBatch(0, ready("write", jsonOf("type" to "computer.text", "text" to invalid))),
                null,
            )
            assertEquals("invalid_command", firstResult(reply).raw("code"))
            fx.stream.stop()
            assertFalse(fx.calls.any { it.op == "type_text" })
        }
    }

    /** 广告滚轮能力的后台画面单次发出双轴滚轮，同画面重复增量被跳过。 */
    @Test
    fun offscreenWheelScrollsOncePerPicture() = runTest {
        var n = 0L
        val fx = setup(
            mapOf(
                "skydive_open" to { jsonOf("app" to "org.example", "stream_id" to "a", "wheel" to true) },
                "skydive_frame" to { video(++n) },
            ),
        )
        fx.stream.next(video = true)
        val batch = fx.stream.receive(
            commandBatch(
                0,
                ready("aim", move(8, 13)),
                ready("idle", jsonOf("type" to "computer.scroll", "dx" to 0, "dy" to 0)),
                ready("long", jsonOf("type" to "computer.scroll", "dx" to 1600, "dy" to -3200, "x" to 70, "y" to 300)),
                ready("again", jsonOf("type" to "computer.scroll", "dx" to 0, "dy" to -50)),
            ),
            null,
        )
        val statuses = batch!!.getJSONArray("results").let { array ->
            (0 until array.length()).map { array.getJSONObject(it).raw("status") }
        }
        assertEquals(listOf("succeeded", "succeeded", "succeeded", "skipped"), statuses)
        val scrolls = fx.calls.filter { it.op == "skydive_scroll" }
        assertEquals(1, scrolls.size)
        val params = scrolls[0].params
        assertEquals(8.0, jsNumber(params.raw("x")))
        assertEquals(13.0, jsNumber(params.raw("y")))
        assertEquals(539.0, jsNumber(params.raw("dx")))
        assertEquals(-1078.0, jsNumber(params.raw("dy")))
        fx.stream.stop()
    }

    /** 安全暂停阻断后续命令投递，不匹配结束检查失败。 */
    @Test
    fun safetyPauseBlocksDelivery() = runTest {
        val fx = live()
        fx.stream.next(video = true)
        fx.stream.receive(jsonOf("type" to "computer.safety.started", "check_id" to "hold"), null)
        val paused = assertFailsWith<SkydiveException> {
            fx.stream.receive(commandBatch(0, ready("one", move(1, 1))), null)
        }
        assertTrue(paused.message.orEmpty().contains("paused"))
        val second = setup(mapOf("skydive_frame" to { video(1) }))
        second.stream.next(video = true)
        second.stream.receive(jsonOf("type" to "computer.safety.started", "check_id" to "hold"), null)
        val mismatch = assertFailsWith<SkydiveException> {
            second.stream.receive(
                jsonOf("type" to "computer.safety.finished", "check_id" to "other", "outcome" to "allowed"),
                null,
            )
        }
        assertTrue(mismatch.message.orEmpty().contains("Safety"))
    }

    /** 终止命令让当前批次剩余输入跳过，不重放设备动作。 */
    @Test
    fun stoppingDuringGestureSuppressesRemainingBatch() = runTest {
        val done = CompletableDeferred<Any?>()
        val fx = live(mapOf("press_key" to { done.await() }))
        fx.stream.next(video = true)
        val first = async {
            fx.stream.receive(commandBatch(1, ready("a", jsonOf("type" to "computer.press", "key" to "Enter")), ready("b", jsonOf("type" to "computer.press", "key" to "Enter"))), null)
        }
        runCurrent()
        fx.stream.receive(commandBatch(2, ready("stop", jsonOf("type" to "computer.stop"))), null)
        done.complete(true)
        val results = first.await()!!.getJSONArray("results")
        assertEquals("succeeded", results.getJSONObject(0).raw("status"))
        assertEquals("skipped", results.getJSONObject(1).raw("status"))
        assertEquals(1, fx.calls.count { it.op == "press_key" })
        fx.stream.stop()
    }

    /** 跳过批次时将全部普通命令标记为过期上下文且不触发设备输入。 */
    @Test
    fun skippedBatchMarksCommandsWithoutInput() = runTest {
        val fx = live()
        fx.stream.next(video = true)
        val skipped = fx.stream.receive(
            commandBatch(
                0,
                ready("a", jsonOf("type" to "computer.press", "key" to "Enter")),
                ready("b", jsonOf("type" to "computer.press", "key" to "Enter")),
            ),
            null,
            skip = true,
        )
        val results = skipped!!.getJSONArray("results")
        assertEquals(listOf("skipped", "skipped"), (0 until results.length()).map { results.getJSONObject(it).raw("status") })
        assertEquals(listOf("stale_context", "stale_context"), (0 until results.length()).map { results.getJSONObject(it).raw("code") })
        assertFalse(fx.calls.any { it.op == "press_key" })
        val next = fx.stream.receive(
            commandBatch(1, ready("c", jsonOf("type" to "computer.press", "key" to "Enter"))),
            null,
        )
        assertEquals("succeeded", firstResult(next).raw("status"))
        fx.stream.stop()
    }

    /** 未完成的预览必须与 ready 命令类型和内容一致。 */
    @Test
    fun typingPreviewCannotBecomeInputWithoutMatchingReady() = runTest {
        val commands: List<JSONObject?> = listOf(
            null,
            jsonOf("type" to "computer.press", "key" to "Return"),
        )
        for (command in commands) {
            val fx = setup(mapOf("skydive_frame" to { video(1) }))
            val stamp = jsSafeLong((fx.stream.next(video = true) as JSONObject).raw("input_video_capture_ntp_ms"))!!
            fx.stream.receive(
                commandBatch(
                    0,
                    jsonOf(
                        "op" to "begin",
                        "command_id" to "t",
                        "command_type" to "computer.text",
                        "input_video_capture_ntp_ms" to stamp,
                    ),
                    jsonOf("op" to "delta", "command_id" to "t", "field" to "text", "append" to "incomplete"),
                ),
                null,
            )
            val readyUpdate = if (command == null) {
                jsonOf("op" to "ready", "command_id" to "t")
            } else {
                jsonOf("op" to "ready", "command_id" to "t", "command" to command)
            }
            val error = assertFailsWith<SkydiveException> { fx.stream.receive(commandBatch(1, readyUpdate), null) }
            assertTrue(error.message.orEmpty().contains("Missing or conflicting"), error.message)
            assertEquals(listOf("skydive_open", "skydive_frame", "skydive_stop"), fx.calls.map { it.op })
        }
    }
}
