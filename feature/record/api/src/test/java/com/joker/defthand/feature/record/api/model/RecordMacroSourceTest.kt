package com.joker.defthand.feature.record.api.model

import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * 录制宏市场来源与方案正文解析测试。
 *
 * 锁定两点：旧版本宏 JSON 没有来源字段时仍可反序列化；市场正文解析只依赖名称与步骤，
 * 不因服务端附加字段而失败。
 */
class RecordMacroSourceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `旧版宏缺少来源字段时应保持可反序列化`() {
        val macro = json.decodeFromString<RecordMacro>(
            """{"id":"m1","name":"签到","categoryId":"all","enabled":true}""",
        )
        assertNull(macro.source)
        assertEquals("m1", macro.id)
    }

    @Test
    fun `宏应能读写市场来源`() {
        val macro = RecordMacro(
            id = "m1",
            name = "签到",
            categoryId = "all",
            source = RecordMacroSource(planId = 12L, version = 3, updatedAt = 1_000L),
        )
        val decoded = json.decodeFromString<RecordMacro>(json.encodeToString(macro))
        assertEquals(12L, decoded.source?.planId)
        assertEquals(3, decoded.source?.version)
    }

    @Test
    fun `市场正文解析应忽略服务端附加字段`() {
        val content = RecordPlanContent.parse(
            """
            {
              "id": 12,
              "name": "小红书签到",
              "steps": [
                {"type": "CLICK", "startX": 0.5, "startY": 0.5, "durationMs": 100, "delayMs": 0}
              ],
              "version": 4
            }
            """.trimIndent(),
        )
        assertEquals("小红书签到", content.name)
        assertEquals(1, content.steps.size)
        assertEquals(RecordStepType.CLICK, content.steps.first().type)
    }
}
