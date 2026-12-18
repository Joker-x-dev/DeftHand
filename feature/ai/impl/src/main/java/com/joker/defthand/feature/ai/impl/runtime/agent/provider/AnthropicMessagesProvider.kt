package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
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
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Anthropic Messages 协议实现。
 *
 * 以 x-api-key 与 anthropic-version 请求头接入，请求体由 [AnthropicMessagesRequest] 构造，
 * 响应流由 [AnthropicMessagesStream] 解析。签名块与原始内容块附加在助手消息上，
 * 供同一运行内的工具回合原样回放，保证思考模式下的工具调用链完整。
 *
 * @param agentHttpClient 模型请求客户端
 * @author Joker.X
 */
@Singleton
internal class AnthropicMessagesProvider @Inject constructor(
    private val agentHttpClient: AgentHttpClient,
) : AgentProviderClient {

    /** 协议类型。 */
    override val providerType: String = ProviderTypes.ANTHROPIC

    /** 协议能力声明。 */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.ANTHROPIC_MESSAGES,
        streamingText = true,
        streamingToolCalls = true,
        imageInput = true,
        toolResultImages = false,
        strictTools = false,
        parallelToolCalls = false,
    )

    /**
     * 执行一次 Messages 请求。
     *
     * @param request 协议无关的模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 已定稿的助手消息响应
     * @throws AgentModelFailure 服务商返回错误或流未正常结束时
     * @author Joker.X
     */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        val config = request.effectiveConfig
        val headers = Headers.Builder()
            .add("Content-Type", JSON_MEDIA_TYPE_HEADER)
            .add("Accept", "text/event-stream")
            .add("anthropic-version", config.anthropicVersion)
            .apply {
                if (config.apiKey.isNotBlank()) {
                    add("x-api-key", config.apiKey)
                }
            }
            .also {
                ProviderRequestHeaders.mergeInto(
                    it,
                    config.baseUrl,
                    config.customHeaders,
                    request.sessionId,
                    authMode = config.authMode,
                    model = config.model,
                )
            }
            .build()
        val requestJson = buildRequestJson(
            config = config,
            messages = request.messages,
            tools = request.effectiveTools,
            purpose = request.purpose,
        )
        val httpRequest = Request.Builder()
            .url(ProviderUrls.anthropicMessagesUrl(config.baseUrl))
            .headers(headers)
            .post(requestJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runControl.throwIfCancelled()
        onEvent(ProviderEvent.RequestStarted)
        val client = agentHttpClient.modelClient(request.purpose)
        return client.newCall(httpRequest).execute().use { response ->
            onEvent(ProviderEvent.ResponseHeaders(response.code))
            runControl.throwIfCancelled()
            if (!response.isSuccessful) {
                throw AgentModelFailure.http(
                    response.code,
                    response.peekBody(MAX_ERROR_BODY_BYTES).string(),
                )
            }
            val assistantMessage = AnthropicMessagesStream(onEvent)
                .read(response.body.byteStream(), runControl)
            onEvent(ProviderEvent.Completed(assistantMessage.stringValue("finish_reason")))
            ProviderResponse(assistantMessage)
        }
    }

    /**
     * 构造 Messages 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     * @author Joker.X
     */
    internal fun buildRequestJson(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject = AnthropicMessagesRequest.build(config, messages, tools, purpose)

    private companion object {

        /** 错误响应体最多读取字节数。 */
        const val MAX_ERROR_BODY_BYTES = 16_384L

        /** JSON 请求内容类型。 */
        const val JSON_MEDIA_TYPE_HEADER = "application/json; charset=utf-8"

        /** 请求体媒体类型。 */
        val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_HEADER.toMediaType()
    }
}
