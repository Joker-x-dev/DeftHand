package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.Skill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * skills_list 工具参数。
 *
 * 字段与工具目录 Schema 对应：`query` 可选，按技能 id、名称与说明过滤；
 * `limit` 默认 50、范围 1 到 200。
 *
 * @param query 过滤关键词
 * @param limit 最多返回数量
 * @author Joker.X
 */
@Serializable
internal data class SkillsListArguments(
    @SerialName("query") val query: String? = null,
    @SerialName("limit") val limit: Int = SkillsListToolHandler.DEFAULT_LIMIT,
)

/**
 * 技能列举工具执行器。
 *
 * 复用技能仓库的已装载技能，按关键词过滤后返回 id、名称、说明、能力标识与目录内资源；
 * 结果只描述已安装技能，不读取正文。技能内容不写入日志。
 *
 * @param source 技能数据来源
 * @author Joker.X
 */
internal class SkillsListToolHandler(
    private val source: AgentSkillSource,
) : AgentToolHandler<SkillsListArguments>(
    name = NAME,
    argumentsSerializer = SkillsListArguments.serializer(),
) {

    /**
     * 执行技能列举。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SkillsListArguments): AgentToolOutcome {
        if (arguments.limit !in 1..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 1 到 " + MAX_LIMIT + " 之间。",
            )
        }
        val query = arguments.query?.trim()?.takeIf { value -> value.isNotEmpty() }
        if (query != null && query.length > MAX_QUERY_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "query 最多 " + MAX_QUERY_LENGTH + " 个字符。",
            )
        }
        val page = withContext(Dispatchers.IO) {
            val filtered = source.skills()
                .filter { skill -> query == null || skill.matches(query) }
                .sortedBy { skill -> skill.id }
            val entries = filtered.take(arguments.limit).map { skill ->
                skill to runCatching { source.resources(skill.id) }.getOrDefault(emptyList())
            }
            entries to filtered.size
        }
        return AgentToolOutcome.success {
            put("query", query)
            put("count", page.first.size)
            put("total", page.second)
            put(
                "skills",
                buildJsonArray {
                    page.first.forEach { entry -> add(entry.first.toJson(entry.second)) }
                },
            )
        }
    }

    /**
     * 判断技能是否命中关键词。
     *
     * @param query 小写关键词
     * @return 命中时为 true
     * @author Joker.X
     */
    private fun Skill.matches(query: String): Boolean =
        id.contains(query, ignoreCase = true) ||
            name.contains(query, ignoreCase = true) ||
            display.contains(query, ignoreCase = true) ||
            description.contains(query, ignoreCase = true)

    /** 工具名与列举约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "skills_list"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 50

        /** 返回数量上限。 */
        const val MAX_LIMIT = 200

        /** 关键词长度上限。 */
        const val MAX_QUERY_LENGTH = 200
    }
}

/**
 * 把技能元信息转换为模型可读 JSON。
 *
 * @param resources 技能目录内的资源相对路径
 * @return 技能元信息
 * @author Joker.X
 */
internal fun Skill.toJson(resources: List<String>) = buildJsonObject {
    put("id", id)
    put("name", name)
    put("display", display)
    put("description", description)
    put("examples", buildJsonArray { examples.forEach { example -> add(example) } })
    put("handler", handler)
    put("resources", buildJsonArray { resources.forEach { resource -> add(resource) } })
    put("resourceCount", resources.size)
}
