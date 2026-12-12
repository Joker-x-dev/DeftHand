package com.joker.defthand.feature.ai.impl.model
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 消息动作的轮次定位。
 *
 * 气泡上的重发、删除与分支都以「一轮」为单位：轮次序号由消息模型在映射时写入，
 * 界面只按序号定位，不需要重新解析消息键。
 *
 * @author Joker.X
 */
internal object AiChatMessageActions {

    /**
     * 读取指定轮次的用户输入。
     *
     * @param entries 当前消息列表
     * @param turnIndex 轮次序号
     * @return 该轮的用户输入，轮次不存在时为 null
     * @author Joker.X
     */
    fun userTextOfTurn(entries: List<AiChatEntry>, turnIndex: Int): String? =
        entries.firstOrNull { entry ->
            entry is AiChatEntry.User && entry.turnIndex == turnIndex
        }?.let { entry -> (entry as AiChatEntry.User).text }

    /**
     * 读取指定轮次的用户消息。
     *
     * @param entries 当前消息列表
     * @param turnIndex 轮次序号
     * @return 该轮的用户消息，轮次不存在时为 null
     * @author Joker.X
     */
    fun userOfTurn(entries: List<AiChatEntry>, turnIndex: Int): AiChatEntry.User? =
        entries.firstOrNull { entry -> entry is AiChatEntry.User && entry.turnIndex == turnIndex }
            as? AiChatEntry.User

    /**
     * 读取指定轮次的助手回复。
     *
     * @param entries 当前消息列表
     * @param turnIndex 轮次序号
     * @return 该轮的助手回复，轮次不存在时为 null
     * @author Joker.X
     */
    fun replyOfTurn(entries: List<AiChatEntry>, turnIndex: Int): AiChatEntry.Assistant? =
        entries.firstOrNull { entry ->
            entry is AiChatEntry.Assistant && entry.turnIndex == turnIndex
        } as? AiChatEntry.Assistant

    /**
     * 统计当前会话的轮次数。
     *
     * @param entries 当前消息列表
     * @return 用户轮次数
     * @author Joker.X
     */
    fun turnCount(entries: List<AiChatEntry>): Int =
        entries.count { entry -> entry is AiChatEntry.User }
}
