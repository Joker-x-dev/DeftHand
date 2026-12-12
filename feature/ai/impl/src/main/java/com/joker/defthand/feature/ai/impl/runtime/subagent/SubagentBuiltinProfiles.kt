package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile

/**
 * 内置子代理档案。
 *
 * 与 Eta 的内置清单对齐：只读探索（explore）、工程执行（coder）与只读规划（plan）。
 * 内置档案由代码定义，持久化内容只能启停，不能改写定义；用户需要新的执行身份时创建自定义档案。
 *
 * 三个内置档案都不放开写入与终端：写入能力必须由用户在新档案或自定义档案中显式开启，
 * 默认配置下子代理只能读取证据并回报结论。
 *
 * @author Joker.X
 */
internal object SubagentBuiltinProfiles {

    /** 只读探索档案。 */
    val EXPLORE = SubagentProfile(
        name = "explore",
        summary = "只读探索与多源信息检索",
        whenToUse = "需要在文件、日志、网页或设备状态中快速查找证据，并且不希望改动任何内容时使用",
        toolHighlights = listOf("read_file", "glob_files", "grep_files", "web_search", "get_logcat"),
        roleInstruction = "你是只读探索子代理（explore）。你的职责是快速、准确地检索文件、系统状态与网页资料，" +
            "严禁尝试修改文件、设备状态或安装内容。在最终回复中直接给出结构化证据、关键路径与时间点、" +
            "以及可以支撑结论的摘要。",
        allowFileWriteAndTerminal = false,
        builtin = true,
    )

    /** 工程执行档案。 */
    val CODER = SubagentProfile(
        name = "coder",
        summary = "工程执行、文件编辑与命令运行",
        whenToUse = "需要委派一段独立实现或排查工作，包括读写文件、运行命令并验证结果时使用",
        toolHighlights = listOf("read_file", "write_file", "edit_file", "grep_files", "web_search"),
        roleInstruction = "你是工程执行子代理（coder）。你可以在授权范围内读取、写入文件并运行命令，" +
            "完成后必须说明改动了哪些文件、执行了哪些命令、关键输出与验证结果，以及仍未完成的事项。" +
            "你无法看到主 Agent 的上下文，涉及路径、包名或约束时以任务描述中的信息为准；" +
            "信息不足时在最终回复中列出需要主 Agent 补充的内容，而不是直接向终端用户提问。",
        allowFileWriteAndTerminal = true,
        builtin = true,
    )

    /** 只读规划档案。 */
    val PLAN = SubagentProfile(
        name = "plan",
        summary = "只读架构分析与分步方案设计",
        whenToUse = "需要在动手前先得到分步实施方案、关键文件定位与风险权衡时使用",
        toolHighlights = listOf("read_file", "glob_files", "grep_files", "web_search", "skills_read"),
        roleInstruction = "你是只读规划子代理（plan）。你拥有只读检索能力，不得修改文件或执行破坏性操作。" +
            "在最终回复中清晰列出：已确认的事实、仍待核实的关键问题、分步执行方案与风险权衡。",
        allowFileWriteAndTerminal = false,
        builtin = true,
    )

    /** 内置档案列表，顺序即派发候选顺序。 */
    val ALL: List<SubagentProfile> = listOf(EXPLORE, CODER, PLAN)

    /** 内置档案名集合。 */
    val NAMES: Set<String> = ALL.mapTo(linkedSetOf()) { profile -> profile.name }

    /** 未指定档案时使用的默认档案名。 */
    const val DEFAULT_NAME = "explore"
}
