package com.joker.defthand.feature.ai.api.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 会话与消息枚举的反查测试。
 *
 * 四个枚举都按持久化数值反查，覆盖已定义取值与未定义取值；未定义取值必须回落到固定默认项，
 * 保证历史数据或跨版本数据落到旧版本时不会抛异常。
 *
 * @author Joker.X
 */
class AiChatModelsTest {

    /**
     * 角色枚举按持久化数值反查已定义取值。
     */
    @Test
    fun roleFindByValueReturnsMatchedRole() {
        AiChatRole.entries.forEach { role ->
            assertEquals(role, AiChatRole.findByValue(role.value))
        }
    }

    /**
     * 角色枚举遇到未定义数值时回落到系统角色。
     */
    @Test
    fun roleFindByValueFallsBackToSystem() {
        assertEquals(AiChatRole.SYSTEM, AiChatRole.findByValue(-1))
        assertEquals(AiChatRole.SYSTEM, AiChatRole.findByValue(Int.MAX_VALUE))
    }

    /**
     * 消息种类枚举按持久化数值反查已定义取值。
     */
    @Test
    fun kindFindByValueReturnsMatchedKind() {
        AiChatKind.entries.forEach { kind ->
            assertEquals(kind, AiChatKind.findByValue(kind.value))
        }
    }

    /**
     * 消息种类枚举遇到未定义数值时回落到系统提示。
     */
    @Test
    fun kindFindByValueFallsBackToSystem() {
        assertEquals(AiChatKind.SYSTEM, AiChatKind.findByValue(-1))
        assertEquals(AiChatKind.SYSTEM, AiChatKind.findByValue(Int.MAX_VALUE))
    }

    /**
     * 消息状态枚举按持久化数值反查已定义取值。
     */
    @Test
    fun messageStatusFindByValueReturnsMatchedStatus() {
        AiChatMessageStatus.entries.forEach { status ->
            assertEquals(status, AiChatMessageStatus.findByValue(status.value))
        }
    }

    /**
     * 消息状态枚举遇到未定义数值时回落到已完成。
     */
    @Test
    fun messageStatusFindByValueFallsBackToDone() {
        assertEquals(AiChatMessageStatus.DONE, AiChatMessageStatus.findByValue(-1))
        assertEquals(AiChatMessageStatus.DONE, AiChatMessageStatus.findByValue(Int.MAX_VALUE))
    }

    /**
     * 会话状态枚举按持久化数值反查已定义取值。
     */
    @Test
    fun conversationStatusFindByValueReturnsMatchedStatus() {
        AiChatConversationStatus.entries.forEach { status ->
            assertEquals(status, AiChatConversationStatus.findByValue(status.value))
        }
    }

    /**
     * 会话状态枚举遇到未定义数值时回落到空闲。
     */
    @Test
    fun conversationStatusFindByValueFallsBackToIdle() {
        assertEquals(AiChatConversationStatus.IDLE, AiChatConversationStatus.findByValue(-1))
        assertEquals(AiChatConversationStatus.IDLE, AiChatConversationStatus.findByValue(Int.MAX_VALUE))
    }
}
