package com.joker.defthand.feature.ai.api.model.agent

/**
 * Provider 请求端点形态。
 *
 * @author Joker.X
 */
enum class AgentEndpointKind {

    /** OpenAI Chat Completions 端点。 */
    CHAT_COMPLETIONS,

    /** OpenAI Responses 端点。 */
    RESPONSES,

    /** Anthropic Messages 端点。 */
    ANTHROPIC_MESSAGES,

    /** Gemini Interactions 端点。 */
    GEMINI_INTERACTIONS,

    /** Gemini GenerateContent 端点。 */
    GEMINI_GENERATE_CONTENT,

    /** Vertex AI GenerateContent 端点。 */
    GEMINI_VERTEX_AI,

    /** 端侧 LiteRT-LM 引擎，不经网络端点。 */
    LOCAL,
}
