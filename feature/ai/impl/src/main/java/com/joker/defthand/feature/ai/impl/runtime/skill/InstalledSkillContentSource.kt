package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.nio.file.Files
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 基于应用私有目录的技能来源。
 *
 * 用户安装的技能位于 `filesDir/skills/<id>/`，与内置技能同构：`SKILL.md` 提供元数据与正文，
 * 其余文件是该技能的资源。目录下以点开头的条目属于安装暂存、备份与事务日志，不属于任何技能，
 * 枚举时整体跳过。
 *
 * 本来源的路径处理比 assets 多一层真实路径校验：安装目录来自外部压缩包，必须保证读取目标
 * 仍在技能根目录内且不含符号链接。
 *
 * @param root 技能根目录
 * @author Joker.X
 */
internal class InstalledSkillContentSource(
    private val root: File,
) : SkillContentSource {

    /** 安装技能来源标识。 */
    override val origin: SkillOrigin = SkillOrigin.INSTALLED

    /** 已装载技能的缓存，避免每次列举都重新读取磁盘。 */
    @Volatile
    private var cached: List<Skill>? = null

    /**
     * 扫描并解析已安装技能。
     *
     * @return 已解析技能，按标识排序
     * @author Joker.X
     */
    override fun loadSkills(): List<Skill> {
        cached?.let { skills -> return skills }
        val skills = listSkillDirectories()
            .mapNotNull { directory ->
                val text = readFileText(directory, SkillPathGuard.SKILL_FILE, SkillTextDecoder.MAX_SKILL_BYTES)
                    ?: return@mapNotNull null
                SkillParser.parse(directory.name, text)?.copy(origin = SkillOrigin.INSTALLED)
            }
            .sortedBy { skill -> skill.id }
        cached = skills
        return skills
    }

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能标识
     * @return 正文，读取失败或不是文本时为 null
     * @author Joker.X
     */
    override fun readSkillText(skillId: String): String? {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return null
        val skillRoot = resolveSkillRoot(id) ?: return null
        return readFileText(skillRoot, SkillPathGuard.SKILL_FILE, SkillTextDecoder.MAX_SKILL_BYTES)
    }

    /**
     * 递归列出技能目录内的资源相对路径。
     *
     * @param skillId 技能标识
     * @return 资源相对路径，按字典序排序
     * @author Joker.X
     */
    override fun listResources(skillId: String): List<String> {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return emptyList()
        val skillRoot = resolveSkillRoot(id) ?: return emptyList()
        val resources = mutableListOf<String>()
        val pending = ArrayDeque<Pair<File, Int>>()
        pending.add(skillRoot to 0)
        while (pending.isNotEmpty() && resources.size < MAX_RESOURCES) {
            val (directory, depth) = pending.removeFirst()
            if (depth > SkillPathGuard.MAX_PATH_DEPTH) return emptyList()
            val children = directory.listFiles()?.sortedBy { child -> child.name } ?: return emptyList()
            children.forEach { child ->
                if (resources.size >= MAX_RESOURCES) return@forEach
                if (Files.isSymbolicLink(child.toPath())) return emptyList()
                val relative = child.relativeTo(skillRoot).invariantSeparatorsPath
                if (child.isDirectory) {
                    pending.add(child to depth + 1)
                } else if (child.isFile) {
                    resources += relative
                }
            }
        }
        return resources.sorted()
    }

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能标识
     * @param relativePath 原始资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    override fun readResource(skillId: String, relativePath: String): SkillResourceRead {
        val id = SkillPathGuard.normalizeSkillId(skillId) ?: return SkillResourceRead.NotFound
        val skillRoot = resolveSkillRoot(id) ?: return SkillResourceRead.NotFound
        val normalized = SkillPathGuard.normalizeRelativePath(relativePath)
            ?: return SkillResourceRead.PathOutsideRoot
        val target = SkillPathGuard.resolveInside(skillRoot, normalized)
            ?: return SkillResourceRead.PathOutsideRoot
        return when (val read = SkillTextDecoder.readFile(target, SkillTextDecoder.MAX_RESOURCE_BYTES)) {
            is SkillTextRead.Text -> SkillResourceRead.Content(normalized, read.text)
            SkillTextRead.NotFound -> SkillResourceRead.NotFound
            SkillTextRead.Binary -> SkillResourceRead.Binary
            SkillTextRead.TooLarge -> SkillResourceRead.TooLarge
            SkillTextRead.Failed -> SkillResourceRead.Failed
        }
    }

    /** 丢弃缓存，使下次枚举重新扫描磁盘。 */
    override fun invalidate() {
        cached = null
    }

    /**
     * 列出可用的技能目录。
     *
     * @return 技能目录，按名称排序
     * @author Joker.X
     */
    private fun listSkillDirectories(): List<File> {
        val children = root.listFiles()?.sortedBy { child -> child.name } ?: return emptyList()
        return children.filter { child ->
            child.isDirectory &&
                !Files.isSymbolicLink(child.toPath()) &&
                SkillPathGuard.isSafeSkillId(child.name)
        }
    }

    /**
     * 解析技能根目录的真实路径。
     *
     * @param skillId 技能标识
     * @return 根目录内的技能目录，越界或不存在时为 null
     * @author Joker.X
     */
    private fun resolveSkillRoot(skillId: String): File? {
        val directory = SkillPathGuard.resolveInside(root, skillId) ?: return null
        return directory.takeIf { it.isDirectory }
    }

    /**
     * 读取技能目录内指定文件的文本。
     *
     * @param skillRoot 技能根目录
     * @param relativePath 相对路径
     * @param maxBytes 字节上限
     * @return 文本，读取失败或不是文本时为 null
     * @author Joker.X
     */
    private fun readFileText(skillRoot: File, relativePath: String, maxBytes: Int): String? {
        val target = SkillPathGuard.resolveInside(skillRoot, relativePath) ?: return null
        return (SkillTextDecoder.readFile(target, maxBytes) as? SkillTextRead.Text)?.text
    }

    /** 资源枚举上限。 */
    private companion object {

        /** 单个技能资源枚举数量上限。 */
        const val MAX_RESOURCES = 100
    }
}
