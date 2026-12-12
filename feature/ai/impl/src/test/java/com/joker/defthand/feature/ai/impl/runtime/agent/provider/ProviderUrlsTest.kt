package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import org.junit.Test

/**
 * Provider 端点地址拼接测试。
 *
 * 基础地址由用户填写，尾部斜杠与前导斜杠处理不一致会生成被服务端拒绝的地址。
 *
 * @author Joker.X
 */
class ProviderUrlsTest {

    /** 尾部斜杠被规范化，不产生双斜杠。 */
    @Test
    fun `尾部斜杠不影响拼接`() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            ProviderUrls.openAiChatCompletionsUrl("https://api.openai.com/v1/"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            ProviderUrls.openAiChatCompletionsUrl("  https://api.openai.com/v1  "),
        )
    }

    /** 无版本前缀的基础地址直接追加协议路径。 */
    @Test
    fun `无版本前缀地址直接追加路径`() {
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            ProviderUrls.openAiChatCompletionsUrl("https://api.deepseek.com"),
        )
    }

    /** 各协议路径按官方接入方式拼接。 */
    @Test
    fun `各协议路径按官方接入方式拼接`() {
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            ProviderUrls.anthropicMessagesUrl("https://api.anthropic.com"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/interactions",
            ProviderUrls.geminiInteractionsUrl("https://generativelanguage.googleapis.com/v1beta/"),
        )
        assertEquals(
            "https://api.openai.com/v1/responses",
            ProviderUrls.openAiResponsesUrl("https://api.openai.com/v1"),
        )
        assertEquals(
            "https://api.openai.com/v1/models",
            ProviderUrls.openAiModelsUrl("https://api.openai.com/v1"),
        )
    }

    /** 规范化只处理首尾空白与尾部斜杠。 */
    @Test
    fun `规范化保留路径大小写`() {
        assertEquals(
            "https://example.com/compatible-mode/v1",
            ProviderUrls.normalizeBaseUrl(" https://example.com/compatible-mode/v1// "),
        )
    }
}
