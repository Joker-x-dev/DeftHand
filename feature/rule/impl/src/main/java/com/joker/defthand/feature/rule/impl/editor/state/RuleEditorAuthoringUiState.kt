package com.joker.defthand.feature.rule.impl.editor.state

/**
 * 规则页「AI 写规则」状态。
 *
 * 交互按对话组织：用户说一句 → AI 回复（可能带候选卡片）→ 用户点卡片应用或继续追问，
 * 因此状态里保留完整消息列表，而不是只有一条"当前候选"。
 *
 * @param running 是否正在等模型回复
 * @param messages 对话消息（按时间顺序）
 * @param input 输入框内容
 * @author Joker.X
 */
data class RuleEditorAuthoringUiState(
    val running: Boolean = false,
    val messages: List<RuleEditorAuthoringMessage> = emptyList(),
    val input: String = "",
    /** 最近一条 AI 消息里的候选：供尚未迁移到对话弹层的页面继续使用 */
    val suggestions: List<RuleEditorAuthoringSuggestion> =
        messages.lastOrNull { message -> message.role == RuleEditorAuthoringRole.Assistant }
            ?.candidates
            .orEmpty(),
    /** 最近一条 AI 消息的文本：同上 */
    val message: String? =
        messages.lastOrNull { message -> message.role == RuleEditorAuthoringRole.Assistant }?.text,
    /** 本轮目标节点的可读描述：同上 */
    val targetText: String? = null,
    /** 本轮手选的目标节点下标（与试匹配节点表同一套遍历顺序）：供手选流程使用 */
    val targetNodeIndex: Int? = null,
)

/**
 * 一条对话消息。
 *
 * @param id 自增标识，用于列表差分
 * @param role 说话方
 * @param text 文本内容
 * @param candidates 该条消息附带的候选选择器（仅 AI 消息）
 * @param streaming 是否仍在逐字输出
 * @author Joker.X
 */
data class RuleEditorAuthoringMessage(
    val id: Long,
    val role: RuleEditorAuthoringRole,
    val text: String,
    val candidates: List<RuleEditorAuthoringSuggestion> = emptyList(),
    val streaming: Boolean = false,
)

/**
 * 对话消息的说话方。
 *
 * @author Joker.X
 */
enum class RuleEditorAuthoringRole {
    /** 用户 */
    User,

    /** AI */
    Assistant,
}

/**
 * 一个候选选择器。
 *
 * @param selector 选择器文本
 * @param matchCount 在目标快照里的命中节点数
 * @author Joker.X
 */
data class RuleEditorAuthoringSuggestion(
    val selector: String,
    val matchCount: Int,
)
