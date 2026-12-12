package com.joker.defthand.feature.ai.impl.runtime.voice

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

/**
 * 豆包识别协议编解码测试。
 *
 * 覆盖配置帧与最后一帧的标志位、长度字段与 GZIP 负载；帧头错误必须判为协议异常。
 *
 * @author Joker.X
 */
class AiDoubaoAsrCodecTest {

    /** 配置帧为完整请求、JSON 序列化与 GZIP 压缩。 */
    @Test
    fun `配置帧编码`() {
        val frame = AiDoubaoAsrCodec.configuration("{\"a\":1}")
        assertEquals(0x11, frame[0].toInt() and 0xff)
        assertEquals(1, (frame[1].toInt() shr 4) and 0x0f)
        assertEquals(0, frame[1].toInt() and 0x0f)
        assertEquals(1, (frame[2].toInt() shr 4) and 0x0f)
        assertEquals(1, frame[2].toInt() and 0x0f)
        val size = ByteBuffer.wrap(frame, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        assertEquals(frame.size - 8, size)
        val payload = GZIPInputStream(ByteArrayInputStream(frame, 8, size)).readBytes()
        assertEquals("{\"a\":1}", payload.toString(Charsets.UTF_8))
    }

    /** 最后一帧带结束标志。 */
    @Test
    fun `音频末帧编码`() {
        val frame = AiDoubaoAsrCodec.audio(byteArrayOf(0, 1), final = true)
        assertEquals(2, (frame[1].toInt() shr 4) and 0x0f)
        assertEquals(2, frame[1].toInt() and 0x0f)
        val size = ByteBuffer.wrap(frame, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        val payload = GZIPInputStream(ByteArrayInputStream(frame, 8, size)).readBytes()
        assertEquals(2, payload.size)
    }

    /** 非法帧头判为协议异常。 */
    @Test
    fun `非法帧判为协议异常`() {
        val failure = assertFailsWith<AiSpeechFailure> { AiDoubaoAsrCodec.decode(byteArrayOf(1, 2, 3)) }
        assertEquals(AiSpeechErrorCode.PROTOCOL, failure.code)
    }
}
