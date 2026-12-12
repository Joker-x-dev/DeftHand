package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

/**
 * 技能路径约束测试。
 *
 * 路径校验是技能内容进入文件系统与文本读取的唯一闸门：绝对路径、上级目录、反斜杠与 URI scheme
 * 必须在词法阶段被拒绝，安装源的相对路径还要在真实路径层确认没有越出技能根目录。
 *
 * @author Joker.X
 */
class SkillPathGuardTest {

    /** 合法相对路径被原样收敛。 */
    @Test
    fun `合法相对路径保持原样`() {
        assertEquals("references/guide.md", SkillPathGuard.normalizeRelativePath("references/guide.md"))
        assertEquals("SKILL.md", SkillPathGuard.normalizeRelativePath("SKILL.md"))
    }

    /** 绝对路径、上级目录与空段被拒绝。 */
    @Test
    fun `危险相对路径被拒绝`() {
        val invalid = listOf(
            "",
            "/etc/passwd",
            "../secret.txt",
            "references/../../other/SKILL.md",
            "references//guide.md",
            "./guide.md",
            "references/./guide.md",
            "references\\guide.md",
            "https://example.com/guide.md",
        )
        invalid.forEach { path ->
            assertNull(SkillPathGuard.normalizeRelativePath(path), path)
        }
    }

    /** 层级过深的路径被拒绝。 */
    @Test
    fun `层级过深被拒绝`() {
        val deep = (1..SkillPathGuard.MAX_PATH_DEPTH + 1).joinToString("/") { index -> "d" + index }
        assertNull(SkillPathGuard.normalizeRelativePath(deep))
    }

    /** 技能引用支持标识、目录与 SKILL.md 路径三种写法。 */
    @Test
    fun `技能引用收敛为目录名`() {
        assertEquals("convert-rule", SkillPathGuard.normalizeSkillId("convert-rule"))
        assertEquals("convert-rule", SkillPathGuard.normalizeSkillId("skills/convert-rule"))
        assertEquals("convert-rule", SkillPathGuard.normalizeSkillId("skills/convert-rule/SKILL.md"))
        assertNull(SkillPathGuard.normalizeSkillId("skills/../etc"))
        assertNull(SkillPathGuard.normalizeSkillId("nested/id"))
    }

    /** 真实路径解析不越出技能根目录。 */
    @Test
    fun `真实路径不越出根目录`() {
        val root = Files.createTempDirectory("skill-root").toFile()
        File(root, "alpha").mkdirs()
        File(root, "alpha/SKILL.md").writeText("x")
        assertNotNull(SkillPathGuard.resolveInside(root, "alpha/SKILL.md"))
        assertNull(SkillPathGuard.resolveInside(root, "../outside.txt"))
        // 目标等于根目录时同样拒绝，避免调用方拿到根目录本身。
        assertNull(SkillPathGuard.resolveInside(root, "."))
        assertNull(SkillPathGuard.resolveInside(root, "alpha/../../etc/passwd"))
    }

    /** 符号链接被拒绝。 */
    @Test
    fun `符号链接被拒绝`() {
        val root = Files.createTempDirectory("skill-link").toFile()
        val outside = Files.createTempDirectory("skill-outside").toFile()
        File(outside, "SKILL.md").writeText("x")
        val link = File(root, "linked")
        val created = runCatching { Files.createSymbolicLink(link.toPath(), outside.toPath()) }.isSuccess
        // 部分文件系统不支持符号链接，此时该用例没有验证对象，直接结束。
        if (!created) return
        assertNull(SkillPathGuard.resolveInside(root, "linked/SKILL.md"))
    }
}
