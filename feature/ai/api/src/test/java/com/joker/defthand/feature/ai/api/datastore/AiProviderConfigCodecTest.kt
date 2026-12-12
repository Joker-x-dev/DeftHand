package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.AgentToolGroupSwitches
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfigEntries
import com.joker.defthand.feature.ai.api.model.agent.LocalModelDownloadState
import com.joker.defthand.feature.ai.api.model.agent.LocalModelPerformanceTier
import com.joker.defthand.feature.ai.api.model.agent.LocalModelPreference
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

/**
 * 模型供应商配置集合编解码测试。
 *
 * 配置集合会被跨版本读取，也可能被外部改写：往返必须无损，未知字段与缺失字段必须可读，
 * 旧版本的单条配置必须按空集合处理，非法内容必须回落默认值而不是让供应商页崩溃。
 *
 * @author Joker.X
 */
class AiProviderConfigCodecTest {

    /** 覆盖两个配置与选中项的样本集合。 */
    private val entries = AiProviderConfigEntries(
        configs = listOf(fullConfig(configId = "cfg-deepseek"), fullConfig(configId = "cfg-custom")),
        selectedConfigId = "cfg-custom",
    )

    /** 编解码往返保留列表顺序、选中项与嵌套字段。 */
    @Test
    fun `编解码往返保留全部字段`() {
        val decoded = AiProviderConfigCodec.decodeOrNull(AiProviderConfigCodec.encode(entries))
        assertEquals(entries.normalized(), decoded)
    }

    /** 未知字段来自新版本配置，旧版本读取时忽略即可。 */
    @Test
    fun `未知字段不影响解码`() {
        val decoded = AiProviderConfigCodec.decodeOrNull(
            "{\"configs\":[{\"configId\":\"cfg-1\",\"futureField\":{\"nested\":true}}]}",
        )
        assertEquals("cfg-1", decoded?.configs?.single()?.configId)
    }

    /** 缺失字段回落到字段默认值。 */
    @Test
    fun `缺失字段回落到默认值`() {
        val decoded = AiProviderConfigCodec.decodeOrNull(
            "{\"configs\":[{\"configId\":\"cfg-1\"}]}",
        )
        assertEquals(AiProviderConfig(configId = "cfg-1"), decoded?.configs?.single())
        // 未声明选中项时回落到首项。
        assertEquals("cfg-1", decoded?.selectedConfigId)
    }

    /** 旧版本单条配置解码为空集合，按未配置处理。 */
    @Test
    fun `旧单条配置按空集合处理`() {
        val legacy = """
            {
              "providerId": "builtin-deepseek",
              "providerName": "DeepSeek",
              "baseUrl": "https://api.deepseek.com",
              "apiKey": "secret-key",
              "model": "deepseek-chat"
            }
        """.trimIndent()
        val decoded = AiProviderConfigCodec.decodeOrNull(legacy)
        assertEquals(emptyList(), decoded?.configs)
        assertEquals("", decoded?.selectedConfigId)
    }

    /** 空内容与空白内容视为未保存。 */
    @Test
    fun `空白内容视为未保存`() {
        assertNull(AiProviderConfigCodec.decodeOrNull(null))
        assertNull(AiProviderConfigCodec.decodeOrNull(""))
        assertNull(AiProviderConfigCodec.decodeOrNull("   "))
    }

    /** 无法解析或结构不匹配的内容回落到未保存状态。 */
    @Test
    fun `非法内容返回空值`() {
        assertNull(AiProviderConfigCodec.decodeOrNull("{"))
        assertNull(AiProviderConfigCodec.decodeOrNull("[]"))
        assertNull(AiProviderConfigCodec.decodeOrNull("{\"configs\":[{\"baseUrl\":5}]}"))
        assertNull(AiProviderConfigCodec.decodeOrNull("{\"configs\":[{\"contextWindow\":\"big\"}]}"))
    }

    /** 非法枚举取值与未注册协议名收敛到默认值。 */
    @Test
    fun `非法枚举取值回落默认值`() {
        val decoded = AiProviderConfigCodec.decodeOrNull(
            """
            {
              "configs": [
                {
                  "configId": "cfg-1",
                  "providerType": "unknown",
                  "reasoningEffort": "turbo",
                  "localModel": {
                    "performanceTier": "TURBO",
                    "downloadState": "WHATEVER"
                  }
                }
              ]
            }
            """.trimIndent(),
        )
        val config = decoded?.configs?.single()
        assertEquals(ProviderTypes.OPENAI_COMPATIBLE, config?.providerType)
        // 思考强度序列化器把无法识别的取值收敛为默认强度。
        assertEquals(ReasoningEffort.DEFAULT, config?.reasoningEffort)
        assertEquals(LocalModelPerformanceTier.BALANCED, config?.localModel?.performanceTier)
        assertEquals(LocalModelDownloadState.NOT_DOWNLOADED, config?.localModel?.downloadState)
    }

    /** 重复标识与悬空选中项在解码时收敛。 */
    @Test
    fun `重复标识与悬空选中项在读取时收敛`() {
        val decoded = AiProviderConfigCodec.decodeOrNull(
            """
            {
              "configs": [
                {"configId": "cfg-1", "model": "first"},
                {"configId": "cfg-1", "model": "duplicate"},
                {"configId": "", "model": "anonymous"},
                {"configId": "cfg-2", "model": "second"}
              ],
              "selectedConfigId": "missing"
            }
            """.trimIndent(),
        )
        assertEquals(listOf("first", "second"), decoded?.configs?.map { it.model })
        assertEquals("cfg-1", decoded?.selectedConfigId)
    }

    /** 编码包含默认值，落库内容自描述。 */
    @Test
    fun `编码包含字段默认值`() {
        val encoded = AiProviderConfigCodec.encode(AiProviderConfigEntries())
        assertTrue(encoded.contains("\"configs\":[]"))
        assertTrue(encoded.contains("\"selectedConfigId\":\"\""))
    }

    /**
     * 构造覆盖全部字段的配置。
     *
     * @param configId 配置标识
     * @return 供应商配置
     * @author Joker.X
     */
    private fun fullConfig(configId: String): AiProviderConfig = AiProviderConfig(
        configId = configId,
        providerId = "builtin-deepseek",
        providerName = "DeepSeek",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.DEEPSEEK,
        baseUrl = "https://api.deepseek.com",
        authMode = ProviderAuthModes.XAI_GROK,
        apiKey = "secret-key",
        model = "deepseek-chat",
        contextWindow = 131072,
        openAiEndpointMode = OpenAiEndpointMode.RESPONSES,
        thinkingEnabled = true,
        reasoningEffort = ReasoningEffort.HIGH,
        reasoningCapabilities = ModelReasoningCapabilities(
            supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            defaultEffort = ReasoningEffort.LOW,
            canDisable = true,
        ),
        systemPrompt = "系统提示",
        customHeaders = listOf(ProviderCustomHeader("X-Trace", "abc")),
        customBody = listOf(ProviderCustomBody("reasoning", JsonPrimitive("high"))),
        toolGroups = AgentToolGroupSwitches(terminalTools = true, browserTools = false),
        localModel = LocalModelPreference(
            selectedModelId = "gemma-4",
            performanceTier = LocalModelPerformanceTier.BATTERY_SAVER,
            downloadState = LocalModelDownloadState.INSTALLED,
        ),
    )
}
