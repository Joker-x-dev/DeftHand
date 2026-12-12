package com.joker.defthand.feature.ai.api.model.subagent

import kotlinx.serialization.Serializable

/**
 * 子代理档案。
 *
 * 档案描述一类子任务的执行身份：名称用于主 Agent 指定派发对象与界面定位，[summary] 与
 * [whenToUse] 帮助主 Agent 判断何时该派发，[roleInstruction] 直接成为子代理的系统提示，
 * [explicitTools] 与 [disabledTools] 决定子代理可见的工具集合，[allowFileWriteAndTerminal]
 * 是写入文件与执行终端命令的唯一开关。
 *
 * [builtin] 由代码定义，持久化内容不能改写内置档案的其余字段；用户自定义档案 [builtin] 为 false。
 * [enabled] 为 false 时档案不出现在派发候选列表中，已保存的档案不会因为停用而丢失。
 *
 * [explicitTools] 为空表示只发布默认只读工具集合，包含 [ALL_TOOLS] 表示放开全部可用工具（仍受
 * 禁用集合、GUI 互斥约束与设备能力限制），否则只发布列出的工具。[disabledTools] 始终先于显式集合生效。
 *
 * @param name 档案名，kebab-case，派发时由主 Agent 引用
 * @param summary 一句话摘要，界面与工具说明共用
 * @param whenToUse 适用场景说明，帮助主 Agent 选择档案
 * @param toolHighlights 工具要点，展示给主 Agent 与用户的能力提示
 * @param roleInstruction 角色指令，作为子代理系统提示的正文
 * @param allowFileWriteAndTerminal 是否允许写入文件与执行终端命令
 * @param builtin 是否为内置档案
 * @param enabled 是否启用
 * @param explicitTools 显式工具集，空集合表示默认只读集合
 * @param disabledTools 禁用工具集
 * @author Joker.X
 */
@Serializable
data class SubagentProfile(
    val name: String = "",
    val summary: String = "",
    val whenToUse: String = "",
    val toolHighlights: List<String> = emptyList(),
    val roleInstruction: String = "",
    val allowFileWriteAndTerminal: Boolean = false,
    val builtin: Boolean = false,
    val enabled: Boolean = true,
    val explicitTools: List<String> = emptyList(),
    val disabledTools: List<String> = emptyList(),
) {

    /** 是否放开全部可用工具。 */
    val allowsAllTools: Boolean
        get() = explicitTools.isEmpty() || ALL_TOOLS in explicitTools

    /** 是否为可保存的完整档案。 */
    val ready: Boolean
        get() = isValidName(name) && summary.isNotBlank() && roleInstruction.isNotBlank()

    /**
     * 收敛取值。
     *
     * 持久化内容可能来自旧版本或被外部改写：名称统一转为小写 kebab-case，文本去除首尾空白，
     * 工具集去除空白项与重复项，[ALL_TOOLS] 之外的显式工具与禁用工具互斥时以禁用为准。
     *
     * @return 收敛后的档案
     * @author Joker.X
     */
    fun normalized(): SubagentProfile {
        val cleanDisabled = disabledTools.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanExplicit = explicitTools
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filterNot { tool -> tool in cleanDisabled }
        return copy(
            name = normalizeName(name),
            summary = summary.trim().replace(WHITESPACE, " "),
            whenToUse = whenToUse.trim().replace(WHITESPACE, " "),
            toolHighlights = toolHighlights
                .map { highlight -> highlight.trim() }
                .filter { highlight -> highlight.isNotEmpty() }
                .distinct(),
            roleInstruction = roleInstruction.trim(),
            explicitTools = cleanExplicit,
            disabledTools = cleanDisabled,
        )
    }

    /**
     * 解析展示用工具要点。
     *
     * 未显式声明工具要点时按显式工具集推导，使界面与工具说明始终给出用户可见的能力摘要。
     *
     * @return 最多 [TOOL_HIGHLIGHT_LIMIT] 条工具要点
     * @author Joker.X
     */
    fun resolvedToolHighlights(): List<String> {
        if (toolHighlights.isNotEmpty()) return toolHighlights
        val tools = explicitTools.filterNot { tool -> tool == ALL_TOOLS }
        return if (tools.isEmpty()) DEFAULT_HIGHLIGHTS else tools.take(TOOL_HIGHLIGHT_LIMIT)
    }

    companion object {

        /** 放开全部可用工具的标记。 */
        const val ALL_TOOLS = "*"

        /** 档案名最小长度。 */
        const val NAME_MIN_LENGTH = 2

        /** 档案名最大长度。 */
        const val NAME_MAX_LENGTH = 48

        /** 工具要点最多展示条数。 */
        const val TOOL_HIGHLIGHT_LIMIT = 8

        /** 未声明工具要点时展示的基础能力。 */
        private val DEFAULT_HIGHLIGHTS = listOf("read_file", "glob_files", "grep_files", "web_search")

        /** 空白字符匹配。 */
        private val WHITESPACE = Regex("\\s+")

        /** 档案名允许的字符形态。 */
        private val NAME_PATTERN = Regex("^[a-z0-9]+(?:-[a-z0-9]+)*$")

        /**
         * 判断档案名是否合法。
         *
         * @param name 档案名
         * @return 长度与字符形态都合法时为 true
         * @author Joker.X
         */
        fun isValidName(name: String): Boolean =
            name.length in NAME_MIN_LENGTH..NAME_MAX_LENGTH && NAME_PATTERN.matches(name)

        /**
         * 把任意文本收敛为合法的档案名。
         *
         * @param raw 原始名称
         * @return 小写 kebab-case 名称
         * @author Joker.X
         */
        fun normalizeName(raw: String): String = raw
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(NAME_MAX_LENGTH)
    }
}
