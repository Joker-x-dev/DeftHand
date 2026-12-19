package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.json.JSONObject

/**
 * Skydive 请求体与应答解析测试。
 *
 * @author Joker.X
 */
class SkydiveSignalingTest {

    /** 请求体应声明 macos 平台、语音扩展与 0 号数据通道。 */
    @Test
    fun `offer declares macos platform and channel`() {
        val body = offer("v=0 test", ink = true)
        val session = body.getJSONObject("session")
        val computer = session.getJSONObject("computer")
        assertEquals("skydive", session.getString("type"))
        assertEquals("macos", computer.getString("platform"))
        assertEquals("low", computer.getString("reasoning_effort"))
        assertEquals("hangup", computer.getJSONArray("command_extensions").getString(0))
        assertEquals("relative", computer.getJSONObject("timing").getString("sleep_mode"))
        assertTrue(computer.getJSONObject("drawing").getJSONArray("supported").length() == 2)
        val transport = body.getJSONObject("transport")
        assertEquals("webrtc", transport.getString("type"))
        assertEquals(0, transport.getInt("dcid"))
        assertEquals("v=0 test", transport.getString("sdp"))
    }

    /** 未启用标注时 drawing 能力为空。 */
    @Test
    fun `offer omits ink when disabled`() {
        val body = offer("v=0 test", ink = false)
        val supported = body.getJSONObject("session").getJSONObject("computer")
            .getJSONObject("drawing").getJSONArray("supported")
        assertEquals(0, supported.length())
    }

    /** 正确应答应返回会话标识与远端 SDP。 */
    @Test
    fun `parse answer returns session and sdp`() {
        val answer = parseSkydiveAnswer(
            JSONObject("""{"session":{"id":"abc"},"transport":{"type":"webrtc","dcid":0,"sdp":"v=0 remote"}}"""),
        )
        assertEquals("abc", answer.id)
        assertEquals("v=0 remote", answer.sdp)
    }

    /** 非 webrtc、错误 dcid、空会话或无效 SDP 均应拒绝。 */
    @Test
    fun `parse answer rejects invalid payload`() {
        listOf(
            """{"session":{"id":"abc"},"transport":{"type":"http","sdp":"v=0"}}""",
            """{"session":{"id":"abc"},"transport":{"type":"webrtc","dcid":1,"sdp":"v=0"}}""",
            """{"session":{"id":""},"transport":{"type":"webrtc","sdp":"v=0"}}""",
            """{"session":{"id":"abc"},"transport":{"type":"webrtc","sdp":"bad"}}""",
        ).forEach { body ->
            assertFailsWith<java.io.IOException> { parseSkydiveAnswer(JSONObject(body)) }
        }
    }

    /** 访问拒绝应覆盖 403 与资格类 400。 */
    @Test
    fun `status access denied classification`() {
        assertTrue(SkydiveSignaling.Status(403, "access").accessDenied())
        assertTrue(SkydiveSignaling.Status(400, "entitlement").accessDenied())
        assertFalse(SkydiveSignaling.Status(400, "platform").accessDenied())
        assertFalse(SkydiveSignaling.Status(401, "access").accessDenied())
    }
}
