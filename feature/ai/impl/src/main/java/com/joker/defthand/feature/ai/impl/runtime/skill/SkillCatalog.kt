package com.joker.defthand.feature.ai.impl.runtime.skill

/**
 * 多来源技能目录。
 *
 * 把多个 [SkillContentSource] 合并成一份按标识去重的技能清单。来源顺序即优先级：
 * 排在前面的来源先装入，后续来源出现同标识技能时被丢弃，因此内置技能永远不会被同名安装技能遮蔽。
 * 去重只发生在装载阶段，安装阶段会直接拒绝与内置技能重名的安装请求，避免用户看到「装了但没生效」。
 *
 * 目录本身不判断启用状态：启用开关属于用户设置，由注册表在读取时叠加，这样同一份装载结果
 * 可以服务管理页与运行期两种视角。装载结果缓存到下一次 [refresh]。
 *
 * @param sources 技能来源，按优先级排列
 * @author Joker.X
 */
internal class SkillCatalog(
    private val sources: List<SkillContentSource>,
) {

    /** 已合并技能，null 表示需要重新装载。 */
    @Volatile
    private var snapshot: List<Skill>? = null

    /** 技能标识到来源的映射，与 [snapshot] 同步重建。 */
    @Volatile
    private var originIndex: Map<String, SkillContentSource> = emptyMap()

    /**
     * 全部技能。
     *
     * @return 合并后的技能清单，按标识排序
     * @author Joker.X
     */
    fun skills(): List<Skill> {
        snapshot?.let { skills -> return skills }
        val merged = LinkedHashMap<String, Skill>()
        val index = LinkedHashMap<String, SkillContentSource>()
        sources.forEach { source ->
            source.loadSkills().forEach { skill ->
                if (merged.containsKey(skill.id)) return@forEach
                merged[skill.id] = skill
                index[skill.id] = source
            }
        }
        val sorted = merged.values.sortedBy { skill -> skill.id }
        snapshot = sorted
        originIndex = index
        return sorted
    }

    /**
     * 查找技能所属来源。
     *
     * @param skillId 技能标识
     * @return 技能来源，技能不存在时为 null
     * @author Joker.X
     */
    fun sourceOf(skillId: String): SkillContentSource? {
        skills()
        return originIndex[skillId]
    }

    /**
     * 内置技能标识集合。
     *
     * 安装流程用它拒绝覆盖内置技能；这里直接遍历来源而不使用合并结果，
     * 避免同名安装技能让内置标识漏判。
     *
     * @return 内置技能标识
     * @author Joker.X
     */
    fun builtinIds(): Set<String> = sources
        .filter { source -> source.origin == SkillOrigin.BUILTIN }
        .flatMap { source -> source.loadSkills().map { skill -> skill.id } }
        .toSet()

    /** 清空缓存并让各来源重新读取载体。 */
    fun refresh() {
        sources.forEach { source -> source.invalidate() }
        snapshot = null
        originIndex = emptyMap()
    }
}
