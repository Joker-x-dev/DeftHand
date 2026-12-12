package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile

/**
 * 子代理系统提示组装。
 *
 * 子代理与主 Agent 使用同一套模型配置，身份差异完全由系统提示表达：先声明子代理的运行边界
 * （只能看到任务描述、结果只回传主 Agent、不向终端用户提问），再注入档案的角色指令。
 *
 * @author Joker.X
 */
internal object SubagentPrompts {

    /** 子代理身份与边界说明。 */
    private const val ROLE_HEADER =
        "你当前作为子代理（子智能体）运行。你收到的 user 消息由主 Agent 派发，而不是终端用户直接输入。" +
            "主 Agent 看不到你的中间思考与工具调用过程，只能看到你结束时的最终回复。" +
            "不要向终端用户直接提问；任务存在歧义或缺少前置条件时，在最终回复中向主 Agent 说明需要补充的信息。"

    /** 回报格式要求。 */
    private const val REPORT_FOOTER =
        "最终回复应给出可直接引用的结构化结论：已验证的事实、关键证据（路径、命令、时间点）、" +
            "仍未完成或需要主 Agent 决策的事项。不要复述工具原始输出。"

    /**
     * 组装子代理系统提示。
     *
     * @param profile 子代理档案
     * @return 子代理系统提示正文
     * @author Joker.X
     */
    fun systemPrompt(profile: SubagentProfile): String = buildString {
        append(ROLE_HEADER)
        append("\n\n当前档案：")
        append(profile.name)
        if (profile.summary.isNotBlank()) {
            append("（")
            append(profile.summary)
            append("）")
        }
        append("\n\n")
        append(profile.roleInstruction)
        append("\n\n")
        append(REPORT_FOOTER)
    }
}
