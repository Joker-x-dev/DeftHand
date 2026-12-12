package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * skills_read_resource 工具参数。
 *
 * 字段与工具目录 Schema 对应：`skillId` 最多 500 字，`relativePath` 最多 1000 字，
 * `maxChars` 默认 16000、范围 512 到 64000。
 *
 * @param skillId 技能引用
 * @param relativePath 相对技能根目录的资源路径
 * @param maxChars 返回字符上限
 * @author Joker.X
 */
@Serializable
internal data class SkillsReadResourceArguments(
    @SerialName("skillId") val skillId: String,
    @SerialName("relativePath") val relativePath: String,
    @SerialName("maxChars") val maxChars: Int = AgentSkillTextPreview.DEFAULT_MAX_CHARS,
)

/**
 * 读取技能资源工具执行器。
 *
 * 资源路径先做词法收敛，拒绝绝对路径、反斜杠、空段、当前目录段、上级目录段与 URI scheme，
 * 收敛失败直接返回越界原因码，不进入资源读取。技能不存在、资源不存在、二进制内容、
 * 超过读取上限与读取失败分别返回独立原因码；资源内容不写入日志。
 *
 * @param source 技能数据来源
 * @author Joker.X
 */
internal class SkillsReadResourceToolHandler(
    private val source: AgentSkillSource,
) : AgentToolHandler<SkillsReadResourceArguments>(
    name = NAME,
    argumentsSerializer = SkillsReadResourceArguments.serializer(),
) {

    /**
     * 执行技能资源读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SkillsReadResourceArguments): AgentToolOutcome {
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
        if (arguments.relativePath.length > AgentSkillPaths.MAX_RELATIVE_PATH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "relativePath 最多 " + AgentSkillPaths.MAX_RELATIVE_PATH + " 个字符。",
            )
        }
        AgentSkillTextPreview.rejectionReason(arguments.maxChars)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        val normalized = AgentSkillPaths.normalizeRelative(arguments.relativePath)
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_OUTSIDE_ROOT,
                message = "relativePath 不是技能目录内的相对路径；禁止绝对路径、上级目录段与 URI scheme。",
            ) {
                put("relativePath", arguments.relativePath)
            }
        val skill = withContext(Dispatchers.IO) {
            AgentSkillPaths.resolveSkill(source.skills(), reference)
        } ?: return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.SKILL_NOT_FOUND,
            message = "没有找到技能 " + reference + "；先调用 skills_list 确认 id。",
        ) {
            put("skillId", reference)
        }
        val read = withContext(Dispatchers.IO) { source.readResource(skill.id, normalized) }
        return when (read) {
            is AgentSkillResourceRead.Content -> {
                val (content, truncated) = AgentSkillTextPreview.limit(read.text, arguments.maxChars)
                AgentToolOutcome.success {
                    put("skillId", skill.id)
                    put("relativePath", read.relativePath)
                    put(
                        "path",
                        AgentSkillPaths.SKILL_ROOT + "/" + skill.id + "/" + read.relativePath,
                    )
                    put("content", content)
                    put("chars", content.length)
                    put("totalChars", read.text.length)
                    put("truncated", truncated)
                }
            }

            AgentSkillResourceRead.SkillNotFound -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_NOT_FOUND,
                message = "技能 " + reference + " 未安装或已被移除；重新调用 skills_list。",
            ) {
                put("skillId", reference)
            }

            AgentSkillResourceRead.PathOutsideRoot -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_OUTSIDE_ROOT,
                message = "资源路径越出技能目录，读取被拒绝。",
            ) {
                put("skillId", skill.id)
                put("relativePath", normalized)
            }

            AgentSkillResourceRead.ResourceNotFound -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_NOT_FOUND,
                message = "技能 " + skill.id + " 中不存在资源 " + normalized + "；用 skills_list 查看资源列表。",
            ) {
                put("skillId", skill.id)
                put("relativePath", normalized)
            }

            AgentSkillResourceRead.Binary -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_BINARY,
                message = "资源 " + normalized + " 不是 UTF-8 文本；本工具不读取二进制内容。",
            ) {
                put("skillId", skill.id)
                put("relativePath", normalized)
            }

            AgentSkillResourceRead.TooLarge -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_TOO_LARGE,
                message = "资源 " + normalized + " 超过单次读取上限；改用更小的资源文件。",
            ) {
                put("skillId", skill.id)
                put("relativePath", normalized)
            }

            AgentSkillResourceRead.Failed -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.SKILL_RESOURCE_UNAVAILABLE,
                message = "资源 " + normalized + " 读取失败；确认技能包完整后重试。",
            ) {
                put("skillId", skill.id)
                put("relativePath", normalized)
            }
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "skills_read_resource"
    }
}
