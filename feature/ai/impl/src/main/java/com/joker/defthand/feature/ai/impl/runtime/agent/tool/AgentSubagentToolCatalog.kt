package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 子代理工具目录。
 *
 * 声明派发子代理（subagent_run）与档案管理（subagent_profile）两个工具。工具说明直接列出当前
 * 可用档案，使模型不需要额外往返就能判断是否该派发、派发给谁；档案清单由档案目录在每次组装时渲染，
 * 因此设置页的启停与新增立即反映在说明中。
 *
 * 分区归入 [AgentToolCategory.SUBAGENT]：子代理是独立的 Agent 派发能力，与技能、记忆等分组分开呈现，
 *
 * [AgentToolCatalogOptions.subagentTools] 关闭时整个分区不参与发布：端侧模型与子代理自身都不发布
 * 这两个工具，后者是嵌套深度上限 1 层的第一道保证。
 *
 * @param profileSummary 可用档案清单渲染入口，为空时说明只给出档案查询指引
 * @author Joker.X
 */
internal class AgentSubagentToolCatalog(
    private val profileSummary: () -> String = { "" },
) : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.SUBAGENT

    /**
     * 列出子代理工具条目。
     *
     * @param options 目录开关，关闭子代理分组时返回空列表
     * @param capabilities 当前设备能力快照，子代理工具不按其收窄
     * @return 子代理工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.subagentTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = SubagentToolNames.RUN,
                description = runDescription(),
                properties = linkedMapOf(
                    "profile" to AgentToolSchema.text(
                        "子代理档案名，例如 explore、coder、plan 或用户自定义档案；省略时使用默认档案。",
                        maxLength = 48,
                    ),
                    "prompt" to AgentToolSchemaExtensions.text(
                        "完整任务说明：目标、已知路径与约束、期望的回报形式。子代理看不到当前对话历史。",
                        maxLength = 16_000,
                        minLength = 1,
                    ),
                    "description" to AgentToolSchema.text(
                        "3-5 个词的任务标签，用于进度展示。",
                        maxLength = 120,
                    ),
                ),
                required = listOf("prompt"),
            ),
            agentToolDescriptor(
                name = SubagentToolNames.PROFILE,
                description = DESCRIPTION_PROFILE,
                properties = linkedMapOf(
                    "action" to AgentToolSchema.enumString(
                        "操作：list 列举档案，get 查看单个档案，save 新增或更新自定义档案，delete 删除自定义档案。",
                        "list",
                        "get",
                        "save",
                        "delete",
                    ),
                    "name" to AgentToolSchema.text(
                        "档案名，kebab-case，例如 log-auditor；get、save、delete 必填。",
                        maxLength = 48,
                    ),
                    "summary" to AgentToolSchema.text(
                        "save 必填：一句话摘要。",
                        maxLength = 120,
                    ),
                    "whenToUse" to AgentToolSchema.text(
                        "save 可选：何时该把任务派发给该档案。",
                        maxLength = 500,
                    ),
                    "roleInstruction" to AgentToolSchema.text(
                        "save 必填：子代理系统提示正文，说明职责、边界与回报格式。",
                        maxLength = 8_000,
                    ),
                    "tools" to AgentToolSchemaExtensions.stringArray(
                        "save 可选：显式工具集；省略表示默认只读集合，传 \"" + "*" + "\" 表示放开全部非交互工具。",
                        itemMaxLength = 80,
                        minItems = 0,
                        maxItems = 64,
                    ),
                    "disabledTools" to AgentToolSchemaExtensions.stringArray(
                        "save 可选：显式禁用工具集，优先于允许集合生效。",
                        itemMaxLength = 80,
                        minItems = 0,
                        maxItems = 64,
                    ),
                    "allowFileWriteAndTerminal" to AgentToolSchemaExtensions.boolean(
                        "save 可选：是否允许子代理写入文件与运行命令，默认 false。",
                        default = false,
                    ),
                ),
                required = listOf("action"),
            ),
        )
    }

    /**
     * 渲染派发工具的说明。
     *
     * @return 面向模型的用途说明，包含可用档案清单
     * @author Joker.X
     */
    private fun runDescription(): String {
        val profiles = profileSummary().trim()
        return buildString {
            append(DESCRIPTION_RUN)
            if (profiles.isNotEmpty()) {
                append("\n\n可派发的档案：\n")
                append(profiles)
            }
        }
    }

    /** 子代理工具面向模型的用途说明。 */
    private companion object {

        /** 派发子代理。 */
        const val DESCRIPTION_RUN =
            "把一段可以独立完成、过程冗长的子任务派发给子代理：它在独立上下文与受限工具集中执行，" +
                "只把最终结论回传给你，中间过程不占用你的上下文。适合检索多份材料、批量核对、独立排查与并行推进。" +
                "多个互不依赖的子任务可在同一轮发起多个调用，运行期会并发执行。"

        /** 管理档案。 */
        const val DESCRIPTION_PROFILE =
            "列出、查看、新增、删除子代理档案。只有在用户明确要求保存可复用的子代理模板时才调用 save 或 delete；" +
                "一次性任务直接在 subagent_run 中指定档案名即可。"
    }
}
