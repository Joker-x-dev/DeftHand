package com.joker.defthand.feature.ai.impl.runtime.chat

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 会话标题提示词与回落测试。
 *
 * 覆盖标题清洗、长度限制、空内容、首条用户消息回落与对话片段截断；回落逻辑决定标题生成失败时
 * 会话不会留下空标题。
 *
 * @author Joker.X
 */
class AiConversationTitlePromptTest {

    /** 常见标题前缀、引号、Markdown 与句末标点被剥离。 */
    @Test
    fun `标题清洗`() {
        assertEquals("今天的天气", AiConversationTitlePrompt.sanitizeTitle("标题：今天的天气。"))
        assertEquals("周报整理", AiConversationTitlePrompt.sanitizeTitle("## **「周报整理」**。"))
        assertEquals("week plan", AiConversationTitlePrompt.sanitizeTitle("Title: \"week plan\""))
        assertNull(AiConversationTitlePrompt.sanitizeTitle("null"))
        assertNull(AiConversationTitlePrompt.sanitizeTitle("   "))
    }

    /** 超长标题按上限截断。 */
    @Test
    fun `标题长度限制`() {
        val title = assertNotNull(
            AiConversationTitlePrompt.sanitizeTitle("一".repeat(80)),
        )
        assertEquals(AiConversationTitlePrompt.MAX_TITLE_CHARS, title.length)
    }

    /** 回落标题取首条用户消息第一行并截断。 */
    @Test
    fun `回落标题取首行并截断`() {
        assertEquals("帮我整理周报", AiConversationTitlePrompt.fallbackTitle("帮我整理周报\n第二行"))
        assertEquals(
            AiConversationTitlePrompt.MAX_TITLE_CHARS,
            AiConversationTitlePrompt.fallbackTitle("长".repeat(80)).length,
        )
        assertEquals("", AiConversationTitlePrompt.fallbackTitle("   "))
    }

    /** 对话片段只包含截断后的首轮文本。 */
    @Test
    fun `对话片段构造与截断`() {
        val snippet = assertNotNull(
            AiConversationTitlePrompt.buildUserInputSnippet(
                userPrompt = "用户问题",
                assistantReply = "助手回答",
            ),
        )
        assertTrue(snippet.contains("<conversation_turn>"))
        assertTrue(snippet.contains("User: 用户问题"))
        assertTrue(snippet.contains("Assistant: 助手回答"))

        val longSnippet = assertNotNull(
            AiConversationTitlePrompt.buildUserInputSnippet(
                userPrompt = "用".repeat(1_000),
                assistantReply = "",
            ),
        )
        assertTrue(longSnippet.length < 1_000)
        assertNull(AiConversationTitlePrompt.buildUserInputSnippet("  ", " "))
    }
}
