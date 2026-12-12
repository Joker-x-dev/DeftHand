package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Test

/**
 * 思考强度映射测试。
 *
 * 服务商思考字段差异集中在来源类型映射，映射错误会让强度选择静默失效或请求被拒。
 *
 * @author Joker.X
 */
class ProviderReasoningTest {

    /** DeepSeek 高强度同时写入开关与命名强度。 */
    @Test
    fun `DeepSeek 高强度写入开关与命名强度`() {
        val request = shaped(ProviderSourceTypes.DEEPSEEK, "deepseek-chat", ReasoningEffort.HIGH)
        val thinking = request["thinking"] as JsonObject
        assertEquals("enabled", thinking.stringValue("type"))
        assertEquals("high", request.stringValue("reasoning_effort"))
    }

    /** 关闭思考时写入关闭开关并移除命名强度。 */
    @Test
    fun `关闭思考时移除命名强度`() {
        val request = shaped(ProviderSourceTypes.DEEPSEEK, "deepseek-chat", ReasoningEffort.OFF)
        val thinking = request["thinking"] as JsonObject
        assertEquals("disabled", thinking.stringValue("type"))
        assertNull(request["reasoning_effort"])
    }

    /** 百炼 Qwen 按强度换算思考预算。 */
    @Test
    fun `百炼 Qwen 按强度换算思考预算`() {
        val request = shaped(ProviderSourceTypes.BAILIAN, "qwen3.7-max", ReasoningEffort.HIGH)
        assertEquals("true", request.stringValue("enable_thinking"))
        assertEquals("32768", request.stringValue("thinking_budget"))
    }

    /** 既未声明能力也不是思考模型时不写入任何思考字段。 */
    @Test
    fun `未声明的普通模型不写入思考字段`() {
        val request = shaped(ProviderSourceTypes.CUSTOM, "gpt-4.1", ReasoningEffort.HIGH)
        assertTrue(request.isEmpty())
    }

    /** 模型能力声明不支持的强度被拒绝。 */
    @Test
    fun `能力声明之外的强度被拒绝`() {
        assertFailsWith<IllegalArgumentException> {
            shaped(
                sourceType = ProviderSourceTypes.CUSTOM,
                model = "gpt-5",
                effort = ReasoningEffort.XHIGH,
                capabilities = ModelReasoningCapabilities(
                    supportedEfforts = listOf(ReasoningEffort.LOW),
                    canDisable = true,
                ),
            )
        }
    }

    /** 仅支持开关的服务商拒绝可调强度。 */
    @Test
    fun `仅支持开关的服务商拒绝可调强度`() {
        assertFailsWith<IllegalArgumentException> {
            shaped(
                sourceType = ProviderSourceTypes.MINIMAX,
                model = "minimax-m2",
                effort = ReasoningEffort.HIGH,
                capabilities = ModelReasoningCapabilities(
                    supportedEfforts = listOf(ReasoningEffort.HIGH),
                ),
            )
        }
    }

    /**
     * 生成写入思考字段后的请求。
     *
     * @param sourceType 服务商来源类型
     * @param model 模型标识
     * @param effort 思考强度
     * @param capabilities 模型思考能力声明
     * @return 请求字段
     * @author Joker.X
     */
    private fun shaped(
        sourceType: String,
        model: String,
        effort: ReasoningEffort,
        capabilities: ModelReasoningCapabilities? = null,
    ): Map<String, JsonElement> {
        val request = mutableMapOf<String, JsonElement>()
        ProviderReasoning.applyOpenAiCompatibleRequest(
            request,
            ModelConfig(
                baseUrl = "https://example.com/v1",
                apiKey = "key",
                model = model,
                systemPrompt = "系统提示",
                providerSourceType = sourceType,
                reasoningEffort = effort,
                reasoningCapabilities = capabilities,
            ),
        )
        return request
    }
}
