package com.joker.defthand.feature.ai.impl.runtime.inference

import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.api.model.CloudModel
import com.joker.defthand.feature.ai.api.repository.CloudModelStoreRepository
import com.joker.defthand.core.network.annotation.ExternalApi
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiUsage
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 云端推理引擎。
 *
 * 支持三种接口协议：OpenAI 兼容、Anthropic Messages、Gemini generateContent；
 * 每次调用从 [AiSettingsState] 读取当前配置，按 [CloudModel.format] 选择端点、鉴权与报文结构。
 *
 * 报文构建交由 [RemoteLlmRequestBuilder]，流式与非流式响应解析交由 [RemoteLlmStreamParser]；
 * 本类只负责请求生命周期、空返回重试与结果归一化。
 *
 * @param settingsState AI 设置状态
 * @param cloudModelStoreRepository 云端模型仓库
 * @param externalOkHttpClient 外部端点共享客户端，仅用于派生推理客户端
 * @author Joker.X
 */
@Singleton
class RemoteLlmEngine @Inject constructor(
    private val settingsState: AiSettingsState,
    private val cloudModelStoreRepository: CloudModelStoreRepository,
    @ExternalApi externalOkHttpClient: OkHttpClient,
) : AiInferenceEngine {

    /** 请求序列化配置。 */
    private val json = Json { ignoreUnknownKeys = true }

    /** 请求构建器。 */
    private val requestBuilder = RemoteLlmRequestBuilder(json)

    /** 响应解析器。 */
    private val parser = RemoteLlmStreamParser(json)

    /**
     * 推理请求客户端。
     *
     * 流式响应按分片到达，读取超时用于中断长时间无数据的连接，因此比外部端点默认值更宽松；
     * 连接池、调度器与日志拦截器复用外部端点共享客户端，不再新建客户端。
     */
    private val client: OkHttpClient = externalOkHttpClient.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * 执行一轮云端推理。
     *
     * @param messages 对话历史
     * @return 推理结果
     * @author Joker.X
     */
    override suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
    ): AiResponse =
        withContext(Dispatchers.IO) {
            val settings = settingsState.uiState.value
            val cloud = cloudModelStoreRepository.activeModel(settings.selectedCloudModelId)
            if (cloud == null || !cloud.ready) {
                return@withContext AiResponse.Failure("云端模型未配置完整")
            }
            // 截图只附加到本轮最后一条用户消息，且仅在该云端模型声明支持图片时发送。
            val visionImage = imageBase64.takeIf { !it.isNullOrBlank() && cloud.supportVision }
            val protocol = cloud.format
            val body = requestBuilder.buildBody(cloud, messages, visionImage)
            val builder = Request.Builder()
                .url(requestBuilder.buildEndpoint(cloud))
                .header("Content-Type", "application/json")
            requestBuilder.applyAuth(builder, cloud)
            val httpRequest = builder.post(body).build()
            // 空返回多为服务端瞬时波动或思考模型输出截断，重试若干次再判定失败，
            // 避免单次空响应中断整个任务。
            var attempt = 0
            val startNanos = System.nanoTime()
            var outcome = performStream(httpRequest, protocol, onDelta)
            while (outcome is RemoteLlmOutcome.Empty && attempt < EMPTY_RETRY) {
                attempt++
                outcome = performStream(httpRequest, protocol, onDelta)
            }
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
        when (outcome) {
            is RemoteLlmOutcome.Ok -> {
                AiResponse.Success(outcome.content)
            }

            is RemoteLlmOutcome.Empty -> {
                AiResponse.Empty(outcome.detail)
            }

            is RemoteLlmOutcome.Error -> {
                AiResponse.Failure(outcome.message)
            }
        }
    }

    /**
     * 执行一次云端对话请求（流式）。
     *
     * 解析 SSE 增量并累积正文；服务端忽略 `stream` 返回普通 JSON 时按 JSON 兜底解析。
     * 把「网络错误」与「内容为空」分开返回，便于上层只对空返回做重试。
     *
     * @param httpRequest 已构建的请求
     * @param protocol 接口协议
     * @return 单次请求结果
     * @author Joker.X
     */
    private fun performStream(
        httpRequest: Request,
        protocol: String,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
    ): RemoteLlmOutcome = runCatching {
        client.newCall(httpRequest).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful) {
                val text = body?.string().orEmpty()
                return RemoteLlmOutcome.Error("HTTP ${response.code}: ${text.take(200)}")
            }
            val source = body?.source()
                ?: return RemoteLlmOutcome.Error("响应体为空")
            val contentType = response.header("Content-Type").orEmpty()
            val streaming = contentType.contains("event-stream", ignoreCase = true) ||
                contentType.contains("stream", ignoreCase = true)
            if (!streaming) {
                // 服务端未走流式：按普通 JSON 解析。
                return parser.parseBody(source.readString(Charsets.UTF_8), protocol)
            }
            readStream(source, protocol, onDelta)
        }
    }.getOrElse { error ->
        RemoteLlmOutcome.Error(error.message ?: "云端推理异常")
    }

    /**
     * 读取 SSE 流并累积正文。
     *
     * @param source 响应数据源
     * @param protocol 接口协议
     * @return 单次请求结果
     * @author Joker.X
     */
    private fun readStream(
        source: okio.BufferedSource,
        protocol: String,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
    ): RemoteLlmOutcome {
        val content = StringBuilder()
        val reasoning = StringBuilder()
        val raw = StringBuilder()
        // usage 分散在流尾的独立数据块里，逐块解析后取最后一次上报值。
        var usage: AiUsage? = null
        var firstTokenMs = -1L
        val startNanos = System.nanoTime()
        while (true) {
            val line = source.readUtf8Line() ?: break
            if (line.isBlank()) continue
            raw.append(line)
            if (!line.startsWith(DATA_PREFIX)) continue
            val data = line.removePrefix(DATA_PREFIX).trim()
            if (data == DONE_TOKEN) break
            usage = parser.extractUsage(protocol, data) ?: usage
            val (piece, think) = extractDelta(protocol, data)
            if (firstTokenMs < 0 && (!piece.isNullOrEmpty() || !think.isNullOrEmpty())) {
                firstTokenMs = (System.nanoTime() - startNanos) / 1_000_000L
            }
            if (!piece.isNullOrEmpty()) {
                content.append(piece)
                // 逐段交出去，界面据此边收边画；失败由调用方决定是否忽略
                runCatching { onDelta?.invoke(piece, "") }
            }
            if (!think.isNullOrEmpty()) {
                reasoning.append(think)
                runCatching { onDelta?.invoke("", think) }
            }
        }
        if (content.isNotBlank()) return RemoteLlmOutcome.Ok(content.toString(), usage)
        // 正文为空：思考模型可能把内容留在 reasoning，先尝试从思考里抢救动作 JSON。
        val salvaged = ACTION_JSON_REGEX.find(reasoning)?.value
        return when {
            salvaged != null -> RemoteLlmOutcome.Ok(salvaged, usage)
            reasoning.isNotBlank() -> RemoteLlmOutcome.Empty(
                "模型只返回了思考内容，最终输出为空：请调大输出长度或更换非思考模型"
            )

            else -> RemoteLlmOutcome.Empty("模型返回内容为空：${raw.take(120)}")
        }
    }

    /**
     * 从一行 SSE 数据中提取增量正文与思考。
     *
     * @param protocol 接口协议
     * @param data 数据行内容（已去除 `data:` 前缀）
     * @return 正文增量与思考增量
     * @author Joker.X
     */
    private fun extractDelta(protocol: String, data: String): Pair<String?, String?> = when (protocol) {
        CloudModel.FORMAT_ANTHROPIC -> parser.extractAnthropicDelta(data)
        CloudModel.FORMAT_GEMINI -> parser.extractGeminiText(data) to null
        else -> parser.extractOpenAiDelta(data)
    }

    private companion object {
        /** SSE 数据行前缀。 */
        const val DATA_PREFIX = "data:"

        /** SSE 结束标记。 */
        const val DONE_TOKEN = "[DONE]"

        /** 内容为空时的重试次数。 */
        const val EMPTY_RETRY = 2
    }
}
