package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体设置编解码测试。
 *
 * 覆盖默认值、未知字段兼容、越界收敛、空白模型与非法思考强度清理以及损坏文本处理。
 */
class SubagentSettingsCodecTest {

    @Test
    fun `默认设置完整编码并可还原`() {
        val defaults = SubagentSettings()
        val encoded = SubagentSettingsCodec.encode(defaults)
        assertTrue(encoded.contains("\"enabled\":true"))
        assertTrue(encoded.contains("\"maxConcurrent\":4"))
        assertTrue(encoded.contains("\"maxSteps\":24"))
        assertEquals(defaults, SubagentSettingsCodec.decodeOrNull(encoded))
    }

    @Test
    fun `缺少字段回落默认值且未知字段忽略`() {
        val decoded = SubagentSettingsCodec.decodeOrNull("""{"enabled":false,"unknownFutureField":{"x":1}}""")
        assertEquals(SubagentSettings(enabled = false, maxConcurrent = 4, maxSteps = 24), decoded)
        val minimal = SubagentSettingsCodec.decodeOrNull("{}")
        assertEquals(SubagentSettings(), minimal)
    }

    @Test
    fun `越界并发步数非法思考强度与空白模型在解码时收敛`() {
        val decoded = SubagentSettingsCodec.decodeOrNull(
            """{"enabled":true,"modelId":"   ","reasoningEffort":"maximum","maxConcurrent":99,"maxSteps":1}""",
        )
        assertEquals(SubagentSettings(enabled = true, modelId = null, reasoningEffort = null, maxConcurrent = 8, maxSteps = 8), decoded)
        val low = SubagentSettingsCodec.decodeOrNull("""{"modelId":" fast ","reasoningEffort":"high","maxConcurrent":0,"maxSteps":999}""")
        assertEquals("fast", low?.modelId)
        assertEquals("high", low?.reasoningEffort)
        assertEquals(1, low?.maxConcurrent)
        assertEquals(64, low?.maxSteps)
    }

    @Test
    fun `空白损坏或结构错误的文本返回空`() {
        assertNull(SubagentSettingsCodec.decodeOrNull(null))
        assertNull(SubagentSettingsCodec.decodeOrNull(""))
        assertNull(SubagentSettingsCodec.decodeOrNull("   "))
        assertNull(SubagentSettingsCodec.decodeOrNull("not json"))
        assertNull(SubagentSettingsCodec.decodeOrNull("[]"))
        assertNull(SubagentSettingsCodec.decodeOrNull("""{"maxConcurrent":"many"}"""))
    }

    @Test
    fun `编码前统一收敛持久化取值`() {
        val encoded = SubagentSettingsCodec.encode(
            SubagentSettings(
                enabled = false,
                modelId = "  local:qwen  ",
                reasoningEffort = "medium",
                maxConcurrent = -5,
                maxSteps = 1_000,
            ),
        )
        val decoded = SubagentSettingsCodec.decodeOrNull(encoded)
        assertEquals("local:qwen", decoded?.modelId)
        assertEquals("medium", decoded?.reasoningEffort)
        assertEquals(1, decoded?.maxConcurrent)
        assertEquals(64, decoded?.maxSteps)
        assertEquals(false, decoded?.enabled)
    }
}
