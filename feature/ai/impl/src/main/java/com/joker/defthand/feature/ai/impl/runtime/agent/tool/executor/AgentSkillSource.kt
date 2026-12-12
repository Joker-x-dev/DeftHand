package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.Skill
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPathGuard
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能读取工具共用的路径约束、结果类型与数据来源契约。
 *
 * 技能列表与元信息复用 [com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry]，
 * 本文件只负责把技能正文与技能目录内资源读取为有界文本。资源路径在执行器与数据来源两处
 * 分别做词法收敛，禁止空段、`.`、`..`、反斜杠、绝对路径与 URI scheme，保证读取不越出技能目录。
 *
 * @author Joker.X
 */

/**
 * 技能路径校验。
 *
 * 采用词法收敛而不是文件系统真实路径：技能资源位于 APK 的 assets 目录，不存在符号链接，
 * 逐段校验即可保证结果落在技能根目录内。
 *
 * @author Joker.X
 */
internal object AgentSkillPaths {

    /** 技能资源根目录，与技能引擎共用同一约定。 */
    const val SKILL_ROOT = SkillPathGuard.SKILL_ROOT

    /** 技能说明文件名。 */
    const val SKILL_FILE = SkillPathGuard.SKILL_FILE

    /** 技能引用最大长度。 */
    const val MAX_SKILL_REFERENCE = SkillPathGuard.MAX_SKILL_REFERENCE

    /** 资源相对路径最大长度。 */
    const val MAX_RELATIVE_PATH = SkillPathGuard.MAX_RELATIVE_PATH

    /**
     * 把技能引用收敛为目录名。
     *
     * 接受技能 id、`skills/<id>` 目录与 `skills/<id>/SKILL.md` 路径三种写法；
     * 其它包含分隔符或上级目录的写法返回 null。
     *
     * @param reference 技能引用
     * @return 技能目录名，非法时为 null
     * @author Joker.X
     */
    fun normalizeSkillId(reference: String): String? =
        SkillPathGuard.normalizeSkillId(reference)

    /**
     * 收敛技能内资源相对路径。
     *
     * 拒绝空路径、超长路径、绝对路径、反斜杠、空段、当前目录段、上级目录段与 URI scheme，
     * 通过校验的路径只由普通路径段组成。
     *
     * @param relativePath 资源相对路径
     * @return 收敛后的相对路径，非法时为 null
     * @author Joker.X
     */
    fun normalizeRelative(relativePath: String): String? =
        SkillPathGuard.normalizeRelativePath(relativePath)

    /**
     * 按引用解析技能。
     *
     * 先按 id 精确匹配，再按收敛后的 id、名称与展示名匹配，最后忽略大小写匹配，
     * 使模型给出路径、名称或展示名都能落到同一技能。
     *
     * @param skills 已装载技能
     * @param reference 技能引用
     * @return 匹配到的技能，无法匹配时为 null
     * @author Joker.X
     */
    fun resolveSkill(skills: List<Skill>, reference: String): Skill? {
        val trimmed = reference.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_SKILL_REFERENCE) return null
        skills.firstOrNull { skill -> skill.id == trimmed }?.let { skill -> return skill }
        val normalized = normalizeSkillId(trimmed) ?: return null
        skills.firstOrNull { skill -> skill.id == normalized }?.let { skill -> return skill }
        skills.firstOrNull { skill -> skill.name == normalized || skill.display == normalized }
            ?.let { skill -> return skill }
        skills.firstOrNull { skill -> skill.id.equals(normalized, ignoreCase = true) }
            ?.let { skill -> return skill }
        return skills.firstOrNull { skill ->
            skill.name.equals(normalized, ignoreCase = true) ||
                skill.display.equals(normalized, ignoreCase = true)
        }
    }
}

/**
 * 技能正文读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentSkillRead {

    /**
     * 读取到正文。
     *
     * @param path 技能说明在 assets 中的路径
     * @param text 正文全文
     * @author Joker.X
     */
    data class Content(val path: String, val text: String) : AgentSkillRead

    /** 技能不存在。 */
    data object SkillNotFound : AgentSkillRead

    /** 正文读取失败。 */
    data object Failed : AgentSkillRead
}

/**
 * 技能资源读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentSkillResourceRead {

    /**
     * 读取到文本资源。
     *
     * @param relativePath 收敛后的资源相对路径
     * @param text 资源全文
     * @author Joker.X
     */
    data class Content(val relativePath: String, val text: String) : AgentSkillResourceRead

    /** 技能不存在。 */
    data object SkillNotFound : AgentSkillResourceRead

    /** 路径越出技能目录。 */
    data object PathOutsideRoot : AgentSkillResourceRead

    /** 资源不存在。 */
    data object ResourceNotFound : AgentSkillResourceRead

    /** 资源不是 UTF-8 文本。 */
    data object Binary : AgentSkillResourceRead

    /** 资源超过单次读取上限。 */
    data object TooLarge : AgentSkillResourceRead

    /** 资源读取失败。 */
    data object Failed : AgentSkillResourceRead
}

/**
 * 技能数据来源。
 *
 * 技能列表与元信息来自技能仓库，正文与资源来自技能包；单元测试通过假实现验证筛选、
 * 截断与路径约束，不依赖真实 assets。
 *
 * @author Joker.X
 */
internal interface AgentSkillSource {

    /**
     * 已装载技能。
     *
     * @return 技能列表
     * @author Joker.X
     */
    fun skills(): List<Skill>

    /**
     * 列出技能目录内的资源相对路径。
     *
     * @param skillId 技能目录名
     * @return 资源相对路径列表
     * @author Joker.X
     */
    fun resources(skillId: String): List<String>

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能目录名
     * @return 正文读取结果
     * @author Joker.X
     */
    fun readSkill(skillId: String): AgentSkillRead

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能目录名
     * @param relativePath 未收敛的资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    fun readResource(skillId: String, relativePath: String): AgentSkillResourceRead
}

/**
 * 技能文本截断。
 *
 * 三个技能读取工具共用同一字符预算：默认 16000 字符，允许 512 到 64000 字符；
 * 截断点不落在代理对中间，避免返回半个字符。
 *
 * @author Joker.X
 */
internal object AgentSkillTextPreview {

    /** 默认返回字符数。 */
    const val DEFAULT_MAX_CHARS = 16_000

    /** 最小返回字符数。 */
    const val MIN_MAX_CHARS = 512

    /** 最大返回字符数。 */
    const val MAX_MAX_CHARS = 64_000

    /**
     * 按字符预算截断文本。
     *
     * @param text 全文
     * @param maxChars 字符预算
     * @return 截断后的文本与是否发生截断
     * @author Joker.X
     */
    fun limit(text: String, maxChars: Int): Pair<String, Boolean> {
        if (text.length <= maxChars) return text to false
        var end = maxChars
        if (end > 0 && text[end - 1].isHighSurrogate()) end -= 1
        return text.substring(0, end) to true
    }

    /**
     * 校验字符预算。
     *
     * @param maxChars 字符预算
     * @return 合法时为 null，否则为拒绝原因
     * @author Joker.X
     */
    fun rejectionReason(maxChars: Int): String? = if (maxChars in MIN_MAX_CHARS..MAX_MAX_CHARS) {
        null
    } else {
        "maxChars 必须在 " + MIN_MAX_CHARS + " 到 " + MAX_MAX_CHARS + " 之间。"
    }
}
