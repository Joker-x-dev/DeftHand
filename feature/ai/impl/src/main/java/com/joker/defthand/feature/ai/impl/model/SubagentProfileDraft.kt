package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile

/**
 * 子代理档案编辑草稿。
 *
 * 承载新增、编辑与只读查看共用的表单输入：内置档案以只读形态打开，只允许切换启停；
 * 已有自定义档案的档案名不可修改，避免改名后出现两个指向同一意图的档案。
 *
 * 工具集在界面上以逗号分隔文本编辑，保存前统一解析为名称列表，禁止集合与允许集合同时存在时
 * 由档案模型收敛。
 *
 * @param name 档案名输入
 * @param summary 摘要输入
 * @param whenToUse 适用场景输入
 * @param roleInstruction 角色指令输入
 * @param explicitTools 显式工具集输入
 * @param disabledTools 禁用工具集输入
 * @param allowFileWriteAndTerminal 是否允许写入文件与运行命令
 * @param builtin 是否为内置档案
 * @param existing 是否为已保存档案
 * @param enabled 当前启用状态，保存时沿用
 * @author Joker.X
 */
internal data class SubagentProfileDraft(
    val name: String = "",
    val summary: String = "",
    val whenToUse: String = "",
    val roleInstruction: String = "",
    val explicitTools: String = "",
    val disabledTools: String = "",
    val allowFileWriteAndTerminal: Boolean = false,
    val builtin: Boolean = false,
    val existing: Boolean = false,
    val enabled: Boolean = true,
) {

    /** 是否只读：内置档案只能查看与启停。 */
    val readOnly: Boolean
        get() = builtin

    /** 档案名是否可编辑。 */
    val nameEditable: Boolean
        get() = !existing && !builtin

    /**
     * 转换为档案模型。
     *
     * @return 收敛后的档案
     * @author Joker.X
     */
    fun toProfile(): SubagentProfile = SubagentProfile(
        name = SubagentProfile.normalizeName(name),
        summary = summary,
        whenToUse = whenToUse,
        roleInstruction = roleInstruction,
        allowFileWriteAndTerminal = allowFileWriteAndTerminal,
        builtin = builtin,
        enabled = enabled,
        explicitTools = parseToolList(explicitTools),
        disabledTools = parseToolList(disabledTools),
    ).normalized()

    companion object {

        /**
         * 由已保存档案构造草稿。
         *
         * @param profile 已保存档案
         * @return 编辑草稿
         * @author Joker.X
         */
        fun from(profile: SubagentProfile): SubagentProfileDraft = SubagentProfileDraft(
            name = profile.name,
            summary = profile.summary,
            whenToUse = profile.whenToUse,
            roleInstruction = profile.roleInstruction,
            explicitTools = profile.explicitTools.joinToString(separator = ", "),
            disabledTools = profile.disabledTools.joinToString(separator = ", "),
            allowFileWriteAndTerminal = profile.allowFileWriteAndTerminal,
            builtin = profile.builtin,
            existing = true,
            enabled = profile.enabled,
        )
    }
}

/**
 * 解析工具集输入文本。
 *
 * 逗号、换行与空格都作为分隔符，空白项与重复项被丢弃，保留输入顺序。
 *
 * @param raw 输入文本
 * @return 工具名列表
 * @author Joker.X
 */
internal fun parseToolList(raw: String): List<String> = raw
    .split(',', '\n', ' ')
    .map { tool -> tool.trim() }
    .filter { tool -> tool.isNotEmpty() }
    .distinct()

/**
 * 子代理档案表单校验失败原因。
 *
 * @author Joker.X
 */
internal enum class SubagentProfileErrorCode {

    /** 档案名不合法。 */
    NAME_INVALID,

    /** 摘要为空。 */
    SUMMARY_REQUIRED,

    /** 角色指令为空。 */
    ROLE_REQUIRED,
}

/**
 * 子代理档案表单校验结果。
 *
 * @param code 失败原因
 * @author Joker.X
 */
internal data class SubagentProfileError(
    val code: SubagentProfileErrorCode,
)

/**
 * 校验编辑草稿。
 *
 * @param draft 编辑草稿
 * @return 首个校验失败原因，通过时为 null
 * @author Joker.X
 */
internal fun validateSubagentProfileDraft(draft: SubagentProfileDraft): SubagentProfileError? {
    if (!SubagentProfile.isValidName(SubagentProfile.normalizeName(draft.name))) {
        return SubagentProfileError(SubagentProfileErrorCode.NAME_INVALID)
    }
    if (draft.summary.isBlank()) return SubagentProfileError(SubagentProfileErrorCode.SUMMARY_REQUIRED)
    if (draft.roleInstruction.isBlank()) return SubagentProfileError(SubagentProfileErrorCode.ROLE_REQUIRED)
    return null
}

/**
 * 操作结果提示。
 *
 * @author Joker.X
 */
internal enum class SubagentProfilesNotice {

    /** 保存成功。 */
    SAVED,

    /** 删除成功。 */
    DELETED,

    /** 保存失败。 */
    SAVE_FAILED,

    /** 删除失败。 */
    DELETE_FAILED,

    /** 启停失败。 */
    TOGGLE_FAILED,
}
