package com.joker.defthand.feature.ai.impl.runtime.convert

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 转换名称解析测试。
 *
 * 名称由模型概括，用户明确指定时必须以用户为准；两者都没有时才退回任务文本，
 * 并且始终截断到 12 个字符，避免名称过长撑坏列表排版。
 *
 * @author Joker.X
 */
class AiConvertNamingTest {

    /** 模型给出的名称优先于任务文本。 */
    @Test
    fun `模型名称优先于任务文本`() {
        assertEquals("打卡签到", resolveConvertName("打卡签到", "帮我打开考勤应用并签到"))
    }

    /** 模型未给名称时退回任务文本。 */
    @Test
    fun `缺少模型名称时退回任务文本`() {
        assertEquals("打开拨号", resolveConvertName("", "打开拨号"))
    }

    /** 名称超长时截断到 12 个字符。 */
    @Test
    fun `名称超长时截断`() {
        val longName = "打开拨号盘并依次输入一零零八六确认"
        assertEquals(CONVERT_NAME_MAX_LENGTH, resolveConvertName(longName, "x").length)
    }

    /** 两者都为空时使用默认名称。 */
    @Test
    fun `全部为空时使用默认名称`() {
        assertEquals("AI 任务", resolveConvertName(" ", " "))
    }
}
