package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemorySnapshot

/** 空字符串的 SHA-256，用于禁用态。 */
internal const val EMPTY_SHA256 =
    "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

/**
 * 记忆上下文快照。
 *
 * 由 [AgentMemoryContextBuilder] 从 [AgentMemorySnapshot] 构建，承载注入系统提示所需的完整信息：
 * 是否启用、版本摘要、字符体积、核心正文（截断标记）、标题索引与预算字符数。
 *
 * 调用方用 [revision] 感知外部变更：记忆被其他会话或记忆页写入后 revision 不同，
 * 应丢弃旧缓存并重新构建。
 *
 * @param enabled 记忆是否有内容
 * @param revision SHA-256 版本摘要
 * @param byteSize UTF-8 字节数
 * @param coreContent 核心正文，按 [coreBudgetChars] 截断时为部分
 * @param coreTruncated 核心正文是否被截断
 * @param headingIndex 全文标题行索引，不超过 [MAX_HEADING_INDEX_CHARS] 字符
 * @param coreBudgetChars 核心正文字符预算
 * @author Joker.X
 */
internal data class AgentMemoryContext(
    val enabled: Boolean,
    val revision: String,
    val byteSize: Int,
    val coreContent: String,
    val coreTruncated: Boolean,
    val headingIndex: String,
    val coreBudgetChars: Int,
) {

    companion object {

        /** 无记忆时的禁用态上下文。 */
        val DISABLED = AgentMemoryContext(
            enabled = false,
            revision = EMPTY_SHA256,
            byteSize = 0,
            coreContent = "",
            coreTruncated = false,
            headingIndex = "",
            coreBudgetChars = 0,
        )
    }
}

/**
 * 记忆上下文构建器。
 *
 * 从记忆快照提取核心正文（`# 核心记忆` 段）与全文标题行，按上下文窗口按比例分配预算。
 * 核心正文超出预算时截断并标记；标题索引单独限制体积，避免冗余占用注入空间。
 *
 * 窗口未知时使用保守基准按比例折算，不参与压缩判定。
 *
 * @author Joker.X
 */
internal object AgentMemoryContextBuilder {

    /**
     * 从未写入状态构建禁用态上下文。
     *
     * @param contextWindow 当前模型的上下文窗口（Token），未知时传 null
     * @return 禁用态上下文
     * @author Joker.X
     */
    fun empty(contextWindow: Int?): AgentMemoryContext {
        // 无记忆时直接返回禁用态，避免把空内容当成有效记忆缓存到 pins 中
        return AgentMemoryContext.DISABLED
    }

    /**
     * 从记忆快照构建上下文。
     *
     * 提取 `# 核心记忆` 段作为核心正文；提取所有 `# ` 开头的标题行作为索引。
     *
     * @param snapshot 记忆快照
     * @param contextWindow 当前模型的上下文窗口（Token），未知时传 null
     * @return 构建后的上下文
     * @author Joker.X
     */
    fun build(snapshot: AgentMemorySnapshot, contextWindow: Int?): AgentMemoryContext {
        val coreBudget = coreBudgetChars(contextWindow)
        val core = extractCore(snapshot.content)
        val headings = snapshot.content.lineSequence()
            .mapIndexedNotNull { index, line ->
                // 行号与 memory_get 的分页起点一致，便于定向读取长文档。
                if (HEADING.matches(line.trimEnd())) "${index + 1}: $line" else null
            }
            .joinToString("\n")
            .take(minOf(MAX_HEADING_INDEX_CHARS, coreBudget / 2))
        return AgentMemoryContext(
            enabled = true,
            revision = snapshot.revision,
            byteSize = snapshot.byteSize,
            coreContent = core.take(coreBudget),
            coreTruncated = core.length > coreBudget,
            headingIndex = headings,
            coreBudgetChars = coreBudget,
        )
    }

    /**
     * 计算核心正文的字符预算。
     *
     * 按窗口等比分配，最小不低于 [MIN_CORE_CHARS]，最大不超过 [MAX_CORE_CHARS]。
     *
     * @param contextWindow 上下文窗口（Token），未知时返回 null
     * @return 预算字符数
     * @author Joker.X
     */
    fun coreBudgetChars(contextWindow: Int?): Int {
        val resolvedWindow = contextWindow?.takeIf { it > 0 } ?: DEFAULT_CONTEXT_WINDOW
        return (resolvedWindow / CONTEXT_WINDOW_DIVISOR)
            .coerceIn(MIN_CORE_CHARS, MAX_CORE_CHARS)
    }

    /**
     * 从记忆正文中提取核心段。
     *
     * 查找 `# 核心记忆` 行，取其到下一个一级标题之间的所有内容；找不到时返回空。
     *
     * @param content 完整记忆文本
     * @return 核心段正文
     * @author Joker.X
     */
    private fun extractCore(content: String): String {
        if (content.isEmpty()) return ""
        val lines = content.split('\n')
        val start = lines.indexOfFirst { it.trim() == CORE_HEADING }
        if (start < 0) return ""
        val end = ((start + 1) until lines.size)
            .firstOrNull { index -> lines[index].startsWith("# ") }
            ?: lines.size
        return lines.subList(start, end).joinToString("\n")
    }

    /** 匹配 `# ` 或 `## ` 开头的标题行。 */
    private val HEADING = Regex("^#{1,2}\\s+.+$")

    /** 核心记忆段标题。 */
    private const val CORE_HEADING = "# 核心记忆"

    /** 窗口未知时用于按比例分配记忆预算的保守基准（Token）。 */
    const val DEFAULT_CONTEXT_WINDOW = 128_000

    /** 记忆预算除数：窗口除以该值决定记忆预算 Token 数，再换算为字符。 */
    private const val CONTEXT_WINDOW_DIVISOR = 16

    /** 核心正文最小字符数。 */
    private const val MIN_CORE_CHARS = 256

    /** 核心正文最大字符数。 */
    private const val MAX_CORE_CHARS = 32_000

    /** 标题索引最大字符数。 */
    private const val MAX_HEADING_INDEX_CHARS = 4_000
}
