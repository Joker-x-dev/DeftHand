package com.joker.defthand.feature.ai.impl.runtime.skill

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能文件解析测试。
 *
 * 技能元数据是模型选择技能的唯一依据，解析丢字段会让路由失去判断材料。
 *
 * @author Joker.X
 */
class SkillParserTest {

    /** 完整元数据与正文都应解析出来。 */
    @Test
    fun `完整技能解析`() {
        val skill = SkillParser.parse("convert-rule", SAMPLE)
        assertEquals("convert-rule", skill?.id)
        assertEquals("保存为规则", skill?.display)
        assertEquals(listOf("转换为规则", "存成规则"), skill?.examples)
        assertEquals("convert_rule", skill?.handler)
        assertTrue(skill?.body?.startsWith("## 正文") == true)
    }

    /** 缺少名称时视为无效技能。 */
    @Test
    fun `缺少 name 时返回空`() {
        val text = "---\ndisplay: 无名\n---\n正文"
        assertNull(SkillParser.parse("broken", text))
    }

    /** 缺少正文时视为无效技能。 */
    @Test
    fun `缺少正文时返回空`() {
        assertNull(SkillParser.parse("empty", "---\nname: empty\n---\n"))
    }

    /** 没有元数据围栏时返回空。 */
    @Test
    fun `没有元数据时返回空`() {
        assertNull(SkillParser.parse("plain", "只有一段说明"))
    }

    /** 技能说明包含展示名与正文。 */
    @Test
    fun `技能说明包含展示名与正文`() {
        val instructions = SkillParser.parse("convert-rule", SAMPLE)?.instructions().orEmpty()
        assertTrue(instructions.contains("保存为规则"))
        assertTrue(instructions.contains("## 正文"))
    }

    private companion object {
        /** 样例技能文件。 */
        const val SAMPLE = """
---
name: convert-rule
display: 保存为规则
description: 把刚做过的一遍操作保存成规则
examples: ["转换为规则", "存成规则"]
handler: convert_rule
---
## 正文

规则靠选择器匹配。
"""
    }
}
