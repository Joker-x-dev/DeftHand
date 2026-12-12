package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.SkillDiscoveryCandidate
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillDiscoveryResult
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubDiscovery
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * GitHub 仓库技能检查参数。
 *
 * @param repository 公开的 owner/repository 或 https://github.com/... 的仓库、tree、blob URL
 * @param ref 可选的分支、标签或提交
 * @param path 可选的仓库相对目录
 * @author Joker.X
 */
@Serializable
internal data class SkillsInspectGithubArguments(
    val repository: String,
    val ref: String? = null,
    val path: String? = null,
)

/**
 * GitHub 仓库技能检查工具执行器。
 *
 * 调用 [SkillGitHubDiscovery] 读取仓库目录树并列出可安装技能；
 * 发现阶段只读目录树，不下载技能内容，也不写入任何文件。
 *
 * @param discovery GitHub 技能发现器
 * @author Joker.X
 */
internal class SkillsInspectGithubToolHandler(
    private val discovery: SkillGitHubDiscovery,
) : AgentToolHandler<SkillsInspectGithubArguments>(
    name = NAME,
    argumentsSerializer = SkillsInspectGithubArguments.serializer(),
) {

    /**
     * 检查 GitHub 仓库中的技能。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SkillsInspectGithubArguments): AgentToolOutcome {
        return when (val result = discovery.discover(arguments.repository, arguments.ref, arguments.path)) {
            is SkillDiscoveryResult.Success -> AgentToolOutcome.success {
                put("repository", result.repository)
                put("ref", result.ref)
                put("count", result.candidates.size)
                put(
                    "candidates",
                    buildJsonArray {
                        result.candidates.forEach { candidate ->
                            add(candidate.toJson())
                        }
                    },
                )
                put("note", "安装使用 ref=" + result.ref + " 与上表中的路径；commitSha 保证内容不变。")
            }

            is SkillDiscoveryResult.Failure -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.WEB_NETWORK_ERROR,
                message = result.error.message,
            ) {
                put("reason", result.error.code.name)
            }
        }
    }

    /**
     * 构造候选项 JSON。
     *
     * @return JSON 对象
     * @author Joker.X
     */
    private fun SkillDiscoveryCandidate.toJson() = buildJsonObject {
        put("id", id)
        put("path", relativePath)
    }

    companion object {
        const val NAME = "skills_inspect_github"
    }
}
