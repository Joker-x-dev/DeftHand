package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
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
 * Gemini Interactions 协议实现。
 *
 * 以 x-goog-api-key 请求头接入，请求体由 [GeminiInteractionsRequest] 构造，响应流由
 * [GeminiInteractionsStream] 解析。原生步骤与签名附加在助手消息上，供同一运行内的工具回合
 * 原样回放；上一轮留待展示的搜索建议随本轮请求一起带入解析器。
 *
 * 参数错误会附带服务端字段诊断，便于用户定位模型配置问题。
 *
 * @param agentHttpClient 模型请求客户端
 * @author Joker.X
 */
@Singleton
internal class GeminiInteractionsProvider @Inject constructor(
    private val agentHttpClient: AgentHttpClient,
) : AgentProviderClient {

    /** 协议类型。 */
    override val providerType: String = ProviderTypes.GEMINI

    /** 协议能力声明。 */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.GEMINI_INTERACTIONS,
        streamingText = true,
        streamingToolCalls = true,
        imageInput = true,
        toolResultImages = false,
        strictTools = false,
        parallelToolCalls = true,
    )

    /**
     * 执行一次 Interactions 请求。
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
            .apply {
                if (config.apiKey.isNotBlank()) {
                    add("x-goog-api-key", config.apiKey)
                }
                ProviderRequestHeaders.mergeInto(
                    this,
                    config.baseUrl,
                    config.customHeaders,
                    request.sessionId,
                    authMode = config.authMode,
                    model = config.model,
                )
                set("Content-Type", JSON_MEDIA_TYPE_HEADER)
                set("Accept", "text/event-stream")
            }
            .build()
        val requestJson = buildRequestJson(
            config = config,
            messages = request.messages,
            tools = request.effectiveTools,
            purpose = request.purpose,
        )
        val httpRequest = Request.Builder()
            .url(ProviderUrls.geminiInteractionsUrl(config.baseUrl))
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
                    includeParameterDetails = true,
                )
            }
            val previousAssistant = request.messages.lastOrNull { element ->
                (element as? JsonObject)?.stringValue("role") == AgentMessageRoles.ASSISTANT
            } as? JsonObject
            val assistantMessage = GeminiInteractionsStream(
                onEvent = onEvent,
                pendingSuggestions = ProviderEphemeralState
                    .geminiPendingSuggestions(previousAssistant),
            ).read(response.body.byteStream(), runControl)
            onEvent(ProviderEvent.Completed(assistantMessage.stringValue("finish_reason")))
            ProviderResponse(assistantMessage)
        }
    }

    /**
     * 构造 Interactions 请求体。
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
    ): JsonObject = GeminiInteractionsRequest.build(config, messages, tools, purpose)

    private companion object {

        /** 错误响应体最多读取字节数。 */
        const val MAX_ERROR_BODY_BYTES = 16_384L

        /** JSON 请求内容类型。 */
        const val JSON_MEDIA_TYPE_HEADER = "application/json; charset=utf-8"

        /** 请求体媒体类型。 */
        val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_HEADER.toMediaType()
    }
}
