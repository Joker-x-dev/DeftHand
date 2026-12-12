package com.joker.defthand.feature.ai.impl.runtime.skill

import javax.inject.Singleton

/**
 * 技能仓库。
 *
 * 技能有两个来源：随应用打包的内置 assets 与用户安装的应用私有目录，[SkillCatalog] 负责合并与去重，
 * 本类在合并结果上叠加用户的启用开关，并提供运行期与页面所需的查询入口。
 *
 * 启用开关放在读取时叠加而不是装载时过滤，使同一份装载结果既能服务管理页（需要看到已关闭技能），
 * 也能服务模型目录（只需要启用的技能）；关闭状态的技能不进入目录，
 * 避免用户关掉的能力仍被自动执行。
 *
 * @param skillCatalog 多来源技能目录
 * @param settingsState 技能启用状态
 * @author Joker.X
 */
@Singleton
class SkillRegistry internal constructor(
    private val skillCatalog: SkillCatalog,
    private val settingsState: SkillSettingsState,
) {

    /**
     * 全部技能，含已关闭技能。
     *
     * @return 技能列表，按标识排序
     * @author Joker.X
     */
    fun all(): List<Skill> = skillCatalog.skills().map { skill ->
        skill.copy(enabled = settingsState.isEnabled(skill.id))
    }

    /**
     * 已启用技能。
     *
     * @return 已启用技能列表
     * @author Joker.X
     */
    fun enabled(): List<Skill> = all().filter { skill -> skill.enabled }

    /**
     * 技能目录说明。
     *
     * 拼接展示名、说明与示例说法，供模型自行判断该用哪个技能；
     * 是否命中完全由模型决定，代码不做关键词判断。
     *
     * @return 目录文本
     * @author Joker.X
     */
    fun catalog(): String = buildSkillCatalog(enabled())

    /**
     * 内置技能标识集合。
     *
     * @return 内置技能标识
     * @author Joker.X
     */
    internal fun builtinIds(): Set<String> = skillCatalog.builtinIds()

    /**
     * 读取技能说明正文。
     *
     * @param skillId 技能标识
     * @return 正文，技能不存在或读取失败时为 null
     * @author Joker.X
     */
    internal fun readSkillText(skillId: String): String? =
        skillCatalog.sourceOf(skillId)?.readSkillText(skillId)

    /**
     * 列出技能目录内的资源相对路径。
     *
     * @param skillId 技能标识
     * @return 资源相对路径
     * @author Joker.X
     */
    internal fun listResources(skillId: String): List<String> =
        skillCatalog.sourceOf(skillId)?.listResources(skillId).orEmpty()

    /**
     * 读取技能目录内的文本资源。
     *
     * @param skillId 技能标识
     * @param relativePath 原始资源相对路径
     * @return 资源读取结果
     * @author Joker.X
     */
    internal fun readResource(skillId: String, relativePath: String): SkillResourceRead =
        skillCatalog.sourceOf(skillId)?.readResource(skillId, relativePath)
            ?: SkillResourceRead.NotFound

    /** 重新扫描两个来源，安装或卸载后调用。 */
    fun refresh() {
        skillCatalog.refresh()
    }
}
