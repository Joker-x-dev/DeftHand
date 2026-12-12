package com.joker.defthand.feature.ai.api.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * 对话列表聚合测试。
 *
 * 聚合规则决定 LazyColumn 的项数与 key 稳定性：一轮任务只应出现一行过程摘要，
 * 即便步骤与结论的落库顺序抖动，也不能拆成多行。
 *
 * @author Joker.X
 */
class AiChatItemTest {

    /**
     * 构造一条测试消息。
     *
     * @param id 消息标识
     * @param kind 消息种类
     * @param seq 会话内序号，决定列表顺序
     * @return 消息
     * @author Joker.X
     */
    private fun message(id: String, kind: AiChatKind, seq: Int): AiMessage = AiMessage(
        id = id,
        conversationId = "c1",
        seq = seq,
        role = if (kind == AiChatKind.USER_TEXT) AiChatRole.USER else AiChatRole.ASSISTANT,
        kind = kind,
    )

    /**
     * 一轮任务内的思考与步骤合并为一组，用户输入与结论各自成项。
     */
    @Test
    fun mergesRunIntoOneProcessGroup() {
        val items = buildChatItems(
            listOf(
                message("u1", AiChatKind.USER_TEXT, 1),
                message("p1", AiChatKind.PLAN, 2),
                message("t1", AiChatKind.THINKING, 3),
                message("s1", AiChatKind.STEP, 4),
                message("t2", AiChatKind.THINKING, 5),
                message("s2", AiChatKind.STEP, 6),
                message("a1", AiChatKind.ASSISTANT_TEXT, 7),
            ),
        )

        assertEquals(4, items.size)
        assertIs<AiChatItem.Single>(items[0])
        assertIs<AiChatItem.Single>(items[1])
        val process = assertIs<AiChatItem.Process>(items[2])
        assertEquals(listOf("t1", "s1", "t2", "s2"), process.messages.map { it.id })
        assertIs<AiChatItem.Single>(items[3])
    }

    /**
     * 结论消息落在步骤之间时，过程组不会被打断成两组。
     */
    @Test
    fun keepsGroupTogetherWhenConclusionLandsMidRun() {
        val items = buildChatItems(
            listOf(
                message("u1", AiChatKind.USER_TEXT, 1),
                message("s1", AiChatKind.STEP, 2),
                message("a1", AiChatKind.ASSISTANT_TEXT, 3),
                message("s2", AiChatKind.STEP, 4),
            ),
        )

        // 过程组锚定在首条过程消息处，结论单独成项，不会再拆出第二组。
        assertEquals(3, items.size)
        val process = assertIs<AiChatItem.Process>(items[1])
        assertEquals(listOf("s1", "s2"), process.messages.map { it.id })
        assertIs<AiChatItem.Single>(items[2])
    }

    /**
     * 两轮任务各自成组，用户输入是分组边界。
     */
    @Test
    fun separatesDifferentRuns() {
        val items = buildChatItems(
            listOf(
                message("u1", AiChatKind.USER_TEXT, 1),
                message("s1", AiChatKind.STEP, 2),
                message("u2", AiChatKind.USER_TEXT, 3),
                message("s2", AiChatKind.STEP, 4),
            ),
        )

        assertEquals(4, items.size)
        assertIs<AiChatItem.Single>(items[0])
        assertIs<AiChatItem.Process>(items[1])
        assertIs<AiChatItem.Single>(items[2])
        assertIs<AiChatItem.Process>(items[3])
    }

    /**
     * 末尾的连续过程同样收口。
     */
    @Test
    fun flushesTrailingProcess() {
        val items = buildChatItems(
            listOf(
                message("u1", AiChatKind.USER_TEXT, 1),
                message("s1", AiChatKind.STEP, 2),
            ),
        )

        assertEquals(2, items.size)
        assertIs<AiChatItem.Process>(items.last())
    }

    /**
     * 空列表返回空项，页面据此展示空会话引导。
     */
    @Test
    fun emptyMessagesProduceNoItems() {
        assertTrue(buildChatItems(emptyList()).isEmpty())
    }

    /**
     * 过程组的 key 取首条过程消息标识，追加新步骤不会改变既有组的 key。
     */
    @Test
    fun processGroupKeyComesFromFirstMessage() {
        val items = buildChatItems(
            listOf(
                message("t1", AiChatKind.THINKING, 1),
                message("s1", AiChatKind.STEP, 2),
            ),
        )

        assertEquals("process-t1", items.single().key)
    }

    /**
     * 单条消息的 key 直接取消息标识。
     */
    @Test
    fun singleItemKeyIsMessageId() {
        val items = buildChatItems(listOf(message("m-1", AiChatKind.USER_TEXT, 1)))
        assertEquals("m-1", items.single().key)
    }
}
