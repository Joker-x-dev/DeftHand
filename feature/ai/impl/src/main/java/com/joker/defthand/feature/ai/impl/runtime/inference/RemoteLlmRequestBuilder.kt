package com.joker.defthand.feature.ai.impl.runtime.inference

import com.joker.defthand.feature.ai.api.model.CloudModel
import com.joker.defthand.feature.ai.api.runtime.AiRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 云端推理请求构建。
 *
 * 按协议归一化请求地址与鉴权头，并把对话历史序列化为对应协议的报文结构；
 * 截图只附加到本轮最后一条用户消息，且仅在该云端模型声明支持图片时传入。
 *
 * @param json 请求序列化配置
 * @author Joker.X
 */
internal class RemoteLlmRequestBuilder(
    private val json: Json,
) {

    /**
     * 按协议归一化请求地址。
     *
     * OpenAI 兼容拼 `/chat/completions`；Anthropic 拼 `/v1/messages`；Gemini 用 `:streamGenerateContent`。
     *
     * @param cloud 云端模型配置
     * @return 完整请求地址
     * @author Joker.X
     */
    internal fun buildEndpoint(cloud: CloudModel): String {
        val base = cloud.baseUrl.trim().trimEnd('/')
        return when (cloud.format) {
            CloudModel.FORMAT_ANTHROPIC -> when {
                base.endsWith("/messages") -> base
                base.endsWith("/v1") -> "$base/messages"
                else -> "$base/v1/messages"
            }

            CloudModel.FORMAT_GEMINI -> {
                val versioned = if (base.endsWith("/v1beta") || base.endsWith("/v1")) base else "$base/v1beta"
                "$versioned/models/${cloud.model}:streamGenerateContent?alt=sse"
            }

            else -> when {
                base.endsWith("/chat/completions") -> base
                base.endsWith("/v1") -> "$base/chat/completions"
                else -> "$base/v1/chat/completions"
            }
        }
    }

    /**
     * 按协议设置鉴权头。
     *
     * @param builder 请求构建器
     * @param cloud 云端模型配置
     * @author Joker.X
     */
    internal fun applyAuth(builder: Request.Builder, cloud: CloudModel) {
        when (cloud.format) {
            CloudModel.FORMAT_ANTHROPIC -> {
                builder.header("x-api-key", cloud.apiKey)
                builder.header("anthropic-version", ANTHROPIC_VERSION)
            }

            CloudModel.FORMAT_GEMINI -> builder.header("x-goog-api-key", cloud.apiKey)
            else -> builder.header("Authorization", "Bearer ${cloud.apiKey}")
        }
    }

    /**
     * 按协议构建请求体。
     *
     * @param cloud 云端模型配置
     * @param messages 对话历史
     * @param imageBase64 可选截图
     * @return 请求体
     * @author Joker.X
     */
    internal fun buildBody(
        cloud: CloudModel,
        messages: List<AiMessage>,
        imageBase64: String?,
    ): RequestBody = when (cloud.format) {
        CloudModel.FORMAT_ANTHROPIC -> buildAnthropicBody(cloud, messages, imageBase64)
        CloudModel.FORMAT_GEMINI -> buildGeminiBody(cloud, messages, imageBase64)
        else -> buildOpenAiBody(cloud, messages, imageBase64)
    }

    /**
     * 构建 OpenAI 兼容请求体。
     *
     * @param cloud 云端模型配置
     * @param messages 对话历史
     * @param imageBase64 可选截图
     * @return 请求体
     * @author Joker.X
     */
    internal fun buildOpenAiBody(
        cloud: CloudModel,
        messages: List<AiMessage>,
        imageBase64: String?,
    ): RequestBody {
        val mapped = messages.mapIndexed { index, message ->
            val image = imageBase64.takeIf { index == messages.lastIndex && message.role == AiRole.User }
            ChatMessageDto(message.role.value, buildContent(message.content, image))
        }
        val request = ChatRequest(
            model = cloud.model,
            messages = mapped,
            stream = true,
            maxTokens = cloud.maxOutput.takeIf { it > 0 },
        )
        return json.encodeToString(ChatRequest.serializer(), request).toRequestBody(JSON_MEDIA_TYPE)
    }

    /**
     * 构建 Anthropic Messages 请求体。
     *
     * @param cloud 云端模型配置
     * @param messages 对话历史
     * @param imageBase64 可选截图
     * @return 请求体
     * @author Joker.X
     */
    internal fun buildAnthropicBody(
        cloud: CloudModel,
        messages: List<AiMessage>,
        imageBase64: String?,
    ): RequestBody {
        val system = messages.firstOrNull { it.role == AiRole.System }?.content
        val turns = messages.filter { it.role != AiRole.System }
        val contents = buildJsonArray {
            turns.forEachIndexed { index, message ->
                val isLastUser = index == turns.lastIndex && message.role == AiRole.User
                add(
                    buildJsonObject {
                        put("role", if (message.role == AiRole.Assistant) "assistant" else "user")
                        put("content", anthropicContent(message.content, imageBase64.takeIf { isLastUser }))
                    }
                )
            }
        }
        val body = buildJsonObject {
            put("model", cloud.model)
            put("max_tokens", cloud.maxOutput.takeIf { it > 0 } ?: DEFAULT_MAX_TOKENS)
            if (!system.isNullOrBlank()) put("system", system)
            put("messages", contents)
            put("stream", true)
        }
        return json.encodeToString(JsonObject.serializer(), body).toRequestBody(JSON_MEDIA_TYPE)
    }

    /**
     * 构建 Anthropic 消息内容。
     *
     * @param text 文本
     * @param imageBase64 可选截图
     * @return 无图时为字符串，有图时为内容块数组
     * @author Joker.X
     */
    internal fun anthropicContent(text: String, imageBase64: String?): JsonElement =
        if (imageBase64.isNullOrBlank()) {
            JsonPrimitive(text)
        } else {
            buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", text) })
                add(
                    buildJsonObject {
                        put("type", "image")
                        put(
                            "source",
                            buildJsonObject {
                                put("type", "base64")
                                put("media_type", "image/jpeg")
                                put("data", imageBase64)
                            },
                        )
                    }
                )
            }
        }

    /**
     * 构建 Gemini generateContent 请求体。
     *
     * @param cloud 云端模型配置
     * @param messages 对话历史
     * @param imageBase64 可选截图
     * @return 请求体
     * @author Joker.X
     */
    internal fun buildGeminiBody(
        cloud: CloudModel,
        messages: List<AiMessage>,
        imageBase64: String?,
    ): RequestBody {
        val system = messages.firstOrNull { it.role == AiRole.System }?.content
        val turns = messages.filter { it.role != AiRole.System }
        val contents = buildJsonArray {
            turns.forEachIndexed { index, message ->
                val isLastUser = index == turns.lastIndex && message.role == AiRole.User
                add(
                    buildJsonObject {
                        put("role", if (message.role == AiRole.Assistant) "model" else "user")
                        put("parts", geminiParts(message.content, imageBase64.takeIf { isLastUser }))
                    }
                )
            }
        }
        val body = buildJsonObject {
            if (!system.isNullOrBlank()) {
                put(
                    "system_instruction",
                    buildJsonObject {
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", system) }) })
                    },
                )
            }
            put("contents", contents)
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", 0.2)
                    if (cloud.maxOutput > 0) put("maxOutputTokens", cloud.maxOutput)
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), body).toRequestBody(JSON_MEDIA_TYPE)
    }

    /**
     * 构建 Gemini 内容部分。
     *
     * @param text 文本
     * @param imageBase64 可选截图
     * @return 部分数组
     * @author Joker.X
     */
    internal fun geminiParts(text: String, imageBase64: String?): JsonArray = buildJsonArray {
        add(buildJsonObject { put("text", text) })
        if (!imageBase64.isNullOrBlank()) {
            add(
                buildJsonObject {
                    put(
                        "inline_data",
                        buildJsonObject {
                            put("mime_type", "image/jpeg")
                            put("data", imageBase64)
                        },
                    )
                }
            )
        }
    }

    /**
     * 构建消息内容。
     *
     * 无截图时为纯文本；有截图时按 OpenAI 兼容的多模态格式，把文本与 `image_url`
     * （Base64 data URL）组成内容数组。
     *
     * @param text 文本内容
     * @param imageBase64 可选截图 Base64
     * @return 消息内容 JSON
     * @author Joker.X
     */
    internal fun buildContent(text: String, imageBase64: String?): JsonElement =
        if (imageBase64.isNullOrBlank()) {
            JsonPrimitive(text)
        } else {
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", text)
                    }
                )
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        put(
                            "image_url",
                            buildJsonObject { put("url", "data:image/jpeg;base64,$imageBase64") },
                        )
                    }
                )
            }
        }

    private companion object {
        /** JSON 请求媒体类型。 */
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Anthropic API 版本。 */
        const val ANTHROPIC_VERSION = "2023-06-01"

        /** 默认最大输出 token。 */
        const val DEFAULT_MAX_TOKENS = 4096
    }
}
