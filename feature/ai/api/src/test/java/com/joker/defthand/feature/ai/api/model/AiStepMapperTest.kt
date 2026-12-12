package com.joker.defthand.feature.ai.api.model

import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import kotlin.test.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.api.repository.toStepEvent

/**
 * 步骤记录转执行事件的映射测试。
 *
 * 重启后转换录制/规则只能依赖步骤表：选择器、归一化坐标与输入文本丢失，
 * 转换就会静默产出空结果，因此这些字段必须完整带出。
 *
 * @author Joker.X
 */
class AiStepMapperTest {

    /** 目标信息与耗时都应完整还原。 */
    @Test
    fun `步骤记录完整还原为执行事件`() {
        val entity = AiStepEntity(
            sessionId = 100L,
            conversationId = "conv-1",
            task = "打开拨号输入号码",
            step = 3,
            planIndex = 2,
            foregroundPackage = "com.android.dialer",
            elementCount = 12,
            action = "点击 [13] 数字 1",
            result = "已执行",
            success = true,
            modelOutput = """{"action":"tap_element","index":13}""",
            source = "NODE",
            startX = 0.25f,
            startY = 0.5f,
            endX = 0.75f,
            endY = 0.5f,
            selector = "[text='1']",
            inputText = "10086",
            settleMs = 320L,
        )

        val event = entity.toStepEvent()

        assertEquals(3, event.step)
        assertEquals(2, event.planIndex)
        assertEquals("com.android.dialer", event.foregroundPackage)
        assertEquals(12, event.elementCount)
        assertEquals("NODE", event.source)
        assertEquals(0.25f, event.startX)
        assertEquals(0.5f, event.startY)
        assertEquals(0.75f, event.endX)
        assertEquals(0.5f, event.endY)
        assertEquals("[text='1']", event.selector)
        assertEquals("10086", event.inputText)
        assertEquals(320L, event.settleMs)
        assertEquals(entity.modelOutput, event.modelOutput)
    }
}
