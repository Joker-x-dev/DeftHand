package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

/**
 * 系统提示扩展段落集合。
 *
 * 每个字段对应一个固定注入位，未提供实现时该位置不产生任何系统消息。三个位置彼此独立，
 * 供技能、记忆与角色扮演能力分别接入，提示词组装不感知具体实现。
 *
 * 段落顺序固定为角色扮演、记忆、技能：角色设定在最前，技能索引最后，避免索引置于角色语气约束之前。
 *
 * @param roleplay 角色扮演上下文段落
 * @param memory 记忆上下文段落
 * @param skill 技能上下文段落
 * @author Joker.X
 */
internal data class AgentPromptExtensions(
    val roleplay: AgentPromptSection? = null,
    val memory: AgentPromptSection? = null,
    val skill: AgentPromptSection? = null,
) {

    companion object {

        /** 不注入任何扩展段落的空集合。 */
        val EMPTY: AgentPromptExtensions = AgentPromptExtensions()
    }
}
