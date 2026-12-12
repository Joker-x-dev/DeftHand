package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Agent 共享数据契约的序列化往返测试。
 *
 * 验证对话消息的工具调用字段与模型配置的思考字段在持久化后保持原值，
 * 确保跨层契约不会在会话恢复时丢失关键信息。
 *
 * @author Joker.X
 */
class AgentContractSerializationTest {

    /** 序列化配置与运行时配置保持一致。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * 对话消息往返保留工具调用关联字段。
     */
    @Test
    fun conversationMessageRoundTripKeepsToolCallFields() {
        val message = ConversationMessage(
            role = AgentMessageRoles.ASSISTANT,
            content = "调用工具",
            toolCallId = "call-1",
            toolCallsJson = """[{"id":"call-1","name":"tap","argumentsJson":"{}"}]""",
            reasoningContent = "需要点击屏幕",
            messageId = "message-1",
        )

        val encoded = json.encodeToString(ConversationMessage.serializer(), message)
        val decoded = json.decodeFromString(ConversationMessage.serializer(), encoded)

        assertEquals(message, decoded)
        assertEquals("call-1", decoded.toolCallId)
        assertEquals(message.toolCallsJson, decoded.toolCallsJson)
    }

    /**
     * 模型配置往返保留思考开关与思考强度。
     */
    @Test
    fun modelConfigRoundTripKeepsReasoningFields() {
        val config = ModelConfig(
            baseUrl = "https://api.example.com/v1",
            apiKey = "key",
            model = "demo",
            systemPrompt = "系统提示",
            thinkingEnabled = true,
            reasoningEffort = ReasoningEffort.HIGH,
            reasoningCapabilities = ModelReasoningCapabilities(
                supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                defaultEffort = ReasoningEffort.LOW,
                canDisable = true,
            ),
        )

        val encoded = json.encodeToString(ModelConfig.serializer(), config)
        val decoded = json.decodeFromString(ModelConfig.serializer(), encoded)

        assertEquals(config, decoded)
        assertEquals(ReasoningEffort.HIGH, decoded.effectiveReasoningEffort)
        assertEquals(ReasoningEffort.LOW, decoded.reasoningCapabilities?.defaultEffort)
    }
}
