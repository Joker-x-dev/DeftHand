package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentBuiltinProfiles

/**
 * 子代理档案页预览数据。
 *
 * 覆盖内置档案、启用中的自定义档案与已停用自定义档案三种形态，使预览能同时验证只读详情、
 * 工具摘要与开关状态；数据为固定值，不读取本地存储。
 *
 * @author Joker.X
 */
internal object SubagentProfilesPreviewData {

    /** 启用中的自定义档案。 */
    val custom = SubagentProfile(
        name = "log-auditor",
        summary = "日志审计与异常定位",
        whenToUse = "需要从大量日志中定位崩溃原因时使用",
        roleInstruction = "你是日志审计子代理。定位异常堆栈、给出时间线与根因判断。",
        toolHighlights = listOf("get_logcat", "grep_files", "read_file"),
        allowFileWriteAndTerminal = false,
        builtin = false,
        enabled = true,
    )

    /** 已停用的自定义档案。 */
    val disabled = SubagentProfile(
        name = "apk-inspector",
        summary = "安装包结构与权限核对",
        whenToUse = "需要核对 APK 权限与组件声明时使用",
        roleInstruction = "你是安装包核对子代理。列出权限、导出组件与可疑声明。",
        toolHighlights = listOf("list_directory", "read_file"),
        allowFileWriteAndTerminal = false,
        builtin = false,
        enabled = false,
    )

    /** 预览档案列表。 */
    val profiles: List<SubagentProfile> = SubagentBuiltinProfiles.ALL + listOf(custom, disabled)
}
