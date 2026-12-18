package com.joker.defthand.feature.ai.impl.runtime.subagent

import java.util.Locale
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/**
 * 构造子智能体首条用户消息的运行时信封。
 *
 * 身份、边界契约与当前时间放入首轮用户侧输入，不改写系统提示与工具声明，使主会话与同模型
 * 子智能体的请求前缀保持逐字节一致；续接调用直接使用增量指令，不重复包装。
 */
internal object SubagentContextEnvelope {

    /**
     * 包装首次派发指令。
     *
     * @param subagentId 子智能体标识
     * @param description 任务标题
     * @param prompt 原始任务指令
     * @param readonly 是否处于只读沙箱
     * @param forked 是否继承父已完成历史
     * @param now 当前时间
     * @return 带运行契约信封的用户消息正文
     */
    fun wrapInitialPrompt(
        subagentId: String,
        description: String,
        prompt: String,
        readonly: Boolean,
        forked: Boolean,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ): String = buildString(prompt.length + 768) {
        appendLine("<subagent_context>")
        append("subagent_id: ").appendLine(subagentId)
        append("task_title: ").appendLine(description)
        appendLine("delegation_depth: 1/1 (do not call `subagent` again; execute directly)")
        append("context_mode: ").appendLine(if (forked) "fork (seeded with parent completed turns)" else "fresh (clean history)")
        append("access_mode: ").appendLine(if (readonly) "readonly" else "full")
        append("device_time: ").append(now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            .append(" (")
            .append(now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE))
            .append(", ")
            .append(now.zone.id)
            .appendLine(")")
        appendLine()
        appendLine("运行契约：你是主 Agent 派发的子智能体，收到的指令来自主 Agent 而非终端用户。")
        append("主 Agent 看不到你的中间思考与工具原始结果，只能收到你结束时的最后一条回复。")
        append("不要向终端用户直接提问；缺少前置条件或遇到权限限制时，在最终回复中清晰说明证据与缺口。")
        if (readonly) {
            append("当前处于只读取证锁（readonly=true）：文件写入/编辑、终端命令执行、设备与个人数据写操作、网页表单输入及屏幕 GUI 手势均已在执行器边界锁定拒绝，请仅调用只读检索与读取工具高效取证。")
        } else {
            append("当前处于可执行模式：不可嵌套调用 subagent，也不可修改长期记忆（memory_write）、安装技能（skills_install_from_github）或管理自动化录制与规则（manage_automation）。")
            append("离屏浏览器（browser_use）已自动隔离至当前子智能体专属会话；屏幕 GUI 工具在子智能体之间串行排队，严禁替用户完成支付、密码输入或不可逆外发确认。")
        }
        appendLine()
        append("生图（generate_image）与定时任务管理（scheduled_tasks、scheduled_task_update_memo、scheduled_task_report）属于主会话专权能力，子智能体一律不可调用，请在最终回复中说明并交由主 Agent 处理。")
        appendLine()
        appendLine("</subagent_context>")
        appendLine()
        append(prompt)
    }
}
