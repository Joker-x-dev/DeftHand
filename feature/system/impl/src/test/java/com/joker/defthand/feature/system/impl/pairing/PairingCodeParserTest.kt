package com.joker.defthand.feature.system.impl.pairing

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * 系统配对窗口文本解析测试。
 *
 * 配对码只接受 6 位数字，端口只接受合法 IPv4 或 IPv6 地址；
 * 同窗口出现多个不同取值时必须判空，避免把其他数字误当配对码提交。
 *
 * @author Joker.X
 */
class PairingCodeParserTest {

    /** 规范化配对码：过滤空白与连字符后保留 6 位数字。 */
    @Test
    fun `配对码规范化仅保留六位数字`() {
        assertEquals("123456", PairingCodeParser.normalizeCode(" 123 456 "))
        assertEquals("654321", PairingCodeParser.normalizeCode("65-43-21"))
        assertNull(PairingCodeParser.normalizeCode("12345"))
        assertNull(PairingCodeParser.normalizeCode("1234567"))
        assertNull(PairingCodeParser.normalizeCode("abcdef"))
    }

    /** 读取单个 IPv4 配对地址与 6 位配对码。 */
    @Test
    fun `读取单个配对码与端口`() {
        val reading = PairingCodeParser.read(
            listOf(
                "使用配对码配对设备",
                "192.168.1.23:37123",
                "配对码",
                "123 456",
            ),
        )

        assertEquals("123456", reading.code)
        assertEquals(37123, reading.port)
    }

    /** 读取 IPv6 配对地址与配对码。 */
    @Test
    fun `读取 IPv6 端口`() {
        val reading = PairingCodeParser.read(
            listOf(
                "配对码 654321",
                "[fe80::1%wlan0]:45678",
            ),
        )

        assertNull(reading.code)
        assertEquals(45678, reading.port)
    }

    /** 同窗口多个不同配对码时判空。 */
    @Test
    fun `多个配对码返回空`() {
        val reading = PairingCodeParser.read(listOf("123456", "654321", "192.168.1.2:37123"))

        assertNull(reading.code)
        assertEquals(37123, reading.port)
    }

    /** 同窗口多个不同端口时判空。 */
    @Test
    fun `多个端口返回空`() {
        val reading = PairingCodeParser.read(
            listOf(
                "123456",
                "192.168.1.2:37123",
                "192.168.1.2:37124",
            ),
        )

        assertEquals("123456", reading.code)
        assertNull(reading.port)
    }

    /** 非法 IP 段与端口不参与解析。 */
    @Test
    fun `非法地址与端口被忽略`() {
        val reading = PairingCodeParser.read(
            listOf(
                "123456",
                "256.168.1.2:37123",
                "192.168.1.2:70000",
                "192.168.1.2:0",
            ),
        )

        assertEquals("123456", reading.code)
        assertNull(reading.port)
    }

    /** 非整段 6 位数字不作为配对码。 */
    @Test
    fun `嵌入长文本的六位数字不作为配对码`() {
        val reading = PairingCodeParser.read(listOf("配对码 123456", "192.168.1.2:37123"))

        assertNull(reading.code)
        assertEquals(37123, reading.port)
    }
}
