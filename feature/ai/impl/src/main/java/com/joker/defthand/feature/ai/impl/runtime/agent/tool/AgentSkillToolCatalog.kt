package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能工具目录。
 *
 * 声明技能列举、正文与资源读取、公开目录列举、GitHub 检查与安装工具的 Schema。参数名、必填项、
 * 取值范围与默认值取自 Eta 同名工具，模型侧调用契约保持一致。
 *
 * 基础读取工具始终发布；[AgentToolCatalogOptions.skillGitHubDiscovery] 控制公开目录列举与 GitHub 检查，
 * [AgentToolCatalogOptions.skillGitHubInstall] 控制从 GitHub 安装。技能引擎已提供多来源装载、GitHub 发现
 * 与安装事务，但工具侧执行器尚未接入这两组能力，因此对应开关默认关闭，避免发布没有执行器的工具。
 *
 * @author Joker.X
 */
internal class AgentSkillToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.SKILL

    /**
     * 列出技能工具条目。
     *
     * @param options 目录开关，按 GitHub 发现与安装开关收窄条目
     * @param capabilities 当前设备能力快照，技能工具不按其收窄
     * @return 技能工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        val tools = mutableListOf(
            agentToolDescriptor(
                name = BuiltinTool.SKILLS_LIST,
                description = DESCRIPTION_SKILLS_LIST,
                properties = linkedMapOf(
                    "query" to AgentToolSchema.text(
                        "可选，按技能 id、名称或说明过滤的关键词。",
                    ),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "最多返回结果数，1 到 200，默认 50。",
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SKILLS_READ,
                description = DESCRIPTION_SKILLS_READ,
                properties = linkedMapOf(
                    "skillId" to AgentToolSchema.text(
                        "技能的 id、名称或 SKILL.md 路径；不确定时先调用 skills_list。",
                    ),
                    "maxChars" to AgentToolSchemaExtensions.integer(
                        "最多返回正文字符数，512 到 64000，默认 16000。",
                    ),
                ),
                required = listOf("skillId"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SKILLS_READ_RESOURCE,
                description = DESCRIPTION_SKILLS_READ_RESOURCE,
                properties = linkedMapOf(
                    "skillId" to AgentToolSchema.text(
                        "已安装技能的 id、名称或 SKILL.md 路径。",
                        maxLength = 500,
                    ),
                    "relativePath" to AgentToolSchema.text(
                        "相对于技能根目录的安全路径，例如 references/guide.md。",
                        maxLength = 1_000,
                    ),
                    "maxChars" to AgentToolSchemaExtensions.integer(
                        "最多返回字符数，默认 16000。",
                        minimum = 512,
                        maximum = 64_000,
                    ),
                ),
                required = listOf("skillId", "relativePath"),
            ),
        )
        if (options.skillGitHubDiscovery) {
            tools += agentToolDescriptor(
                name = BuiltinTool.SKILLS_LIST_CURATED,
                description = DESCRIPTION_SKILLS_LIST_CURATED,
            )
            tools += agentToolDescriptor(
                name = BuiltinTool.SKILLS_INSPECT_GITHUB,
                description = DESCRIPTION_SKILLS_INSPECT_GITHUB,
                properties = linkedMapOf(
                    "repository" to AgentToolSchema.text(
                        "公开的 owner/repository 或 https://github.com/... 的仓库、tree、blob URL。",
                        maxLength = 500,
                    ),
                    "ref" to AgentToolSchema.text(
                        "可选的分支、标签或提交；省略时使用仓库默认分支。",
                        maxLength = 200,
                    ),
                    "path" to AgentToolSchema.text(
                        "可选的仓库相对目录，用于收窄发现范围。",
                        maxLength = 1_000,
                    ),
                ),
                required = listOf("repository"),
            )
        }
        if (options.skillGitHubInstall) {
            tools += agentToolDescriptor(
                name = BuiltinTool.SKILLS_INSTALL_FROM_GITHUB,
                description = DESCRIPTION_SKILLS_INSTALL_FROM_GITHUB,
                properties = linkedMapOf(
                    "repository" to AgentToolSchema.text(
                        "公开的 owner/repository 或 https://github.com/... 的仓库、tree、blob URL。",
                        maxLength = 500,
                    ),
                    "ref" to AgentToolSchema.text(
                        "可选的分支、标签或提交；省略时使用仓库默认分支。",
                        maxLength = 200,
                    ),
                    "paths" to AgentToolSchemaExtensions.stringArray(
                        "由检查结果返回的一个或多个精确仓库相对技能根目录。",
                        itemMaxLength = 1_000,
                        minItems = 1,
                        maxItems = 20,
                    ),
                    "replaceExisting" to AgentToolSchemaExtensions.boolean(
                        "仅在精确重放一个可替换的 SKILL_CONFLICT 时设为 true；paths 必须只含一项，" +
                            "ref 必须使用冲突结果中的 commitSha。",
                    ),
                    "expectedReplacementId" to AgentToolSchema.text(
                        "replaceExisting 为 true 时必填，复制单条先前的 SKILL_CONFLICT 结果中的精确 id，不要推断。",
                        maxLength = 500,
                    ),
                ),
                required = listOf("repository", "paths"),
            )
        }
        return tools
    }

    /** 技能工具面向模型的用途说明。 */
    private companion object {

        /** 列举技能。 */
        const val DESCRIPTION_SKILLS_LIST =
            "列出已安装技能及其 id、名称、说明与能力。用户询问有哪些技能或某类技能是否安装时调用。"

        /** 读取技能正文。 */
        const val DESCRIPTION_SKILLS_READ =
            "按 id、名称或路径读取已安装技能的完整 SKILL.md 正文。" +
                "当判断某个技能可能相关但本轮未注入其完整正文时调用。"

        /** 读取技能资源。 */
        const val DESCRIPTION_SKILLS_READ_RESOURCE =
            "读取已启用技能内有界的 UTF-8 文本资源，例如 references/guide.md。路径必须相对于该技能根目录；" +
                "本工具不执行脚本，也不读取技能目录之外的内容。"

        /** 列举公开目录。 */
        const val DESCRIPTION_SKILLS_LIST_CURATED =
            "列出公开 openai/skills 精选目录中可安装的技能。此操作为只读；" +
                "后续安装使用返回的 commitSha 作为 ref，保证检查过的内容不会变化。"

        /** 检查 GitHub 仓库。 */
        const val DESCRIPTION_SKILLS_INSPECT_GITHUB =
            "检查公开 GitHub 仓库并列出所有包含 SKILL.md 的目录。此操作不会安装任何内容；" +
                "后续安装使用返回的 commitSha 作为 ref；多个候选项匹配时要求用户选择精确路径。"

        /** 从 GitHub 安装。 */
        const val DESCRIPTION_SKILLS_INSTALL_FROM_GITHUB =
            "从公开 GitHub 仓库安装选定的技能目录。路径必须来自 skills_inspect_github。" +
                "单个可替换的用户技能冲突时，使用完全相同的 repository、commitSha、path 与 id 并以 replaceExisting=true 重试；" +
                "内置技能永远不能被覆盖。安装不会执行随附脚本，已安装技能在下一轮可用。"
    }
}
