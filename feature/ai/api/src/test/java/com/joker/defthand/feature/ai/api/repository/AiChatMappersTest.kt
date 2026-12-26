package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.model.AiChatConversationStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 持久化形状与领域模型的转换测试。
 *
 * 转换是消息表与上层之间唯一的形状边界：字段遗漏或角色推导错误会让历史消息静默丢数据，
 * 因此逐字段校验投影映射、预览压缩与角色推导。
 *
 * @author Joker.X
 */
class AiChatMappersTest {

    /**
     * 会话投影逐字段映射到领域模型。
     */
    @Test
    fun conversationIndexRowMapsToModel() {
        val row = AiConversationIndexRow(
            id = "conv-1",
            title = "查快递",
            createdAt = 1000L,
            updatedAt = 2000L,
            pinnedAt = 1500L,
            parentConversationId = "conv-0",
            status = AiChatConversationStatus.RUNNING.value,
            messageCount = 3,
            preview = "帮我查一下快递",
        )

        val model = row.toModel()

        assertEquals(row.id, model.id)
        assertEquals(row.title, model.title)
        assertEquals(row.createdAt, model.createdAt)
        assertEquals(row.updatedAt, model.updatedAt)
        assertEquals(row.pinnedAt, model.pinnedAt)
        assertEquals(row.parentConversationId, model.parentConversationId)
        assertEquals(AiChatConversationStatus.RUNNING, model.status)
        assertEquals(3, model.messageCount)
        assertEquals("帮我查一下快递", model.preview)
    }

    /**
     * 预览压缩为单行并截断到长度上限。
     */
    @Test
    fun conversationPreviewIsCompacted() {
        val row = AiConversationIndexRow(
            id = "conv-2",
            title = "长文本",
            createdAt = 1L,
            updatedAt = 2L,
            pinnedAt = null,
            status = AiChatConversationStatus.IDLE.value,
            messageCount = 1,
            preview = "第一行\n第二行  " + "长".repeat(80),
        )

        val preview = row.toModel().preview

        assertTrue(preview.startsWith("第一行 第二行"))
        assertTrue(preview.length <= CONVERSATION_PREVIEW_LENGTH)
        assertTrue(!preview.contains('\n'))
    }

    /**
     * 无消息的会话预览为空。
     */
    @Test
    fun emptyConversationPreviewIsBlank() {
        val row = AiConversationIndexRow(
            id = "conv-3",
            title = "新对话",
            createdAt = 1L,
            updatedAt = 2L,
            pinnedAt = null,
            status = AiChatConversationStatus.IDLE.value,
            messageCount = 0,
            preview = null,
        )

        assertEquals("", row.toModel().preview)
        assertEquals(0, row.toModel().messageCount)
    }

    /**
     * 越界的会话状态数值回落到空闲，不抛异常。
     */
    @Test
    fun invalidConversationStatusFallsBackToIdle() {
        val entity = AiConversationEntity(
            id = "conv-4",
            title = "越界",
            createdAt = 1L,
            updatedAt = 2L,
            status = 999,
        )

        assertEquals(AiChatConversationStatus.IDLE, entity.toModel().status)
        assertNull(entity.toModel().pinnedAt)
    }

    /**
     * 消息行按类型推导协议角色，并保留协议字段。
     */
    @Test
    fun messageRowMapsToConversationMessage() {
        val entity = AiMessageEntity(
            id = "msg-1",
            conversationId = "conv-1",
            sortIndex = 3,
            type = AiMessageTypes.ASSISTANT,
            content = "已经打开蓝牙",
            reasoningContent = "先看快捷开关",
            contentJson = "[{\"type\":\"text\"}]",
            toolCallId = "call-1",
            toolCallsJson = "[{\"id\":\"call-1\"}]",
            contextSummary = true,
            compactedUserTurns = 2,
            summaryThroughUserTurn = 4,
            compactionArchiveId = "archive-1",
        )

        val message = entity.toConversationMessage()

        assertEquals("assistant", message.role)
        assertEquals(entity.content, message.content)
        assertEquals(entity.reasoningContent, message.reasoningContent)
        assertEquals(entity.contentJson, message.contentJson)
        assertEquals(entity.toolCallId, message.toolCallId)
        assertEquals(entity.toolCallsJson, message.toolCallsJson)
        assertTrue(message.contextSummary)
        assertEquals(2, message.compactedUserTurns)
        assertEquals(4, message.summaryThroughUserTurn)
        assertEquals(entity.id, message.messageId)
        assertEquals("archive-1", message.compactionArchiveId)
    }

    /**
     * 用户、工具与系统提示分别映射为用户、工具与系统角色。
     */
    @Test
    fun messageTypeMapsRole() {
        assertEquals("user", AiMessageTypes.roleOf(AiMessageTypes.USER))
        assertEquals("assistant", AiMessageTypes.roleOf(AiMessageTypes.ASSISTANT))
        assertEquals("assistant", AiMessageTypes.roleOf(AiMessageTypes.THINKING))
        assertEquals("tool", AiMessageTypes.roleOf(AiMessageTypes.TOOL))
        assertEquals("system", AiMessageTypes.roleOf(AiMessageTypes.SYSTEM_NOTICE))
        assertEquals(AiMessageTypes.TOOL, AiMessageTypes.typeOf("tool"))
        assertEquals(AiMessageTypes.SYSTEM_NOTICE, AiMessageTypes.typeOf("system"))
        assertEquals(AiMessageTypes.ASSISTANT, AiMessageTypes.typeOf("assistant"))
    }
}
