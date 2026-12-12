package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.Skill
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPathGuard
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillResourceRead
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 基于技能仓库的工具数据来源。
 *
 * 技能列表、正文与资源全部经由 [SkillRegistry] 读取，因此内置技能与用户安装技能对模型完全一致：
 * 工具只关心技能标识，不关心内容来自 assets 还是应用私有目录。已关闭的技能不进入列表，
 * 也不会通过正文或资源读取被间接使用。
 *
 * 资源路径在执行器与仓库两处分别收敛，越界路径不会到达文件系统。
 *
 * @param registry 技能仓库
 * @author Joker.X
 */
internal class RegistryAgentSkillSource(
    private val registry: SkillRegistry,
) : AgentSkillSource {

    /** 已启用技能。 */
    override fun skills(): List<Skill> = registry.enabled()

    /**
     * 列出技能目录内的资源相对路径。
     *
     * @param skillId 技能目录名
     * @return 资源相对路径列表
     * @author Joker.X
     */
    override fun resources(skillId: String): List<String> = registry.listResources(skillId)

    /**
     * 读取技能说明正文。
     *
     * 正文按来源读取；文件缺失时退回技能已解析的说明，保证元数据完整时至少能返回摘要。
     *
     * @param skillId 技能目录名
     * @return 正文读取结果
     * @author Joker.X
     */
    override fun readSkill(skillId: String): AgentSkillRead {
        val skill = registry.enabled().firstOrNull { candidate -> candidate.id == skillId }
            ?: return AgentSkillRead.SkillNotFound
        val path = SkillPathGuard.SKILL_ROOT + "/" + skillId + "/" + SkillPathGuard.SKILL_FILE
        val text = registry.readSkillText(skillId) ?: return AgentSkillRead.Content(
            path = path,
            text = skill.instructions(),
        )
        return AgentSkillRead.Content(path = path, text = text)
    }

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能目录名
     * @param relativePath 未收敛的资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    override fun readResource(skillId: String, relativePath: String): AgentSkillResourceRead {
        if (registry.enabled().none { skill -> skill.id == skillId }) {
            return AgentSkillResourceRead.SkillNotFound
        }
        return when (val read = registry.readResource(skillId, relativePath)) {
            is SkillResourceRead.Content ->
                AgentSkillResourceRead.Content(read.relativePath, read.text)

            SkillResourceRead.NotFound -> AgentSkillResourceRead.ResourceNotFound
            SkillResourceRead.PathOutsideRoot -> AgentSkillResourceRead.PathOutsideRoot
            SkillResourceRead.Binary -> AgentSkillResourceRead.Binary
            SkillResourceRead.TooLarge -> AgentSkillResourceRead.TooLarge
            SkillResourceRead.Failed -> AgentSkillResourceRead.Failed
        }
    }
}
