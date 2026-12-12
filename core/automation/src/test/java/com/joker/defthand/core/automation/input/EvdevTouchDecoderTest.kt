package com.joker.defthand.core.automation.input

import kotlin.test.assertEquals
import org.junit.Test

/**
 * evdev 触摸解码测试。
 *
 * 覆盖内核真实上报顺序下连续点击、滑动与多点的相位还原，防止连续手势被丢弃。
 */
class EvdevTouchDecoderTest {

    private val device = TouchDeviceInfo(
        deviceId = 7,
        path = "/dev/input/event0",
        name = "virtio_input_multi_touch_1",
        maxX = 32767,
        maxY = 32767,
    )

    private inner class Feed(private val decoder: EvdevTouchDecoder, private val timeMillis: Long) {
        val points = mutableListOf<TouchPoint>()

        fun abs(code: Int, value: Int) {
            decoder.decode(EvdevEvent(null, EvdevTouchDecoder.EV_ABS, code, value, timeMillis), device)
                ?.let { points += it }
        }

        fun key(code: Int, value: Int) {
            decoder.decode(EvdevEvent(null, EvdevTouchDecoder.EV_KEY, code, value, timeMillis), device)
                ?.let { points += it }
        }

        fun syn() {
            decoder.decode(
                EvdevEvent(null, EvdevTouchDecoder.EV_SYN, EvdevTouchDecoder.SYN_REPORT, 0, timeMillis),
                device,
            )?.let { points += it }
        }
    }

    /** 按内核上报顺序下发一次按下。 */
    private fun Feed.down(rawX: Int, rawY: Int) {
        key(EvdevTouchDecoder.BTN_TOUCH, 1)
        abs(EvdevTouchDecoder.ABS_MT_SLOT, 0)
        abs(EvdevTouchDecoder.ABS_MT_TRACKING_ID, 1)
        abs(EvdevTouchDecoder.ABS_MT_POSITION_X, rawX)
        abs(EvdevTouchDecoder.ABS_MT_POSITION_Y, rawY)
        syn()
    }

    /** 按内核上报顺序下发一次抬起。 */
    private fun Feed.up() {
        abs(EvdevTouchDecoder.ABS_MT_TRACKING_ID, -1)
        key(EvdevTouchDecoder.BTN_TOUCH, 0)
        syn()
    }

    @Test
    fun `连续点击应各产生一次按下与抬起`() {
        val decoder = EvdevTouchDecoder(1080, 1920, 0)

        val first = Feed(decoder, 1_000L).apply { down(4_000, 8_000); up() }.points
        val second = Feed(decoder, 2_000L).apply { down(8_000, 8_000); up() }.points
        val third = Feed(decoder, 3_000L).apply { down(12_000, 8_000); up() }.points

        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.UP), first.map { it.phase })
        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.UP), second.map { it.phase })
        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.UP), third.map { it.phase })
    }

    @Test
    fun `同一纵坐标的连续点击不应因缺少坐标轴被丢弃`() {
        val decoder = EvdevTouchDecoder(1080, 1920, 0)

        // 首次按压上报完整坐标
        val first = Feed(decoder, 1_000L).apply { down(8_192, 8_192); up() }.points

        // 后续按压纵坐标未变化，控制器只上报变化的横坐标
        val second = Feed(decoder, 2_000L).apply {
            key(EvdevTouchDecoder.BTN_TOUCH, 1)
            abs(EvdevTouchDecoder.ABS_MT_SLOT, 0)
            abs(EvdevTouchDecoder.ABS_MT_TRACKING_ID, 1)
            abs(EvdevTouchDecoder.ABS_MT_POSITION_X, 16_384)
            syn()
            up()
        }.points

        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.UP), first.map { it.phase })
        assertEquals(listOf(TouchPhase.DOWN, TouchPhase.UP), second.map { it.phase })
        assertEquals(540f, second.first().x, 1f)
        // 纵坐标沿用上一次的位置，不因该轴未上报而丢失
        assertEquals(first.first().y, second.first().y, 0.01f)
    }

    @Test
    fun `滑动应输出按下移动与抬起`() {
        val decoder = EvdevTouchDecoder(1080, 1920, 0)
        val feed = Feed(decoder, 1_000L).apply {
            down(3_000, 8_000)
            abs(EvdevTouchDecoder.ABS_MT_POSITION_X, 6_000)
            syn()
            abs(EvdevTouchDecoder.ABS_MT_POSITION_X, 9_000)
            syn()
            up()
        }

        assertEquals(
            listOf(TouchPhase.DOWN, TouchPhase.MOVE, TouchPhase.MOVE, TouchPhase.UP),
            feed.points.map { it.phase },
        )
    }

    @Test
    fun `点击坐标应换算为屏幕坐标`() {
        val decoder = EvdevTouchDecoder(1080, 1920, 0)
        val feed = Feed(decoder, 1_000L).apply { down(16_384, 16_384); up() }

        val down = feed.points.first { it.phase == TouchPhase.DOWN }
        assertEquals(540f, down.x, 1f)
        assertEquals(960f, down.y, 1f)
    }

    @Test
    fun `事件时间换算按设备隔离`() {
        var local = 1_000_000L
        val anchors = EvdevTimeAnchors { local }

        // 主设备首个事件建立锚点
        assertEquals(1_000_000L, anchors.toLocal("main", 500_000L))
        // 其他设备的陈旧时间戳不能污染主设备的锚点
        anchors.toLocal("other", 10L)

        local = 1_000_050L
        assertEquals(1_000_100L, anchors.toLocal("main", 500_100L))
    }

    @Test
    fun `事件时间回退时应保持上次时间不跳变`() {
        var local = 1_000_000L
        val anchors = EvdevTimeAnchors { local }
        assertEquals(1_000_000L, anchors.toLocal("main", 500_000L))

        local = 1_000_050L
        assertEquals(1_000_100L, anchors.toLocal("main", 500_100L))
        // 早于锚点的陈旧事件必须被夹住，否则会录出超长手势与超长等待
        assertEquals(1_000_100L, anchors.toLocal("main", 499_000L))
        // 回退之后，正常事件继续按锚点线性推进
        assertEquals(1_000_200L, anchors.toLocal("main", 500_200L))
    }
}
