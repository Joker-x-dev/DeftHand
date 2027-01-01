package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 子智能体工具目录。
 *
 * 只声明同构的 subagent 委派工具，不预设职业角色；readonly 与 fork 两个正交原语控制副作用边界
 * 与上下文继承。分区归入 [AgentToolCategory.SUBAGENT]，[AgentToolCatalogOptions.subagentTools]
 * 关闭时整个分区不参与发布；子智能体自身仍按父运行的同一目录声明请求，由执行器护栏拒绝嵌套调用。
 */
internal class AgentSubagentToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.SUBAGENT

    /**
     * 列出子智能体工具条目。
     *
     * @param options 目录开关，关闭子智能体分组时返回空列表
     * @param capabilities 当前设备能力快照，子智能体工具不按其收窄
     * @return 仅包含 subagent 的工具条目列表
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.subagentTools) return emptyList()
        return listOf(
            AgentToolDescriptor(
                name = BuiltinTool.SUBAGENT.id,
                description = DESCRIPTION_DELEGATE,
                schema = schema(),
            ),
        )
    }

    /**
     * 构造 subagent 工具声明。
     *
     * @return OpenAI function 形态的工具声明
     */
    fun schema() = AgentToolSchema.function(
        name = SubagentToolNames.SUBAGENT,
        description = DESCRIPTION_DELEGATE,
        parameters = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put(
                        "description",
                        buildJsonObject {
                            put("type", "string")
                            put("minLength", 1)
                            put("maxLength", 120)
                            put("description", "展示在时间线上的简短任务标题（3–8 字，使用用户语言）。")
                        },
                    )
                    put(
                        "name",
                        buildJsonObject {
                            put("type", "string")
                            put("maxLength", 32)
                            put(
                                "description",
                                "可选的语义化短名，在当前会话内唯一：1–32 位小写字母、数字或连字符，以小写字母开头（如 \"crash-log\"、\"ui-fixer\"），不能为 \"lead\"；省略时默认 \"agent-1\"、\"agent-2\"。",
                            )
                        },
                    )
                    put(
                        "prompt",
                        buildJsonObject {
                            put("type", "string")
                            put("minLength", 1)
                            put("maxLength", 24_000)
                            put(
                                "description",
                                "交给子智能体的任务指令：fork=false 时写清目标、路径、范围与验收标准；fork=true 或使用 resume 时只写增量指令。",
                            )
                        },
                    )
                    put(
                        "readonly",
                        buildJsonObject {
                            put("type", "boolean")
                            put(
                                "description",
                                "可选（默认 false）。设为 true 启用执行器级只读沙箱，阻止文件写入、终端执行、设备修改与屏幕手势，适合纯调研与取证。",
                            )
                        },
                    )
                    put(
                        "fork",
                        buildJsonObject {
                            put("type", "boolean")
                            put(
                                "description",
                                "可选（默认 false）。设为 true 时继承当前会话截至本轮前已完成的全部轮次并复用缓存；不可与 resume 同时使用。",
                            )
                        },
                    )
                    put(
                        "resume",
                        buildJsonObject {
                            put("type", "string")
                            put("maxLength", 64)
                            put(
                                "description",
                                "可选，传入当前会话先前返回的 subagent_id（如 \"crash-log\" 或 \"agent-1\"）以续接其上下文。",
                            )
                        },
                    )
                },
            )
            put("required", JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("description"), kotlinx.serialization.json.JsonPrimitive("prompt"))))
            put("additionalProperties", false)
        },
    )

    companion object {

        /** 工具用途说明。 */
        const val DESCRIPTION_DELEGATE =
            "派发独立子智能体执行聚焦子任务并返回汇总结果，将冗长的中间工具输出隔离在子上下文之外。" +
                "互不依赖的多个子任务可在同一轮并行调用。readonly=true 启用只读沙箱，适合多源检索与取证；" +
                "fork=true 继承当前会话已完成轮次并复用前缀缓存，fork=false 以干净上下文启动。"
    }
}
