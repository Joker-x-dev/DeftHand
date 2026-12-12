package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * 精选技能列举工具执行器。
 *
 * 当前运行时的技能全部随应用内置并经过人工筛选，本工具按同一排序返回内置精选技能的
 * id、名称、说明、能力标识与目录内资源，安装状态固定为已安装。远端 GitHub 公开目录与在线
 * 安装通道尚未接入，结果显式标记 `remoteCatalog=false`，不伪造 commitSha。
 *
 * @param source 技能数据来源
 * @author Joker.X
 */
internal class SkillsListCuratedToolHandler(
    private val source: AgentSkillSource,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 执行精选技能列举。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val entries = withContext(Dispatchers.IO) {
            source.skills()
                .sortedBy { skill -> skill.id }
                .map { skill ->
                    skill to runCatching { source.resources(skill.id) }.getOrDefault(emptyList())
                }
        }
        return AgentToolOutcome.success {
            put("catalog", CATALOG_BUNDLED)
            put("remoteCatalog", false)
            put("count", entries.size)
            put(
                "skills",
                buildJsonArray {
                    entries.forEach { entry -> add(entry.first.toJson(entry.second)) }
                },
            )
            put("note", NOTE_BUNDLED_CATALOG)
        }
    }

    /** 工具名与目录说明。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "skills_list_curated"

        /** 内置精选目录标识。 */
        const val CATALOG_BUNDLED = "bundled"

        /** 目录来源说明。 */
        const val NOTE_BUNDLED_CATALOG =
            "结果来自应用内置精选技能，均已安装；GitHub 公开目录与在线安装通道未接入，不含远端 commitSha。"
    }
}
