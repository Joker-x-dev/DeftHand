package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import org.junit.Test

/**
 * 模型请求用途收敛测试。
 *
 * 用途决定是否发布工具与联网能力，收敛错误会让改写类请求获得工具副作用。
 *
 * @author Joker.X
 */
class ProviderRequestTest {

    /** 只有对话用途允许调用工具。 */
    @Test
    fun `只有对话用途允许调用工具`() {
        assertTrue(ProviderRequestPurpose.CHAT.allowsTools)
        assertFalse(ProviderRequestPurpose.COMPACTION.allowsTools)
        assertFalse(ProviderRequestPurpose.REPLY_REWRITE.allowsTools)
        assertFalse(ProviderRequestPurpose.TRANSCRIPT_REFINE.allowsTools)
        assertFalse(ProviderRequestPurpose.TITLE_GENERATION.allowsTools)
    }

    /** 非工具用途不发布工具声明。 */
    @Test
    fun `非工具用途不发布工具声明`() {
        val tools = JsonArray(listOf(buildJsonObject { }))
        val rewrite = request(tools, ProviderRequestPurpose.REPLY_REWRITE)
        assertEquals(0, rewrite.effectiveTools.size)
        val compaction = request(tools, ProviderRequestPurpose.COMPACTION)
        assertEquals(1, compaction.effectiveTools.size)
        val chat = request(tools, ProviderRequestPurpose.CHAT)
        assertEquals(1, chat.effectiveTools.size)
    }

    /** 非工具用途关闭联网与自定义请求体覆盖。 */
    @Test
    fun `非工具用途关闭联网与自定义请求体`() {
        val rewrite = request(
            JsonArray(emptyList()),
            ProviderRequestPurpose.TITLE_GENERATION,
            config(extraBodyJson = "{\"a\":1}", hostedWebSearchEnabled = true),
        )
        val effective = rewrite.effectiveConfig
        assertFalse(effective.hostedWebSearchEnabled)
        assertEquals("", effective.extraBodyJson)

        val chat = request(
            JsonArray(emptyList()),
            ProviderRequestPurpose.CHAT,
            config(extraBodyJson = "{\"a\":1}", hostedWebSearchEnabled = true),
        )
        assertTrue(chat.effectiveConfig.hostedWebSearchEnabled)
        assertEquals("{\"a\":1}", chat.effectiveConfig.extraBodyJson)
    }

    /** 默认用途为对话且会话标识自动生成。 */
    @Test
    fun `默认用途为对话`() {
        val default = ProviderRequest(config = config(), messages = JsonArray(emptyList()), tools = JsonArray(emptyList()))
        assertEquals(ProviderRequestPurpose.CHAT, default.purpose)
        assertTrue(default.sessionId.isNotBlank())
    }

    /**
     * 构建请求。
     *
     * @param tools 工具声明
     * @param purpose 请求用途
     * @param config 模型配置
     * @return 模型请求
     * @author Joker.X
     */
    private fun request(
        tools: JsonArray,
        purpose: ProviderRequestPurpose,
        config: ModelConfig = config(),
    ): ProviderRequest = ProviderRequest(
        config = config,
        messages = JsonArray(emptyList()),
        tools = tools,
        purpose = purpose,
    )

    /**
     * 构建模型配置。
     *
     * @param extraBodyJson 额外请求体
     * @param hostedWebSearchEnabled 是否启用托管联网
     * @return 模型配置
     * @author Joker.X
     */
    private fun config(
        extraBodyJson: String = "",
        hostedWebSearchEnabled: Boolean = false,
    ): ModelConfig = ModelConfig(
        baseUrl = "https://api.deepseek.com",
        apiKey = "sk-test",
        model = "deepseek-chat",
        systemPrompt = "系统提示",
        extraBodyJson = extraBodyJson,
        hostedWebSearchEnabled = hostedWebSearchEnabled,
    )
}
