package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Gemini GenerateContent 协议实现。
 *
 * 覆盖 AI Studio 的 streamGenerateContent 与 Vertex AI 的流式端点：AI Studio 以 x-goog-api-key
 * 认证，Vertex AI 按项目与地域解析官方主机后同样通过 API Key 发送。请求体由
 * [GeminiGenerateContentRequest] 构造，响应由 [GeminiGenerateContentStream] 解析为重放原生部件。
 *
 * @param agentHttpClient 模型请求客户端
 */
@Singleton
internal class GeminiGenerateContentProvider @Inject constructor(
    private val agentHttpClient: AgentHttpClient,
) : AgentProviderClient {

    /** 协议类型。 */
    override val providerType: String = ProviderTypes.GEMINI

    /** 协议能力声明，按当前端点形态区分 GenerateContent 与 Vertex AI。 */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.GEMINI_GENERATE_CONTENT,
        streamingText = true,
        streamingToolCalls = true,
        imageInput = true,
        toolResultImages = true,
        strictTools = false,
        parallelToolCalls = true,
    )

    /**
     * 执行一次 GenerateContent 请求。
     *
     * @param request 协议无关的模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 归一化后的模型响应
     */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        val config = request.effectiveConfig
        val url = when (config.apiProtocol) {
            ApiProtocol.GEMINI_VERTEX_AI -> ProviderUrls.vertexStreamGenerateContentUrl(
                baseUrl = config.baseUrl,
                model = config.model,
                project = config.vertexProject,
                location = config.vertexLocation,
            )
            else -> ProviderUrls.geminiStreamGenerateContentUrl(config.baseUrl, config.model)
        }
        val headers = Headers.Builder().apply {
            add("Accept", "text/event-stream")
            add("Content-Type", JSON_MEDIA_TYPE_HEADER)
            if (config.apiKey.isNotBlank()) add("x-goog-api-key", config.apiKey)
            ProviderRequestHeaders.mergeInto(
                this,
                config.baseUrl,
                config.customHeaders,
                request.sessionId,
                authMode = config.authMode,
                model = config.model,
            )
        }.build()
        val payload = buildRequestJson(config, request.messages, request.effectiveTools, request.purpose)
        val httpRequest = Request.Builder()
            .url(url)
            .headers(headers)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        runControl.throwIfCancelled()
        onEvent(ProviderEvent.RequestStarted)
        val call = agentHttpClient.modelClient(request.purpose).newCall(httpRequest)
        try {
            call.execute().use { response ->
                runControl.throwIfCancelled()
                onEvent(ProviderEvent.ResponseHeaders(response.code))
                if (!response.isSuccessful) {
                    throw AgentModelFailure.http(
                        response.code,
                        response.peekBody(MAX_ERROR_BODY_BYTES).string(),
                        includeParameterDetails = true,
                    )
                }
                val assistant = GeminiGenerateContentStream(onEvent = onEvent).read(response.body.byteStream(), runControl)
                onEvent(ProviderEvent.Completed(assistant.stringValue("finish_reason")))
                return ProviderResponse(assistant)
            }
        } catch (failure: Exception) {
            runControl.throwIfCancelled()
            throw failure
        }
    }

    /**
     * 构造 GenerateContent 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     */
    internal fun buildRequestJson(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject = GeminiGenerateContentRequest.build(config, messages, tools, purpose)

    private companion object {
        /** 错误响应体最多读取字节数。 */
        const val MAX_ERROR_BODY_BYTES = 16_384L

        /** JSON 请求内容类型。 */
        const val JSON_MEDIA_TYPE_HEADER = "application/json; charset=utf-8"

        /** 请求体媒体类型。 */
        val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_HEADER.toMediaType()
    }
}
