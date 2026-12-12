package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 会话标题设置编解码测试。
 *
 * 覆盖默认值、字段往返、非法 JSON、未知字段与思考强度收敛；标题设置损坏时必须回落默认设置，
 * 避免标题生成读取到不可解析的配置。
 *
 * @author Joker.X
 */
class AiConversationTitleSettingsCodecTest {

    /** 未保存时使用默认设置。 */
    @Test
    fun `默认设置启用并跟随当前模型`() {
        val settings = AiConversationTitleSettings()
        assertTrue(settings.enabled)
        assertEquals("", settings.providerConfigId)
        assertNull(settings.resolvedReasoningEffort)
        assertNull(AiConversationTitleSettingsCodec.decodeOrNull(null))
        assertNull(AiConversationTitleSettingsCodec.decodeOrNull("  "))
    }

    /** 编码后可完整解码全部字段。 */
    @Test
    fun `设置编码往返保持取值`() {
        val settings = AiConversationTitleSettings(
            enabled = false,
            providerConfigId = "cfg-1",
            reasoningEffort = ReasoningEffort.MEDIUM.wireValue,
        )
        val decoded = AiConversationTitleSettingsCodec.decodeOrNull(
            AiConversationTitleSettingsCodec.encode(settings),
        )
        assertEquals(settings, decoded)
        assertEquals(ReasoningEffort.MEDIUM, decoded?.resolvedReasoningEffort)
    }

    /** 端侧模型标识往返保持，不被收敛成空字符串。 */
    @Test
    fun `端侧模型标识往返保持`() {
        val settings = AiConversationTitleSettings(
            providerConfigId = AiConversationTitleSettings.LOCAL_CONFIG_ID,
        )
        val decoded = AiConversationTitleSettingsCodec.decodeOrNull(
            AiConversationTitleSettingsCodec.encode(settings),
        )
        assertEquals(
            AiConversationTitleSettings.LOCAL_CONFIG_ID,
            decoded?.providerConfigId,
        )
    }

    /** 未知字段容错、非法思考强度按自动处理。 */
    @Test
    fun `解码收敛未知字段与非法强度`() {
        val decoded = AiConversationTitleSettingsCodec.decodeOrNull(
            "{\"enabled\":false,\"futureField\":1,\"reasoningEffort\":\"ultra\"}",
        )
        assertEquals(false, decoded?.enabled)
        assertEquals("", decoded?.providerConfigId)
        assertNull(decoded?.resolvedReasoningEffort)
    }

    /** 非法 JSON 返回 null，由仓库回落默认设置。 */
    @Test
    fun `非法内容返回空值`() {
        assertNull(AiConversationTitleSettingsCodec.decodeOrNull("{not-json"))
    }
}
