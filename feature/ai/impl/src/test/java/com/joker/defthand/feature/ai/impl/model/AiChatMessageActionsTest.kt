package com.joker.defthand.feature.ai.impl.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 消息动作轮次定位测试。
 *
 * 重发、删除与分支都以轮次为单位，界面需要按轮次序号取回该轮的用户输入与助手回复。
 *
 * @author Joker.X
 */
class AiChatMessageActionsTest {

    @Test
    fun userTextIsResolvedByTurnIndex() {
        val entries = listOf(
            user(turn = 0, text = "打开设置"),
            assistant(turn = 0),
            user(turn = 1, text = "打开蓝牙"),
            assistant(turn = 1),
        )

        assertEquals("打开设置", AiChatMessageActions.userTextOfTurn(entries, 0))
        assertEquals("打开蓝牙", AiChatMessageActions.userTextOfTurn(entries, 1))
        assertNull(AiChatMessageActions.userTextOfTurn(entries, 2))
    }

    @Test
    fun assistantReplyIsResolvedByTurnIndex() {
        val entries = listOf(
            user(turn = 0, text = "打开设置"),
            assistant(turn = 0),
            user(turn = 1, text = "打开蓝牙"),
            assistant(turn = 1),
        )

        assertEquals("turn-1", AiChatMessageActions.replyOfTurn(entries, 1)?.key)
        assertNull(AiChatMessageActions.replyOfTurn(entries, 2))
    }

    @Test
    fun turnCountCountsUserMessagesOnly() {
        val entries = listOf(user(turn = 0, text = "一"), assistant(turn = 0), user(turn = 1, text = "二"))

        assertEquals(2, AiChatMessageActions.turnCount(entries))
        assertEquals(0, AiChatMessageActions.turnCount(emptyList()))
    }

    /**
     * 构造用户消息。
     *
     * @param turn 轮次序号
     * @param text 输入正文
     * @return 用户消息
     * @author Joker.X
     */
    private fun user(turn: Int, text: String): AiChatEntry.User =
        AiChatEntry.User(key = "turn-" + turn + "-user", text = text, turnIndex = turn)

    /**
     * 构造助手回复。
     *
     * @param turn 轮次序号
     * @return 助手回复
     * @author Joker.X
     */
    private fun assistant(turn: Int): AiChatEntry.Assistant = AiChatEntry.Assistant(
        key = "turn-" + turn,
        body = AiAssistantBody(text = "回复", streaming = false, failed = false),
        thinking = null,
        tools = emptyList(),
        toolSummary = null,
        status = AiAssistantStatus(phase = AiAssistantPhase.COMPLETED),
        turnIndex = turn,
    )
}
