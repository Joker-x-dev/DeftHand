package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * skills_read 工具参数。
 *
 * 字段与工具目录 Schema 对应：`skillId` 必填，可给 id、名称、展示名或 SKILL.md 路径；
 * `maxChars` 默认 16000、范围 512 到 64000。
 *
 * @param skillId 技能引用
 * @param maxChars 返回正文字符上限
 * @author Joker.X
 */
@Serializable
internal data class SkillsReadArguments(
    @SerialName("skillId") val skillId: String,
    @SerialName("maxChars") val maxChars: Int = AgentSkillTextPreview.DEFAULT_MAX_CHARS,
)

/**
 * 读取技能正文工具执行器。
 *
 * 先按 id、名称、展示名或 SKILL.md 路径解析技能，再读取说明正文并按字符预算截断。
 * 未安装技能与正文读取失败分别返回独立原因码；技能正文不写入日志。
 *
 * @param source 技能数据来源
 * @author Joker.X
 */
internal class SkillsReadToolHandler(
    private val source: AgentSkillSource,
) : AgentToolHandler<SkillsReadArguments>(
    name = NAME,
    argumentsSerializer = SkillsReadArguments.serializer(),
) {

    /**
     * 执行技能正文读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SkillsReadArguments): AgentToolOutcome {
        val reference = arguments.skillId.trim()
        if (reference.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "skillId 不能为空。",
            )
        }
        if (reference.length > AgentSkillPaths.MAX_SKILL_REFERENCE) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "skillId 最多 " + AgentSkillPaths.MAX_SKILL_REFERENCE + " 个字符。",
            )
        }
        AgentSkillTextPreview.rejectionReason(arguments.maxChars)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        val skill = withContext(Dispatchers.IO) {
            AgentSkillPaths.resolveSkill(source.skills(), reference)
        } ?: return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.SKILL_NOT_FOUND,
            message = "没有找到技能 " + reference + "；先调用 skills_list 确认 id。",
        ) {
            put("skillId", reference)
        }
        val read = withContext(Dispatchers.IO) { source.readSkill(skill.id) }
        return when (read) {
            AgentSkillRead.SkillNotFound -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_NOT_FOUND,
                message = "技能 " + skill.id + " 未安装或已被移除；重新调用 skills_list。",
            ) {
                put("skillId", reference)
            }

            AgentSkillRead.Failed -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_UNAVAILABLE,
                message = "技能 " + skill.id + " 的正文读取失败；确认技能包完整后重试。",
            ) {
                put("skillId", skill.id)
            }

            is AgentSkillRead.Content -> {
                val (content, truncated) = AgentSkillTextPreview.limit(read.text, arguments.maxChars)
                AgentToolOutcome.success {
                    put("skillId", skill.id)
                    put("name", skill.name)
                    put("display", skill.display)
                    put("description", skill.description)
                    put("examples", buildJsonArray { skill.examples.forEach { add(it) } })
                    put("handler", skill.handler)
                    put("path", read.path)
                    put("content", content)
                    put("chars", content.length)
                    put("totalChars", read.text.length)
                    put("truncated", truncated)
                }
            }
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "skills_read"
    }
}
