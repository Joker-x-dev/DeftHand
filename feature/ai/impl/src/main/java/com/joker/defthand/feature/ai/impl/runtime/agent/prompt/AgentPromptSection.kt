package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig

/**
 * 提示词扩展段落上下文。
 *
 * 承载扩展段落生成时可见的当轮事实，使技能、记忆与角色扮演段落按实际模型配置、设备能力与工具目录
 * 生成内容，而不是依赖全局状态。扩展实现只读取本快照，不修改其中的数据。
 *
 * @param config 本次运行的模型配置
 * @param capabilities 本次运行的设备能力快照
 * @param tools 本轮发布给模型的工具条目
 * @author Joker.X
 */
internal data class AgentPromptExtensionContext(
    val config: ModelConfig,
    val capabilities: AgentToolCapabilities,
    val tools: List<AgentToolDescriptor>,
)

/**
 * 提示词扩展段落提供者。
 *
 * 系统提示中的可变扩展段落统一通过本契约注入：技能上下文、记忆上下文与角色扮演上下文各自提供
 * 一个实现，返回 null 或空白表示本轮不注入该段落。段落顺序由 [AgentPromptBuilder] 固定，
 * 提供者不控制插入位置。
 *
 * @author Joker.X
 */
internal fun interface AgentPromptSection {

    /**
     * 生成扩展段落正文。
     *
     * @param context 当轮提示词上下文
     * @return 段落正文，本轮不注入时为 null
     * @author Joker.X
     */
    fun section(context: AgentPromptExtensionContext): String?
}
