package com.joker.defthand.feature.ai.impl.runtime.skill

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * 多来源技能目录测试。
 *
 * 技能同时来自内置 assets 与用户安装目录：合并必须去重、稳定排序，并保证内置技能优先级最高，
 * 否则用户装一个同名技能就能顶替应用自带的确定性能力。
 *
 * @author Joker.X
 */
class SkillCatalogMergeTest {

    /** 内置来源。 */
    private val builtin = FakeSkillContentSource(
        origin = SkillOrigin.BUILTIN,
        skills = listOf(skill("beta", SkillOrigin.BUILTIN), skill("alpha", SkillOrigin.BUILTIN)),
    )

    /** 安装来源。 */
    private val installed = FakeSkillContentSource(
        origin = SkillOrigin.INSTALLED,
        skills = listOf(skill("gamma", SkillOrigin.INSTALLED), skill("alpha", SkillOrigin.INSTALLED)),
    )

    /** 两个来源合并后按标识排序。 */
    @Test
    fun `多来源合并并排序`() {
        val catalog = SkillCatalog(listOf(builtin, installed))
        assertEquals(listOf("alpha", "beta", "gamma"), catalog.skills().map { entry -> entry.id })
    }

    /** 同名技能以内置为准。 */
    @Test
    fun `同名技能内置优先`() {
        val catalog = SkillCatalog(listOf(builtin, installed))
        val alpha = catalog.skills().first { entry -> entry.id == "alpha" }
        assertEquals(SkillOrigin.BUILTIN, alpha.origin)
        assertEquals(SkillOrigin.BUILTIN, catalog.sourceOf("alpha")?.origin)
    }

    /** 内置标识集合只包含内置来源。 */
    @Test
    fun `内置标识集合`() {
        val catalog = SkillCatalog(listOf(builtin, installed))
        assertEquals(setOf("alpha", "beta"), catalog.builtinIds())
    }

    /** 未装载的技能没有来源。 */
    @Test
    fun `未知技能没有来源`() {
        val catalog = SkillCatalog(listOf(builtin, installed))
        assertNull(catalog.sourceOf("missing"))
    }

    /** 刷新后重新读取来源。 */
    @Test
    fun `刷新后重新装载`() {
        val catalog = SkillCatalog(listOf(builtin, installed))
        assertEquals(3, catalog.skills().size)
        installed.skills = installed.skills + skill("delta", SkillOrigin.INSTALLED)
        assertEquals(3, catalog.skills().size)
        catalog.refresh()
        assertEquals(listOf("alpha", "beta", "delta", "gamma"), catalog.skills().map { entry -> entry.id })
    }

    private companion object {

        /** 构造测试技能。 */
        fun skill(id: String, origin: SkillOrigin): Skill = Skill(
            id = id,
            name = id,
            display = id,
            description = id + " 说明",
            origin = origin,
        )
    }
}

/**
 * 内存技能来源替身。
 *
 * @param origin 来源标识
 * @param skills 预置技能
 * @author Joker.X
 */
private class FakeSkillContentSource(
    override val origin: SkillOrigin,
    var skills: List<Skill>,
) : SkillContentSource {

    /** 当前技能列表。 */
    override fun loadSkills(): List<Skill> = skills

    /** 正文固定为空。 */
    override fun readSkillText(skillId: String): String? = null

    /** 资源固定为空。 */
    override fun listResources(skillId: String): List<String> = emptyList()

    /** 资源读取固定为未找到。 */
    override fun readResource(skillId: String, relativePath: String): SkillResourceRead =
        SkillResourceRead.NotFound
}
