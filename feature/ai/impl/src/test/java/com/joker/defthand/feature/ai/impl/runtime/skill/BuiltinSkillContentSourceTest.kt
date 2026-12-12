package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.InputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 内置技能来源测试。
 *
 * 内置技能随应用打包，必须保证升级技能引擎后仍能解析、列举资源并拒绝越界读取，
 * 因此用内存资源表替身覆盖 assets 行为，不依赖真实 APK。
 *
 * @author Joker.X
 */
class BuiltinSkillContentSourceTest {

    /** 内存 assets 替身。 */
    private val assets = FakeSkillAssets(
        mapOf(
            "skills/alpha/SKILL.md" to SKILL_ALPHA,
            "skills/alpha/references/guide.md" to "指南正文",
            "skills/beta/SKILL.md" to SKILL_BETA,
            "skills/notes/README.md" to "没有技能文件",
        ),
    )

    /** 来源。 */
    private val source = BuiltinSkillContentSource(assets)

    /** 只装载带 SKILL.md 的目录。 */
    @Test
    fun `只装载有效技能`() {
        val skills = source.loadSkills()
        assertEquals(listOf("alpha", "beta"), skills.map { skill -> skill.id })
        assertEquals(SkillOrigin.BUILTIN, skills.first().origin)
        assertEquals("甲技能", skills.first().display)
    }

    /** 正文按来源读取。 */
    @Test
    fun `读取技能正文`() {
        assertTrue(source.readSkillText("alpha")?.contains("## 正文") == true)
        assertNull(source.readSkillText("notes"))
    }

    /** 资源列表递归展开并排序，技能说明文件本身也计入资源。 */
    @Test
    fun `列举技能资源`() {
        assertEquals(listOf("SKILL.md", "references/guide.md"), source.listResources("alpha"))
    }

    /** 资源读取成功且返回收敛后的路径。 */
    @Test
    fun `读取技能资源`() {
        val read = source.readResource("alpha", "references/guide.md")
        assertEquals(
            SkillResourceRead.Content("references/guide.md", "指南正文"),
            read,
        )
    }

    /** 越界路径在进入 assets 前被拒绝。 */
    @Test
    fun `资源路径越界被拒绝`() {
        val invalid = listOf("../SKILL.md", "/etc/passwd", "references\\guide.md", "")
        invalid.forEach { path ->
            assertEquals(SkillResourceRead.PathOutsideRoot, source.readResource("alpha", path), path)
        }
    }

    /** 不存在的资源返回未找到。 */
    @Test
    fun `资源不存在`() {
        assertEquals(
            SkillResourceRead.NotFound,
            source.readResource("alpha", "references/missing.md"),
        )
    }

    private companion object {

        /** 甲技能文件。 */
        const val SKILL_ALPHA = "---\nname: alpha\ndisplay: 甲技能\ndescription: 处理甲类任务\n---\n## 正文\n甲说明"

        /** 乙技能文件。 */
        const val SKILL_BETA = "---\nname: beta\ndisplay: 乙技能\n---\n## 正文\n乙说明"
    }
}

/**
 * 内存 assets 替身。
 *
 * 以「路径到内容」的表模拟目录清单与文件打开，list 只返回直接子项，
 * 与 AssetManager 的行为保持一致。
 *
 * @param files 路径到内容的映射
 * @author Joker.X
 */
private class FakeSkillAssets(private val files: Map<String, String>) : SkillAssetAccess {

    /** 列出目录下的直接子项。 */
    override fun list(path: String): List<String> {
        val prefix = path + "/"
        return files.keys
            .filter { key -> key.startsWith(prefix) }
            .map { key -> key.removePrefix(prefix).substringBefore('/') }
            .distinct()
            .sorted()
    }

    /** 打开文件。 */
    override fun open(path: String): InputStream? =
        files[path]?.byteInputStream(Charsets.UTF_8)
}
