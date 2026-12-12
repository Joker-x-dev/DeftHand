package com.joker.defthand.feature.ai.impl.runtime.skill
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 技能包内可安装的候选技能。
 *
 * @param id 技能标识，取技能目录名
 * @param name 技能名
 * @param display 展示名
 * @param description 一句话说明
 * @param relativePath 技能目录在压缩包内的相对路径，根目录技能为空字符串
 * @author Joker.X
 */
internal data class SkillArchiveCandidate(
    val id: String,
    val name: String,
    val display: String,
    val description: String,
    val relativePath: String,
)

/**
 * 已安装技能摘要，用于安装结果回传。
 *
 * @param id 技能标识
 * @param display 展示名
 * @param description 一句话说明
 * @author Joker.X
 */
internal data class InstalledSkill(
    val id: String,
    val display: String,
    val description: String,
)

/**
 * 安装失败原因。
 *
 * 每个取值对应一类可区分的处置方式：压缩包非法、结构不合规、与内置技能冲突、目标不可覆盖、
 * 写入失败与需要恢复。合并原因会让页面只能提示「安装失败」，无法给出下一步动作。
 *
 * @author Joker.X
 */
internal enum class SkillInstallErrorCode {

    /** 压缩包无法打开或已损坏。 */
    INVALID_ARCHIVE,

    /** 压缩包超过体积上限。 */
    ARCHIVE_TOO_LARGE,

    /** 压缩包条目数超过上限。 */
    TOO_MANY_ENTRIES,

    /** 单个条目超过体积上限。 */
    ENTRY_TOO_LARGE,

    /** 解压总内容超过体积上限。 */
    EXTRACTED_CONTENT_TOO_LARGE,

    /** 条目路径包含非法段或过深。 */
    UNSAFE_ENTRY_PATH,

    /** 压缩包内存在重复条目。 */
    DUPLICATE_ENTRY,

    /** 压缩包内没有 SKILL.md。 */
    NO_SKILL_FOUND,

    /** 选定的技能目录无法匹配任何候选。 */
    INVALID_SELECTION,

    /** SKILL.md 缺少必要元数据或正文。 */
    INVALID_SKILL,

    /** 目标技能与内置技能重名，内置技能不可被覆盖。 */
    BUILTIN_CONFLICT,

    /** 目标技能已存在且未请求覆盖。 */
    TARGET_EXISTS,

    /** 目标标识非法，不能作为目录名。 */
    INVALID_SKILL_ID,

    /** 文件写入或移动失败。 */
    IO_ERROR,

    /** 提交阶段失败，旧版本可能仍留在恢复目录。 */
    COMMIT_FAILED,
}

/**
 * 安装失败详情。
 *
 * @param code 失败原因
 * @param message 面向用户的说明
 * @author Joker.X
 */
internal data class SkillInstallError(
    val code: SkillInstallErrorCode,
    val message: String,
)

/**
 * 压缩包检查结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillArchiveInspection {

    /**
     * 检查成功。
     *
     * @param candidates 包内全部可安装技能
     * @author Joker.X
     */
    data class Success(val candidates: List<SkillArchiveCandidate>) : SkillArchiveInspection

    /**
     * 检查失败。
     *
     * @param error 失败详情
     * @author Joker.X
     */
    data class Failure(val error: SkillInstallError) : SkillArchiveInspection
}

/**
 * 安装结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillInstallResult {

    /**
     * 安装成功。
     *
     * @param installed 本次安装的技能
     * @author Joker.X
     */
    data class Success(val installed: List<InstalledSkill>) : SkillInstallResult

    /**
     * 安装失败。
     *
     * @param error 失败详情
     * @param recoveryRequired 自动回滚不完整，应用私有恢复目录中保留了旧版本备份
     * @param skillId 冲突或受限的目标技能标识，供页面提示与覆盖确认使用；与具体目标无关的失败为 null
     * @author Joker.X
     */
    data class Failure(
        val error: SkillInstallError,
        val recoveryRequired: Boolean = false,
        val skillId: String? = null,
    ) : SkillInstallResult
}

/**
 * 卸载结果。
 *
 * @author Joker.X
 */
internal sealed interface SkillRemoveResult {

    /** 卸载成功。 */
    data object Success : SkillRemoveResult

    /**
     * 卸载失败。
     *
     * @param error 失败详情
     * @author Joker.X
     */
    data class Failure(val error: SkillInstallError) : SkillRemoveResult
}
