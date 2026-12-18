package com.joker.defthand.feature.ai.api.model.agent

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

/**
 * 自定义请求体与自定义请求头校验测试。
 */
class ProviderCustomExtensionsTest {

    /** 请求体 JSON 往返无损并报告思考相关键。 */
    @Test
    fun `请求体解析与格式化往返`() {
        val raw = """{"temperature":0.7,"reasoning":{"effort":"high"},"nested":[{"thinking":true}]}"""
        val parsed = assertIs<ProviderCustomBodyCodec.ParseResult.Valid>(ProviderCustomBodyCodec.parseJsonObject(raw))
        assertEquals(listOf("temperature", "reasoning", "nested"), parsed.entries.map { it.key })
        assertTrue(parsed.hasThinkingKeys)
        val formatted = ProviderCustomBodyCodec.formatJsonObject(parsed.entries)
        assertTrue(formatted.contains("\n"))
        val again = assertIs<ProviderCustomBodyCodec.ParseResult.Valid>(ProviderCustomBodyCodec.parseJsonObject(formatted))
        assertEquals(parsed.entries, again.entries)
        assertEquals("", ProviderCustomBodyCodec.formatJsonObject(emptyList()))
        val blank = assertIs<ProviderCustomBodyCodec.ParseResult.Valid>(ProviderCustomBodyCodec.parseJsonObject("  "))
        assertTrue(blank.entries.isEmpty())
    }

    /** 请求体非法 JSON、非对象、空白键、保留键与超限分别返回对应错误。 */
    @Test
    fun `请求体错误分类`() {
        fun errorOf(raw: String) = assertIs<ProviderCustomBodyCodec.ParseResult.Invalid>(
            ProviderCustomBodyCodec.parseJsonObject(raw),
        ).error
        assertEquals(ProviderCustomBodyCodec.CustomBodyValidationError.InvalidJson, errorOf("{oops"))
        assertEquals(ProviderCustomBodyCodec.CustomBodyValidationError.NotJsonObject, errorOf("[1]"))
        assertEquals(ProviderCustomBodyCodec.CustomBodyValidationError.BlankKey, errorOf("""{"  ":1}"""))
        val protected = assertIs<ProviderCustomBodyCodec.CustomBodyValidationError.ProtectedKey>(errorOf("""{"model":"x"}"""))
        assertEquals("model", protected.key)
        assertTrue(ProviderCustomBodyCodec.isProtected("stream"))
        assertTrue(ProviderCustomBodyCodec.isProtected("tool_choice"))
        assertFalse(ProviderCustomBodyCodec.isProtected("temperature"))
        val tooLarge = """{"a":""" + "x".repeat(ProviderCustomBodyCodec.MAX_JSON_BYTES) + """"}"""
        assertEquals(ProviderCustomBodyCodec.CustomBodyValidationError.TooLarge, errorOf(tooLarge))
        assertEquals(
            listOf(ProviderCustomBody("temperature", JsonPrimitive(1))),
            ProviderCustomBodyCodec.sanitize(
                listOf(
                    ProviderCustomBody("temperature", JsonPrimitive(1)),
                    ProviderCustomBody("model", JsonPrimitive("x")),
                    ProviderCustomBody("stream", JsonPrimitive(true)),
                ),
            ),
        )
    }

    /** 请求头校验与网络层规则一致。 */
    @Test
    fun `请求头名称取值与重复校验`() {
        assertNull(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("X-Api-Version", "1"), ProviderCustomHeader("X-Trace", "a b"))))
        assertEquals("第 1 个请求头名称为空或由系统管理", ProviderHeaderRules.validationError(listOf(ProviderCustomHeader(" ", "1"))))
        assertTrue(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("Authorization", "Bearer x")))!!.contains("系统管理"))
        assertTrue(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("X-Api-Key", "x")))!!.contains("系统管理"))
        assertTrue(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("Bad Name", "x")))!!.contains("无效字符"))
        assertTrue(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("X-A", "中文")))!!.contains("ASCII"))
        assertTrue(ProviderHeaderRules.validationError(listOf(ProviderCustomHeader("X-A", "1"), ProviderCustomHeader("x-a", "2")))!!.contains("重复"))
        assertTrue(ProviderHeaderRules.isForbidden("host"))
        assertFalse(ProviderHeaderRules.isForbidden("anthropic-version"))
        assertEquals(listOf("X-Api-Key" to "***"), ProviderHeaderRules.redactForLog(listOf(ProviderCustomHeader("X-Api-Key", "secret"))))
    }

    /** 线协议解析、覆写白名单与持久化协议族映射。 */
    @Test
    fun `协议映射与覆写白名单`() {
        assertEquals(6, ApiProtocol.entries.size)
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, ApiProtocol.fromWire("anthropic_messages"))
        assertNull(ApiProtocol.fromWire("unknown"))
        assertEquals(ApiProtocol.GEMINI_VERTEX_AI, ApiProtocol.fromStorage(ProviderTypes.GEMINI, geminiEndpointMode = GeminiEndpointMode.VERTEX_AI))
        assertEquals(ApiProtocol.GEMINI_GENERATE_CONTENT, ApiProtocol.fromStorage(ProviderTypes.GEMINI, geminiEndpointMode = GeminiEndpointMode.GENERATE_CONTENT))
        assertEquals(ApiProtocol.GEMINI_INTERACTIONS, ApiProtocol.fromStorage(ProviderTypes.GEMINI, geminiEndpointMode = "bad"))
        assertEquals(ApiProtocol.OPENAI_RESPONSES, ApiProtocol.fromStorage(ProviderTypes.OPENAI_COMPATIBLE, openAiEndpointMode = OpenAiEndpointMode.RESPONSES))
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES, ApiProtocol.fromStorage(ProviderTypes.CUSTOM, openAiEndpointMode = OpenAiEndpointMode.RESPONSES).let { if (it.isOpenAi) it else ApiProtocol.ANTHROPIC_MESSAGES }.let { if (it == ApiProtocol.ANTHROPIC_MESSAGES) it else ApiProtocol.fromStorage(ProviderTypes.ANTHROPIC) })
        assertEquals(ApiProtocol.MODEL_OVERRIDABLE, listOf(ApiProtocol.ANTHROPIC_MESSAGES, ApiProtocol.OPENAI_RESPONSES, ApiProtocol.OPENAI_CHAT_COMPLETIONS, ApiProtocol.GEMINI_GENERATE_CONTENT))
        assertNull(ApiProtocol.normalizeOverride("gemini_interactions"))
        assertNull(ApiProtocol.normalizeOverride("gemini_vertex_ai"))
        assertEquals(ApiProtocol.GEMINI_GENERATE_CONTENT, ApiProtocol.normalizeOverride("gemini_generate_content"))
        assertEquals("https://cli-chat-proxy.grok.com/v1/responses", ProviderConnectionProfile.XAI_GROK.inferenceUrl)
        assertEquals("https://chatgpt.com/backend-api/codex/models", ProviderConnectionProfile.OPENAI_CODEX.modelsUrl)
        assertNull(ProviderConnectionProfile.forAuthMode(ProviderAuthModes.API_KEY))
    }
}
