package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.MemorySection
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 记忆工具目录。
 *
 * 声明持久记忆的有界读取与原子局部更新工具。参数名、必填项、取值范围与默认值取自 Eta 同名工具，
 * 模型侧调用契约保持一致。
 *
 * 分组开关 [AgentToolCatalogOptions.memoryTools] 关闭时整个分区不参与发布；
 * [AgentToolCatalogOptions.memoryWritable] 关闭时只保留读取工具。执行侧由记忆仓库校验版本和作用域。
 *
 * @author Joker.X
 */
internal class AgentMemoryToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.MEMORY

    /**
     * 列出记忆工具条目。
     *
     * @param options 目录开关，关闭记忆分组或只读时收窄条目
     * @param capabilities 当前设备能力快照，记忆工具不按其收窄
     * @return 记忆工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.memoryTools) return emptyList()
        val section = AgentToolSchema.enumString(
            "可选分区，追加时仅传正文，分区不支持 clear。" + MemorySection.entries.joinToString { it.id + "=" + it.heading.removePrefix("# ") },
            *MemorySection.entries.map { it.id }.toTypedArray(),
        )
        val tools = mutableListOf(
            agentToolDescriptor(
                name = BuiltinTool.MEMORY_GET,
                description = DESCRIPTION_MEMORY_GET,
                properties = linkedMapOf(
                    "section" to section,
                    "query" to AgentToolSchema.text(
                        "可选，在完整记忆文件中进行不区分大小写的文本检索。",
                        maxLength = 500,
                    ),
                    "start_line" to AgentToolSchemaExtensions.integer(
                        "原文起始行号，默认 1。检索或分页续读时传上一页 end_line 加 1。",
                        minimum = 1,
                    ),
                    "max_chars" to AgentToolSchemaExtensions.integer(
                        "最多返回字符数，默认 12000，最大 32000。",
                        minimum = MIN_READ_CHARS,
                        maximum = MAX_READ_CHARS,
                    ),
                ),
            ),
        )
        if (!options.scheduledTaskSelfRun) {
            tools += AgentMindToolCatalog.descriptors(options.memoryWritable)
        }
        if (!options.memoryWritable) return tools
        tools += agentToolDescriptor(
            name = BuiltinTool.MEMORY_WRITE,
            description = DESCRIPTION_MEMORY_WRITE,
            properties = linkedMapOf(
                "section" to section,
                "mode" to AgentToolSchema.enumString(
                    "写入方式：replace_range 替换闭区间行，append 追加独立段落，clear 清空全部记忆。",
                    "replace_range",
                    "append",
                    "clear",
                ),
                "revision" to AgentToolSchemaExtensions.text(
                    "最近一次 memory_write 或 memory_get 结果中的精确 SHA-256 版本，或会话记忆快照的版本。",
                    maxLength = REVISION_LENGTH,
                    minLength = REVISION_LENGTH,
                ),
                "start_line" to AgentToolSchemaExtensions.integer(
                    "replace_range 必填，闭区间 1 起始首行。",
                    minimum = 1,
                ),
                "end_line" to AgentToolSchemaExtensions.integer(
                    "replace_range 必填，闭区间 1 起始末行。",
                    minimum = 1,
                ),
                "content" to AgentToolSchemaExtensions.text(
                    "替换或追加的 Markdown，最多 3500 字符；空内容表示删除 replace_range 指定的行。",
                    maxLength = MAX_WRITE_CONTENT_CHARS,
                ),
            ),
            required = listOf("mode", "revision"),
        )
        return tools
    }

    /** 记忆工具面向模型的用途说明与容量约束。 */
    private companion object {

        /** 读取字符数下限。 */
        const val MIN_READ_CHARS = 1

        /** 读取字符数上限。 */
        const val MAX_READ_CHARS = 32_000

        /** 单次写入内容字符上限。 */
        const val MAX_WRITE_CONTENT_CHARS = 3_500

        /** 版本摘要长度，SHA-256 十六进制文本固定为 64 个字符。 */
        const val REVISION_LENGTH = 64

        /** 读取记忆。 */
        const val DESCRIPTION_MEMORY_GET =
            "读取 MEMORY.md 中的持久跨会话记忆。核心记忆与标题索引在运行开始时已提供，" +
                "仅在需要查看细节、回答记住了什么或在冲突后刷新时调用。使用 query 按需检索，不要整文件读取。"

        /** 写入记忆。 */
        const val DESCRIPTION_MEMORY_WRITE =
            "原子更新持久记忆 MEMORY.md。只保存跨会话稳定事实、偏好、关系与持续项目上下文；" +
                "禁止保存密钥、凭据、验证码或临时请求。保持“# 核心记忆”简洁，纠正过期事实，" +
                "优先替换既有段落而不是盲目追加重复内容。revision 使用最近一次 memory_write 或 memory_get 结果中的版本，" +
                "两者都未执行时使用会话记忆快照的版本。"
    }
}
