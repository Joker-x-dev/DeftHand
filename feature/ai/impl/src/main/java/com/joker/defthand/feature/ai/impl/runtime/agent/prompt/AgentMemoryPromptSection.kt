package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentMemoryContext
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentMemoryContextBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.context.ConversationMemoryPins
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryScope

/**
 * 记忆上下文段落。
 *
 * 从 [AgentMemoryRepository] 读取全局作用域的记忆快照，通过 [ConversationMemoryPins] 固定
 * 到当前会话上下文，避免系统提示随每次请求重建导致缓存失效。
 *
 * 注入时机：每次运行组装系统提示时由 [AgentPromptBuilder.systemMessages] 调用，
 * 在角色段落之后、技能段落之前插入。
 *
 * 段落格式：先展示核心记忆正文，再展示标题索引（如有）；内容超过预算时标注截断提示，
 * 引导模型按需使用 memory_get 工具查看细节。
 *
 * @param memoryRepository 全局作用域记忆仓库
 * @param contextWindow 当前模型上下文窗口，未知时传 null
 * @author Joker.X
 */
internal class AgentMemoryPromptSection(
    private val memoryRepository: AgentMemoryRepository,
    private val contextWindow: Int?,
) : AgentPromptSection {

    /**
     * 生成记忆上下文段落正文。
     *
     * 读取全局作用域记忆快照，构建上下文后拼接为段落；无记忆时返回 null，不参与组装。
     *
     * @param context 当轮提示词上下文
     * @return 段落正文，无记忆时返回 null
     * @author Joker.X
     */
    override fun section(context: AgentPromptExtensionContext): String? {
        val snapshot = runCatching { memoryRepository.snapshot() }.getOrNull()
            ?: return null
        if (snapshot.content.isEmpty()) return null

        // 使用固定缓存，避免每次请求都重新构建；会话级固定，全局记忆不变时直接复用。
        val pinnedContext = ConversationMemoryPins.contextFor(
            conversationId = null,
            snapshot = snapshot,
            contextWindow = contextWindow,
        )
        if (!pinnedContext.enabled) return null

        return buildString {
            appendLine("## 持久记忆")
            appendLine("以下内容由用户在记忆页维护，跨会话生效；内容较长时模型需按需读取。")
            appendLine()
            if (pinnedContext.coreContent.isNotBlank()) {
                append(pinnedContext.coreContent)
                if (pinnedContext.coreTruncated) {
                    appendLine()
                    appendLine("（核心记忆已截断，剩余部分可通过 memory_get 工具获取。）")
                }
                appendLine()
            }
            if (pinnedContext.headingIndex.isNotBlank()) {
                appendLine("### 记忆标题索引")
                append(pinnedContext.headingIndex)
                appendLine()
            }
            appendLine("如需查看具体段落，使用 memory_get 工具并按行号或关键词检索。")
        }.trimEnd() + "\n"
    }
}
