package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillDiscoveryResult
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubDiscovery
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillInstallResult
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPackageInstaller
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.component.message

/**
 * GitHub 仓库技能安装参数。
 *
 * @param repository 公开的 owner/repository 或 https://github.com/... 的仓库、tree、blob URL
 * @param ref 可选的分支、标签或提交
 * @param paths 由检查工具返回的一个或多个精确仓库相对技能根目录
 * @param replaceExisting 仅在精确重放一个可替换的冲突结果时设为 true
 * @param expectedReplacementId replaceExisting 为 true 时必填，复制先前的冲突结果中的精确 id
 * @author Joker.X
 */
@Serializable
internal data class SkillsInstallFromGithubArguments(
    val repository: String,
    val ref: String? = null,
    val paths: List<String>,
    val replaceExisting: Boolean = false,
    val expectedReplacementId: String? = null,
)

/**
 * 从 GitHub 仓库安装技能工具执行器。
 *
 * 先经 [SkillGitHubDiscovery] 发现候选，再经 [SkillArchiveDownloader] 下载压缩包，
 * 最后通过 [SkillPackageInstaller] 的既有安装事务落位；路径校验与事务回滚复用引擎，
 * 不另起一套。失败时返回安装事务的精确错误码与恢复标记。
 *
 * @param discovery GitHub 技能发现器
 * @param downloader 技能压缩包下载通道
 * @param installer 技能包安装器
 * @param workspace 存放下载压缩包的临时工作区
 * @author Joker.X
 */
internal class SkillsInstallFromGithubToolHandler(
    private val discovery: SkillGitHubDiscovery,
    private val downloader: SkillArchiveDownloader,
    private val installer: SkillPackageInstaller,
    private val workspace: AgentSkillInstallWorkspace,
) : AgentToolHandler<SkillsInstallFromGithubArguments>(
    name = NAME,
    argumentsSerializer = SkillsInstallFromGithubArguments.serializer(),
) {

    /**
     * 安装 GitHub 仓库技能。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SkillsInstallFromGithubArguments): AgentToolOutcome =
        withContext(Dispatchers.IO) {
            // 发现阶段：解析仓库引用
            val discoveryResult = discovery.discover(arguments.repository, arguments.ref, null)
            val ref = when (discoveryResult) {
                is SkillDiscoveryResult.Success -> discoveryResult.ref
                is SkillDiscoveryResult.Failure ->
                    return@withContext AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.WEB_NETWORK_ERROR,
                        message = discoveryResult.error.message,
                    ) {
                        put("reason", discoveryResult.error.code.name)
                    }
            }
            val location = discovery.parseLocation(arguments.repository, ref, null)
                ?: return@withContext AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                    message = "无法解析仓库地址 " + arguments.repository + "。",
                )

            // 下载阶段
            val tempDirectory = workspace.tempDirectory().apply { mkdirs() }
            val archiveFile = File(tempDirectory, location.slug + ".zip")
            try {
                downloader.download(location.owner, location.repository, ref, archiveFile).onFailure {
                    return@withContext AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.WEB_NETWORK_ERROR,
                        message = "下载技能压缩包失败：" + it.message.orEmpty(),
                    )
                }

                // 安装阶段：走既有安装事务
                val result = installer.install(
                    archive = archiveFile,
                    candidatePath = arguments.paths.takeIf { it.size == 1 }?.firstOrNull()?.takeIf { p -> p.isNotBlank() },
                    replaceExisting = arguments.replaceExisting,
                )
                return@withContext when (result) {
                    is SkillInstallResult.Success -> AgentToolOutcome.success {
                        put("installed", buildJsonArray {
                            result.installed.forEach { skill ->
                                add(buildJsonObject {
                                    put("id", skill.id)
                                    put("display", skill.display)
                                    put("description", skill.description)
                                })
                            }
                        })
                        put("ref", ref)
                        put("repository", location.slug)
                    }
                    is SkillInstallResult.Failure -> AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.TOOL_EXECUTION_FAILED,
                        message = result.error.message,
                    ) {
                        put("reason", result.error.code.name)
                        put("recovery_required", result.recoveryRequired)
                        result.skillId?.let { put("skill_id", it) }
                    }
                }
            } finally {
                archiveFile.delete()
            }
        }

    companion object {
        const val NAME = "skills_install_from_github"
    }
}
