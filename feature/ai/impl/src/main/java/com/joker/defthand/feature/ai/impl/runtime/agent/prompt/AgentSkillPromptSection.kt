package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry

/**
 * 技能上下文段落。
 *
 * 从 [SkillRegistry] 读取已启用技能的目录说明，拼入系统提示，使模型知道应用具备哪些技能。
 * 目录为空时返回 null，不参与组装。
 *
 * @param skillRegistry 技能仓库
 * @author Joker.X
 */
internal class AgentSkillPromptSection(
    private val skillRegistry: SkillRegistry,
) : AgentPromptSection {

    /**
     * 生成技能上下文段落正文。
     *
     * 调用 [SkillRegistry.catalog] 获取目录文本，为空时返回 null。
     *
     * @param context 当轮提示词上下文（未使用，保留接口一致性）
     * @return 段落正文，无已启用技能时返回 null
     * @author Joker.X
     */
    override fun section(context: AgentPromptExtensionContext): String? {
        val catalog = skillRegistry.catalog()
        return if (catalog.isEmpty()) null else catalog
    }
}
