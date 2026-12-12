package com.joker.defthand.feature.ai.impl.runtime.skill

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 技能目录拼装测试。
 *
 * 目录是模型选择技能的唯一依据：少了标识选不中，少了示例说法容易漏判。
 *
 * @author Joker.X
 */
class SkillCatalogTest {

    /** 每条技能给出标识、展示名与说明。 */
    @Test
    fun `目录包含标识与说明`() {
        val catalog = buildSkillCatalog(SKILLS)
        assertTrue(catalog.contains("convert-macro（保存为录制）"))
        assertTrue(catalog.contains("把刚做过的一遍操作保存成录制"))
        assertTrue(catalog.contains("manage（管理录制与规则）"))
    }

    /** 示例说法一并拼入，供模型比对。 */
    @Test
    fun `目录包含示例说法`() {
        val catalog = buildSkillCatalog(SKILLS)
        assertTrue(catalog.contains("用户常说：转换为录制、存成录制"))
    }

    /** 没有处理器的技能不进目录，避免模型选中无法执行的能力。 */
    @Test
    fun `无处理器技能不进目录`() {
        val all = SKILLS + Skill("doc", "doc", "纯说明", "只有提示词")
        assertEquals(false, buildSkillCatalog(all).contains("doc（纯说明）"))
    }

    /** 没有技能时目录为空。 */
    @Test
    fun `没有技能时目录为空`() {
        assertEquals("", buildSkillCatalog(emptyList()))
    }

    private companion object {
        /** 候选技能。 */
        val SKILLS = listOf(
            Skill(
                id = "convert-macro",
                name = "convert-macro",
                display = "保存为录制",
                description = "把刚做过的一遍操作保存成录制",
                examples = listOf("转换为录制", "存成录制"),
                handler = "convert_macro",
            ),
            Skill(
                id = "manage",
                name = "manage",
                display = "管理录制与规则",
                description = "查看、改名、启停、删减已有录制与规则",
                examples = listOf("看一下我的录制"),
                handler = "manage",
            ),
        )
    }
}
