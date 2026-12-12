package com.joker.defthand.feature.ai.api.datastore

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * 技能设置编解码测试。
 *
 * 设置只持久化被关闭的技能标识：集合需要收敛顺序与空白项，编码结果要能稳定回读，
 * 损坏内容必须回落到默认设置而不是让页面崩溃。
 *
 * @author Joker.X
 */
class AiSkillSettingsTest {

    /** 标识集合收敛为空项与去重后排序。 */
    @Test
    fun `设置收敛为稳定集合`() {
        val settings = AiSkillSettings(disabledSkillIds = listOf(" beta ", "", "alpha", "beta"))
        assertEquals(listOf("alpha", "beta"), settings.normalized().disabledSkillIds)
    }

    /** 编码后可原样解码。 */
    @Test
    fun `编码解码往返`() {
        val settings = AiSkillSettings(disabledSkillIds = listOf("alpha"))
        assertEquals(settings, AiSkillSettingsCodec.decodeOrNull(AiSkillSettingsCodec.encode(settings)))
    }

    /** 未保存与损坏内容返回空。 */
    @Test
    fun `缺失或损坏内容返回空`() {
        assertNull(AiSkillSettingsCodec.decodeOrNull(null))
        assertNull(AiSkillSettingsCodec.decodeOrNull("  "))
        assertNull(AiSkillSettingsCodec.decodeOrNull("不是 JSON"))
    }

    /** 未知字段不影响读取。 */
    @Test
    fun `未知字段被忽略`() {
        val decoded = AiSkillSettingsCodec.decodeOrNull(
            "{\"disabledSkillIds\":[\"alpha\"],\"futureField\":true}",
        )
        assertEquals(listOf("alpha"), decoded?.disabledSkillIds)
    }
}
