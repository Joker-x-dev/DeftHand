package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.File
import java.nio.file.Files

/**
 * 技能路径约束。
 *
 * 技能内容来自两类不可信来源：用户安装的技能包与外部仓库，因此所有路径在读写前都先做词法收敛，
 * 再对安装源做一次真实路径包含校验。校验规则固定为：拒绝空路径、绝对路径、反斜杠、空段、
 * 当前目录段、上级目录段、URI scheme、控制字符与超长路径；安装源额外拒绝符号链接。
 *
 * 词法收敛负责表达「这条路径允许被解释成什么」，真实路径校验负责保证文件系统层没有绕过，
 * 两层同时存在才能覆盖 `assets` 与私有目录两种载体。
 *
 * @author Joker.X
 */
internal object SkillPathGuard {

    /** 技能资源根目录名。 */
    const val SKILL_ROOT = "skills"

    /** 技能说明文件名。 */
    const val SKILL_FILE = "SKILL.md"

    /** 技能引用最大长度。 */
    const val MAX_SKILL_REFERENCE = 500

    /** 资源相对路径最大长度。 */
    const val MAX_RELATIVE_PATH = 1_000

    /** 资源相对路径最大层级。 */
    const val MAX_PATH_DEPTH = 16

    /**
     * 把技能引用收敛为目录名。
     *
     * 接受技能 id、`skills/<id>` 目录与 `skills/<id>/SKILL.md` 路径三种写法；
     * 其它包含分隔符、上级目录或非法字符的写法返回 null。
     *
     * @param reference 技能引用
     * @return 技能目录名，非法时为 null
     * @author Joker.X
     */
    fun normalizeSkillId(reference: String): String? {
        val trimmed = reference.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_SKILL_REFERENCE) return null
        var value = trimmed
        if (value.startsWith(SKILL_ROOT + "/")) {
            value = value.substring(SKILL_ROOT.length + 1)
        }
        if (value.endsWith("/" + SKILL_FILE)) {
            value = value.removeSuffix("/" + SKILL_FILE)
        }
        if (value.isEmpty() || value == SKILL_FILE) return null
        if (value.contains('/') || value.contains('\\')) return null
        if (value == "." || value == "..") return null
        if (value.any { character -> !isSafeNameCharacter(character) }) return null
        return value
    }

    /**
     * 收敛技能内资源相对路径。
     *
     * 通过校验的路径只由普通路径段组成，段数不超过 [MAX_PATH_DEPTH]。
     *
     * @param relativePath 资源相对路径
     * @return 收敛后的相对路径，非法时为 null
     * @author Joker.X
     */
    fun normalizeRelativePath(relativePath: String): String? {
        val segments = splitSegments(relativePath) ?: return null
        return segments.joinToString("/")
    }

    /**
     * 拆出并校验路径段。
     *
     * 拒绝空路径、超长路径、控制字符、反斜杠、绝对路径、空段、当前目录段、上级目录段、
     * 首段 URI scheme 与超过 [MAX_PATH_DEPTH] 的层级。
     *
     * @param relativePath 资源相对路径
     * @return 通过校验的路径段，非法时为 null
     * @author Joker.X
     */
    fun splitSegments(relativePath: String): List<String>? {
        if (relativePath.isEmpty() || relativePath.length > MAX_RELATIVE_PATH) return null
        if (relativePath.startsWith("/")) return null
        if (relativePath.any { character ->
                character == '\\' || character == '\u0000' || character.isISOControl()
            }
        ) {
            return null
        }
        val segments = relativePath.split('/')
        if (segments.size > MAX_PATH_DEPTH) return null
        if (segments.any { segment -> segment.isEmpty() || segment == "." || segment == ".." }) {
            return null
        }
        if (segments.first().contains(':')) return null
        return segments
    }

    /**
     * 把相对路径解析为技能根目录内的真实文件。
     *
     * 逐段拒绝符号链接，最后用规范路径确认目标仍在根目录内；目标等于根目录时同样视为非法，
     * 保证读取方拿到的始终是某个子路径。
     *
     * @param root 技能根目录
     * @param relativePath 已通过词法收敛的相对路径
     * @return 根目录内的真实文件，越界或含符号链接时为 null
     * @author Joker.X
     */
    fun resolveInside(root: File, relativePath: String): File? {
        val segments = splitSegments(relativePath) ?: return null
        val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: return null
        var current = canonicalRoot
        segments.forEach { segment ->
            current = File(current, segment)
            if (Files.isSymbolicLink(current.toPath())) return null
        }
        val canonicalTarget = runCatching { current.canonicalFile }.getOrNull() ?: return null
        val rootPath = canonicalRoot.toPath()
        val targetPath = canonicalTarget.toPath()
        if (targetPath == rootPath || !targetPath.startsWith(rootPath)) return null
        return canonicalTarget
    }

    /**
     * 判断目录名是否可直接作为技能标识。
     *
     * 安装包内的目录名可能来自外部仓库，写入前按同一套字符规则收敛。
     *
     * @param name 目录名
     * @return 合法时为 true
     * @author Joker.X
     */
    fun isSafeSkillId(name: String): Boolean =
        name.isNotEmpty() &&
            name.length <= MAX_SKILL_REFERENCE &&
            !name.startsWith(".") &&
            name.none { character -> !isSafeNameCharacter(character) }

    /**
     * 判断单个文件名字符是否安全。
     *
     * @param character 字符
     * @return 可安全出现在技能标识与路径段中时为 true
     * @author Joker.X
     */
    private fun isSafeNameCharacter(character: Char): Boolean {
        if (character == '\u0000' || character.isISOControl()) return false
        return when (character) {
            '/', '\\', ':', '*', '?', '"', '<', '>', '|' -> false
            else -> true
        }
    }
}
