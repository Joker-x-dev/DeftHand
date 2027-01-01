package com.joker.defthand.feature.ai.impl.runtime.chat

import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import org.junit.Test

/** 手动整理的写入范围和数据筛选。 */
class MindPulseTest {
    /** 同一事项反复整理不产生重复记录，拒绝模型生成正文。 */
    @Test
    fun onlySelectedInputsAreSaved() {
        val inputs = listOf("提醒我周五提交报告", "跟进文档")
        val (doc, count) = MindPulse.merge("", inputs, "[1,1]")
        assertEquals(1, count)
        assertFalse(doc.contains(inputs.first()))
        assertEquals(0, MindPulse.merge(doc, inputs, "[1]").second)
        assertFails { MindPulse.merge(doc, inputs, "[2]") }
        assertFails { MindPulse.merge(doc, inputs, "任意内容") }
    }

    /** 取消请求和含凭据的原文不进入整理请求。 */
    @Test
    fun excludesCancelledAndSensitiveMessages() {
        assertFalse(MindPulse.eligible("不要提醒我提交报告"))
        assertFalse(MindPulse.eligible("提醒我验证码123456"))
        assertFalse(MindPulse.eligible("明天见"))
    }
}
