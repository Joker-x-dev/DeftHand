package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 帧时间戳 SEI 注入测试。
 *
 * @author Joker.X
 */
class VoiceControlFrameTimingTest {

    /** 带 H.264 切片的帧应生成包含 SEI 前缀的样本。 */
    @Test
    fun `timed sample inserts sei before slice`() {
        // 起始码 + 非关键切片 NAL 头（type 1）+ 负载
        val input = byteArrayOf(0, 0, 0, 1, 0x41, 0x11, 0x22)
        val out = VoiceControlFrameTiming.timedSample(ByteBuffer.wrap(input), 1234L, 5000L)
        val bytes = ByteArray(out.remaining())
        out.get(bytes)
        assertTrue(bytes.size > input.size)
        // 以 00 00 00 01 开头
        assertTrue(bytes[0].toInt() == 0 && bytes[1].toInt() == 0)
        assertTrue(bytes[2].toInt() == 0 && bytes[3].toInt() == 1)
        // 原帧起始码保留在尾部
        var found = false
        for (i in 0 until bytes.size - 3) {
            if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0 &&
                bytes[i + 2].toInt() == 0 && bytes[i + 3].toInt() == 1 &&
                (bytes[i + 4].toInt() and 31) == 1) {
                found = true
                break
            }
        }
        assertTrue(found)
    }

    /** 缺少切片的输入应失败。 */
    @Test
    fun `timed sample rejects missing slice`() {
        kotlin.test.assertFailsWith<IllegalStateException> {
            VoiceControlFrameTiming.timedSample(ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4)), 1L, 2L)
        }
    }
}
