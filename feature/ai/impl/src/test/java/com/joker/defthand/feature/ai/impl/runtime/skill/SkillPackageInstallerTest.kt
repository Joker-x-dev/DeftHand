package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/**
 * 技能包安装事务测试。
 *
 * 安装要同时满足三件事：正常路径把技能落位、失败路径回到旧版本、进程中断后能按日志恢复。
 * 用例分别在真实文件目录上覆盖这三条路径，并用可注入的移动器制造提交阶段的失败。
 *
 * @author Joker.X
 */
class SkillPackageInstallerTest {

    /** 测试根目录。 */
    private val testsRoot = Files.createTempDirectory("skill-installer").toFile()

    /** 技能根目录。 */
    private val skillsRoot = File(testsRoot, "skills")

    /** 临时压缩包。 */
    private val archives = mutableListOf<File>()

    /** 清理测试目录。 */
    @After
    fun cleanUp() {
        archives.forEach { archive -> archive.delete() }
        testsRoot.deleteRecursively()
    }

    /** 安装成功后技能落位并可读取。 */
    @Test
    fun `安装技能写入目录`() {
        val installer = installer()
        val archive = zip("repo-main/alpha/SKILL.md" to SKILL_V1)
        val result = installer.install(archive, "repo-main/alpha")
        assertTrue(result is SkillInstallResult.Success, "安装应成功：$result")
        val installed = File(skillsRoot, "alpha")
        assertTrue(File(installed, "SKILL.md").isFile)
        assertTrue(File(installed, "SKILL.md").readText().contains("甲技能"))
    }

    /** 归档带顶层目录时按仓库相对路径匹配候选。 */
    @Test
    fun `按仓库相对路径匹配归档内目录`() {
        val installer = installer()
        // GitHub 归档形如 repo-main/skills/alpha，而发现结果给出的是 skills/alpha。
        val result = installer.install(
            archive = zip("repo-main/skills/alpha/SKILL.md" to SKILL_V1),
            candidatePath = "skills/alpha",
        )
        assertTrue(result is SkillInstallResult.Success, "应能按后缀匹配候选：$result")
        assertTrue(File(skillsRoot, "alpha/SKILL.md").isFile)
    }

    /** 不是 ZIP 的文件被拒绝。 */
    @Test
    fun `非 ZIP 文件被拒绝`() {
        val file = File(testsRoot, "skill-invalid.zip")
        file.writeText("这不是一个压缩包")
        val result = installer().install(file, candidatePath = null)
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.INVALID_ARCHIVE, result.error.code)
        assertTrue(skillsRoot.listFiles().orEmpty().isEmpty())
    }

    /** 结构损坏的 ZIP 被拒绝。 */
    @Test
    fun `损坏的 ZIP 被拒绝`() {
        val file = File(testsRoot, "skill-broken.zip")
        // 只有 ZIP 文件头，没有中央目录，读取时必然失败。
        file.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
        val result = installer().install(file, candidatePath = null)
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.INVALID_ARCHIVE, result.error.code)
    }

    /** 未指定目录时多技能压缩包被拒绝。 */
    @Test
    fun `多技能压缩包未指定目录被拒绝`() {
        val result = installer().install(
            archive = zip(
                "alpha/SKILL.md" to SKILL_V1,
                "beta/SKILL.md" to SKILL_BETA,
            ),
            candidatePath = null,
        )
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.INVALID_SELECTION, result.error.code)
    }

    /** 同名冲突回传目标标识，供页面确认覆盖。 */
    @Test
    fun `同名冲突回传目标标识`() {
        val installer = installer()
        installer.install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        val result = installer.install(zip("alpha/SKILL.md" to SKILL_V2), "alpha")
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.TARGET_EXISTS, result.error.code)
        assertEquals("alpha", result.skillId)
    }

    /** 同名技能未允许覆盖时被拒绝。 */
    @Test
    fun `同名技能未允许覆盖时被拒绝`() {
        val installer = installer()
        installer.install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        val result = installer.install(zip("alpha/SKILL.md" to SKILL_V2), "alpha")
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.TARGET_EXISTS, result.error.code)
        assertTrue(File(skillsRoot, "alpha/SKILL.md").readText().contains("甲技能"))
    }

    /** 允许覆盖时替换旧内容。 */
    @Test
    fun `覆盖安装替换旧内容`() {
        val installer = installer()
        installer.install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        val result = installer.install(
            archive = zip("alpha/SKILL.md" to SKILL_V2),
            candidatePath = "alpha",
            replaceExisting = true,
        )
        assertTrue(result is SkillInstallResult.Success, "覆盖安装应成功：$result")
        assertTrue(File(skillsRoot, "alpha/SKILL.md").readText().contains("甲技能第二版"))
    }

    /** 与内置技能同名时拒绝安装。 */
    @Test
    fun `内置技能冲突被拒绝`() {
        val result = installer(builtin = setOf("alpha")).install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.BUILTIN_CONFLICT, result.error.code)
    }

    /** 压缩包缺少 SKILL.md 时拒绝。 */
    @Test
    fun `压缩包缺少技能文件被拒绝`() {
        val result = installer().install(zip("alpha/README.md" to "说明"), "alpha")
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.NO_SKILL_FOUND, result.error.code)
    }

    /** 路径穿越条目让整个压缩包被拒绝。 */
    @Test
    fun `路径穿越条目被拒绝`() {
        val archive = zip(
            "alpha/SKILL.md" to SKILL_V1,
            "../evil.txt" to "内容",
        )
        val result = installer().install(archive, "alpha")
        assertTrue(result is SkillInstallResult.Failure)
        assertEquals(SkillInstallErrorCode.UNSAFE_ENTRY_PATH, result.error.code)
        assertTrue(!File(testsRoot, "evil.txt").exists())
    }

    /** 提交阶段失败时回滚旧版本。 */
    @Test
    fun `提交失败时回滚旧版本`() {
        val normal = installer()
        normal.install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        val failing = SkillPackageInstaller(
            root = skillsRoot,
            builtinSkillIds = { emptySet() },
            mover = FailingSkillFileMover(failWhenSourceContains = ".staging"),
        )
        val result = failing.install(
            archive = zip("alpha/SKILL.md" to SKILL_V2),
            candidatePath = "alpha",
            replaceExisting = true,
        )
        assertTrue(result is SkillInstallResult.Failure, "提交失败应返回失败：$result")
        assertEquals(SkillInstallErrorCode.COMMIT_FAILED, result.error.code)
        assertEquals(false, result.recoveryRequired)
        // 旧版本内容必须仍然可读，暂存与回收目录不得残留。
        assertTrue(File(skillsRoot, "alpha/SKILL.md").readText().contains("甲技能"))
        assertTrue(!File(skillsRoot, ".staging").exists())
        assertTrue(!File(skillsRoot, ".trash").exists())
    }

    /** 进程中断后按日志恢复旧版本。 */
    @Test
    fun `中断后按日志恢复旧版本`() {
        // 构造「旧版本已移入回收目录、新版本尚未落位」的中断状态。
        val skillDir = File(skillsRoot, "alpha")
        skillDir.mkdirs()
        File(skillDir, "SKILL.md").writeText(SKILL_V1)
        val trashDir = File(skillsRoot, ".trash/op1")
        trashDir.mkdirs()
        skillDir.renameTo(File(trashDir, "alpha"))
        File(skillsRoot, ".staging/op1").mkdirs()
        File(skillsRoot, ".staging/op1/SKILL.md").writeText(SKILL_V2)
        File(skillsRoot, ".journal").mkdirs()
        File(skillsRoot, ".journal/op1.json").writeText(
            "{\"operationId\":\"op1\",\"skillId\":\"alpha\",\"phase\":\"BACKED_UP\"," +
                "\"stagingRelative\":\".staging/op1\",\"trashRelative\":\".trash/op1\"}",
        )
        val installer = installer()
        val recovered = installer.recoverPendingOperations()
        assertEquals(listOf("op1"), recovered)
        assertTrue(File(skillsRoot, "alpha/SKILL.md").readText().contains("甲技能"))
        assertNull(File(skillsRoot, ".journal/op1.json").takeIf { it.exists() })
        assertTrue(!File(skillsRoot, ".staging/op1").exists())
        assertTrue(!File(skillsRoot, ".trash/op1").exists())
    }

    /** 卸载删除安装技能。 */
    @Test
    fun `卸载删除安装技能`() {
        val installer = installer()
        installer.install(zip("alpha/SKILL.md" to SKILL_V1), "alpha")
        val result = installer.uninstall("alpha")
        assertEquals(SkillRemoveResult.Success, result)
        assertTrue(!File(skillsRoot, "alpha").exists())
    }

    /** 内置技能不能卸载。 */
    @Test
    fun `内置技能不能卸载`() {
        val result = installer(builtin = setOf("alpha")).uninstall("alpha")
        assertTrue(result is SkillRemoveResult.Failure)
        assertEquals(SkillInstallErrorCode.BUILTIN_CONFLICT, result.error.code)
    }

    /**
     * 构造安装器。
     *
     * @param mover 目录移动实现
     * @param builtin 内置技能标识
     * @return 安装器
     * @author Joker.X
     */
    private fun installer(
        mover: SkillFileMover = AtomicSkillFileMover,
        builtin: Set<String> = emptySet(),
    ): SkillPackageInstaller = SkillPackageInstaller(
        root = skillsRoot,
        builtinSkillIds = { builtin },
        mover = mover,
    )

    /**
     * 构造测试压缩包。
     *
     * @param entries 条目路径与内容
     * @return 压缩包文件
     * @author Joker.X
     */
    private fun zip(vararg entries: Pair<String, String>): File {
        val file = File(testsRoot, "skill-" + UUID.randomUUID().toString() + ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (path, content) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        archives += file
        return file
    }

    private companion object {

        /** 旧版本技能文件。 */
        const val SKILL_V1 = "---\nname: alpha\ndisplay: 甲技能\ndescription: 旧版本\n---\n## 正文\n旧版本说明"

        /** 新版本技能文件。 */
        const val SKILL_V2 = "---\nname: alpha\ndisplay: 甲技能第二版\ndescription: 新版本\n---\n## 正文\n新版本说明"

        /** 另一个技能文件。 */
        const val SKILL_BETA = "---\nname: beta\ndisplay: 乙技能\ndescription: 另一个技能\n---\n## 正文\n乙说明"
    }
}

/**
 * 可指定失败条件的目录移动器。
 *
 * @param failWhenSourceContains 源路径包含该片段时抛错
 * @author Joker.X
 */
private class FailingSkillFileMover(
    private val failWhenSourceContains: String,
) : SkillFileMover {

    /** 满足条件时模拟移动失败。 */
    override fun move(source: File, target: File) {
        if (source.absolutePath.contains(failWhenSourceContains)) {
            throw IOException("模拟移动失败")
        }
        AtomicSkillFileMover.move(source, target)
    }

    /** 删除不制造失败。 */
    override fun delete(target: File) = AtomicSkillFileMover.delete(target)
}
