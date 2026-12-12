package com.joker.defthand.feature.ai.impl.runtime.skill

/**
 * 技能压缩包的体积与路径约束。
 *
 * 压缩包来自外部仓库，必须在解压前约束条目数量、单条与整体体积，避免解压炸弹占满存储；
 * 路径约束与资源读取共用同一套规则，保证「能解压出来」与「能安全读回」是同一个集合。
 *
 * @author Joker.X
 */
internal object SkillArchiveValidation {

    /** 压缩包体积上限。 */
    const val MAX_ARCHIVE_BYTES: Long = 32L * 1024 * 1024

    /** 条目数量上限。 */
    const val MAX_ENTRIES: Int = 2_000

    /** 单条目解压体积上限。 */
    const val MAX_ENTRY_BYTES: Long = 4L * 1024 * 1024

    /** 解压总内容体积上限。 */
    const val MAX_TOTAL_BYTES: Long = 48L * 1024 * 1024

    /** 技能说明文件体积上限。 */
    const val MAX_SKILL_FILE_BYTES: Long = 1024L * 1024

    /** 条目路径最大层级。 */
    const val MAX_PATH_DEPTH: Int = SkillPathGuard.MAX_PATH_DEPTH

    /**
     * 收敛压缩包条目的相对路径。
     *
     * 压缩包条目以 `/` 分隔，目录条目以 `/` 结尾；先去掉结尾分隔符，再按资源路径规则校验。
     *
     * @param raw 条目原始名称
     * @return 收敛后的相对路径，非法时为 null
     * @author Joker.X
     */
    fun normalizeEntry(raw: String): String? {
        if (raw.isEmpty()) return null
        val trimmed = raw.removeSuffix("/")
        if (trimmed.isEmpty()) return null
        val segments = SkillPathGuard.splitSegments(trimmed) ?: return null
        if (segments.size > MAX_PATH_DEPTH) return null
        return segments.joinToString("/")
    }

    /**
     * 判断条目是否为技能说明文件。
     *
     * @param entryPath 收敛后的条目路径
     * @return 文件名等于 SKILL.md 时为 true
     * @author Joker.X
     */
    fun isSkillFile(entryPath: String): Boolean =
        entryPath == SkillPathGuard.SKILL_FILE ||
            entryPath.endsWith("/" + SkillPathGuard.SKILL_FILE)

    /**
     * 取条目所在目录。
     *
     * @param entryPath 收敛后的条目路径
     * @return 目录路径，根目录条目为 null
     * @author Joker.X
     */
    fun parentPath(entryPath: String): String? {
        val separator = entryPath.lastIndexOf('/')
        return if (separator < 0) null else entryPath.substring(0, separator)
    }

    /**
     * 由技能目录推导技能标识。
     *
     * 根目录技能没有目录名，使用压缩包文件名兜底，保证标识稳定且可读。
     *
     * @param parentPath 技能目录路径，null 表示根目录
     * @param archiveName 压缩包文件名
     * @return 技能标识，无法推导时为 null
     * @author Joker.X
     */
    fun deriveSkillId(parentPath: String?, archiveName: String): String? {
        val candidate = if (parentPath.isNullOrEmpty()) {
            archiveName.removeSuffix(".zip").removeSuffix(".ZIP")
        } else {
            parentPath.substringAfterLast('/')
        }
        return candidate.takeIf { id -> SkillPathGuard.isSafeSkillId(id) }
    }
}
