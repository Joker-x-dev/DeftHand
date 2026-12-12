package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemorySnapshot

/**
 * 记忆上下文会话级固定。
 *
 * 记忆位于系统提示中，而系统提示是请求前缀的开头：每次写入都重建它，会让该会话此前的
 * 全部历史失去缓存。本会话自己写入的内容已经以工具调用的形式留在历史里，模型无需从系统
 * 提示再看一遍，因此只要记忆没有被其他来源（别的会话、用户在记忆页编辑）改动，就继续沿用
 * 首次注入的快照；被外部改动或上下文被压缩（历史里的写入可能已被摘要掉）时才重新注入。
 *
 * 只在进程内保存：进程重启后首轮重新注入一次，代价是一次缓存未命中，不影响正确性；
 * 写入仍以 [AgentMemorySnapshot.revision] 做乐观并发校验，沿用旧快照不会覆盖他处的修改。
 *
 * @author Joker.X
 */
internal object ConversationMemoryPins {

    private data class Pin(
        val context: AgentMemoryContext,
        val contextWindow: Int?,
        var knownRevision: String,
    )

    private const val MAX_PINS = 32

    private val pins = object : LinkedHashMap<String, Pin>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pin>?): Boolean = size > MAX_PINS
    }

    /**
     * 返回指定会话的记忆上下文。
     *
     * 命中缓存且 revision 未变时直接返回；否则重新构建并更新缓存。
     *
     * @param conversationId 会话标识，为空时不缓存（全局记忆不适用固定语义）
     * @param snapshot 当前记忆快照
     * @param contextWindow 当前模型的上下文窗口，未知时传 null
     * @return 记忆上下文
     * @author Joker.X
     */
    @Synchronized
    fun contextFor(
        conversationId: String?,
        snapshot: AgentMemorySnapshot,
        contextWindow: Int?,
    ): AgentMemoryContext {
        if (conversationId != null) {
            val pin = pins[conversationId]
            if (pin != null && pin.knownRevision == snapshot.revision && pin.contextWindow == contextWindow) {
                return pin.context
            }
        }
        val context = AgentMemoryContextBuilder.build(snapshot, contextWindow)
        if (conversationId != null) pins[conversationId] = Pin(context, contextWindow, snapshot.revision)
        return context
    }

    /**
     * 本会话记忆写入成功后调用：这次变化已在历史中，不算外部改动。
     *
     * @param conversationId 会话标识
     * @param revision 写入后的新 revision
     * @author Joker.X
     */
    @Synchronized
    fun recordOwnWrite(conversationId: String?, revision: String) {
        if (conversationId == null || revision.isBlank()) return
        pins[conversationId]?.knownRevision = revision
    }

    /**
     * 清除指定会话的固定缓存。
     *
     * 会话结束时调用，防止泄漏。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    @Synchronized
    fun forget(conversationId: String?) {
        if (conversationId != null) pins.remove(conversationId)
    }
}
