package com.joker.defthand.feature.ai.api.model.agent

/**
 * 模型请求的线协议。
 *
 * 与服务商品牌、凭据及内置身份解耦：同一品牌可按端点形态切换到不同线协议，单模型协议覆写也以
 * 线协议为单位生效。持久化仍保存协议族与端点形态，由 [fromStorage] 归一到本枚举。
 */
enum class ApiProtocol(
    val wireId: String,
    val runtimeProviderType: String,
    val openAiEndpointMode: String = OpenAiEndpointMode.CHAT_COMPLETIONS,
    val geminiEndpointMode: String = GeminiEndpointMode.AI_STUDIO,
    val displayName: String,
    val placeholderBaseUrl: String,
) {
    /** Anthropic Messages。 */
    ANTHROPIC_MESSAGES(
        wireId = "anthropic_messages",
        runtimeProviderType = ProviderTypes.ANTHROPIC,
        displayName = "Anthropic Messages",
        placeholderBaseUrl = "https://api.example.com/v1",
    ),

    /** OpenAI Responses。 */
    OPENAI_RESPONSES(
        wireId = "openai_responses",
        runtimeProviderType = ProviderTypes.OPENAI_COMPATIBLE,
        openAiEndpointMode = OpenAiEndpointMode.RESPONSES,
        displayName = "OpenAI Responses",
        placeholderBaseUrl = "https://api.example.com/v1",
    ),

    /** OpenAI Chat Completions。 */
    OPENAI_CHAT_COMPLETIONS(
        wireId = "openai_chat_completions",
        runtimeProviderType = ProviderTypes.OPENAI_COMPATIBLE,
        displayName = "OpenAI Chat Completions",
        placeholderBaseUrl = "https://api.example.com/v1",
    ),

    /** Gemini Interactions。 */
    GEMINI_INTERACTIONS(
        wireId = "gemini_interactions",
        runtimeProviderType = ProviderTypes.GEMINI,
        geminiEndpointMode = GeminiEndpointMode.AI_STUDIO,
        displayName = "Gemini Interactions",
        placeholderBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),

    /** Gemini GenerateContent。 */
    GEMINI_GENERATE_CONTENT(
        wireId = "gemini_generate_content",
        runtimeProviderType = ProviderTypes.GEMINI,
        geminiEndpointMode = GeminiEndpointMode.GENERATE_CONTENT,
        displayName = "Gemini GenerateContent",
        placeholderBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),

    /** Google Cloud Vertex AI GenerateContent。 */
    GEMINI_VERTEX_AI(
        wireId = "gemini_vertex_ai",
        runtimeProviderType = ProviderTypes.GEMINI,
        geminiEndpointMode = GeminiEndpointMode.VERTEX_AI,
        displayName = "Google Cloud Vertex AI",
        placeholderBaseUrl = "https://aiplatform.googleapis.com/v1beta1",
    ),
    ;

    /** 是否属于 OpenAI 协议族。 */
    val isOpenAi: Boolean
        get() = this == OPENAI_RESPONSES || this == OPENAI_CHAT_COMPLETIONS

    /** 是否属于 Anthropic Messages 协议。 */
    val isAnthropic: Boolean
        get() = this == ANTHROPIC_MESSAGES

    /** 是否属于 Gemini 协议族。 */
    val isGemini: Boolean
        get() = this == GEMINI_INTERACTIONS || this == GEMINI_GENERATE_CONTENT || this == GEMINI_VERTEX_AI

    /** 是否为 Vertex AI 端点。 */
    val isVertexAi: Boolean
        get() = this == GEMINI_VERTEX_AI

    /** 是否支持服务商托管的联网搜索。 */
    val supportsHostedWebSearch: Boolean
        get() = this == OPENAI_RESPONSES || this == GEMINI_INTERACTIONS

    companion object {
        /** 跨厂商通用的三大协议，主流协议在前。 */
        val UNIVERSAL: List<ApiProtocol> = listOf(
            ANTHROPIC_MESSAGES,
            OPENAI_RESPONSES,
            OPENAI_CHAT_COMPLETIONS,
        )

        /** Gemini 专属协议族。 */
        val GEMINI: List<ApiProtocol> = listOf(
            GEMINI_INTERACTIONS,
            GEMINI_GENERATE_CONTENT,
            GEMINI_VERTEX_AI,
        )

        /** 单模型级协议覆写与多协议网关分流开放的无状态标准协议。 */
        val MODEL_OVERRIDABLE: List<ApiProtocol> = UNIVERSAL + GEMINI_GENERATE_CONTENT

        /**
         * 按线协议标识反查协议。
         *
         * @param value 线协议标识，大小写不敏感
         * @return 匹配的协议，空值或未识别时为 null
         */
        fun fromWire(value: String?): ApiProtocol? {
            val normalized = value?.trim()?.lowercase().orEmpty()
            if (normalized.isEmpty()) return null
            return entries.firstOrNull { it.wireId == normalized }
        }

        /**
         * 规范化单模型协议覆写取值。
         *
         * @param value 线协议标识
         * @return 属于可覆写协议的枚举值，其余为 null
         */
        fun normalizeOverride(value: String?): ApiProtocol? =
            fromWire(value)?.takeIf { it in MODEL_OVERRIDABLE }

        /**
         * 由持久化协议族与端点形态解析线协议。
         *
         * @param providerType 协议族
         * @param openAiEndpointMode OpenAI 端点形态
         * @param geminiEndpointMode Gemini 端点形态
         * @return 线协议
         */
        fun fromStorage(
            providerType: String,
            openAiEndpointMode: String = OpenAiEndpointMode.CHAT_COMPLETIONS,
            geminiEndpointMode: String = GeminiEndpointMode.AI_STUDIO,
        ): ApiProtocol = when (providerType) {
            ProviderTypes.ANTHROPIC -> ANTHROPIC_MESSAGES
            ProviderTypes.GEMINI -> when (GeminiEndpointMode.normalize(geminiEndpointMode)) {
                GeminiEndpointMode.VERTEX_AI -> GEMINI_VERTEX_AI
                GeminiEndpointMode.GENERATE_CONTENT -> GEMINI_GENERATE_CONTENT
                else -> GEMINI_INTERACTIONS
            }
            else -> if (openAiEndpointMode == OpenAiEndpointMode.RESPONSES) OPENAI_RESPONSES else OPENAI_CHAT_COMPLETIONS
        }
    }
}

/**
 * 订阅账号认证绑定的官方连接配置。
 *
 * 订阅凭据与官方服务地址绑定，用户配置不能改变其发送目标或计费通道。
 */
enum class ProviderConnectionProfile(
    val authMode: String,
    val baseUrl: String,
    val endpointMode: String,
    val sourceType: String,
) {
    /** OpenAI ChatGPT Codex 订阅。 */
    OPENAI_CODEX(
        ProviderAuthModes.OPENAI_CHATGPT,
        "https://chatgpt.com/backend-api/codex",
        OpenAiEndpointMode.RESPONSES,
        ProviderSourceTypes.OPENAI,
    ),

    /** xAI Grok 订阅。 */
    XAI_GROK(
        ProviderAuthModes.XAI_GROK,
        "https://cli-chat-proxy.grok.com/v1",
        OpenAiEndpointMode.RESPONSES,
        ProviderSourceTypes.XAI,
    ),
    ;

    /** 订阅通道固定使用 OpenAI 兼容协议族。 */
    val providerType: String get() = ProviderTypes.OPENAI_COMPATIBLE

    /** 模型列表地址。 */
    val modelsUrl: String get() = "$baseUrl/models"

    /** 推理请求地址。 */
    val inferenceUrl: String get() = "$baseUrl/responses"

    companion object {
        /**
         * 按认证方式取订阅连接配置。
         *
         * @param authMode 认证方式
         * @return API Key 或未知方式为 null
         */
        fun forAuthMode(authMode: String): ProviderConnectionProfile? = when (authMode) {
            ProviderAuthModes.API_KEY -> null
            ProviderAuthModes.OPENAI_CHATGPT -> OPENAI_CODEX
            ProviderAuthModes.XAI_GROK -> XAI_GROK
            else -> null
        }
    }
}
