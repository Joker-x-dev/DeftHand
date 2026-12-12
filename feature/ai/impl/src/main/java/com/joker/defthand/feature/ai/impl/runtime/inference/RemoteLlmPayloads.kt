package com.joker.defthand.feature.ai.impl.runtime.inference

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 云端推理协议的请求与响应载荷。
 *
 * 覆盖 OpenAI 兼容的对话补全请求体、流式增量分片与非流式响应体；字段名与服务端协议一致，
 * 未知字段由解析配置忽略。
 *
 * @author Joker.X
 */

/**
 * SSE 增量分片。
 *
 * @param choices 候选增量
 * @author Joker.X
 */
@Serializable
internal data class StreamChunk(
    val choices: List<StreamChoice> = emptyList(),
)

/**
 * SSE 单个候选增量。
 *
 * @param delta 增量内容
 * @param message 部分服务端在流中返回完整消息
 * @author Joker.X
 */
@Serializable
internal data class StreamChoice(
    val delta: StreamDelta? = null,
    val message: ChatResponseMessage? = null,
)

/**
 * SSE 增量字段。
 *
 * @param content 正文增量
 * @param reasoningContent 思考增量，部分推理模型把思考放在该字段
 * @param reasoning 思考增量的另一种写法，OpenAI 兼容的聚合服务常见
 * @author Joker.X
 */
@Serializable
internal data class StreamDelta(
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("reasoning") val reasoning: String? = null,
)

/**
 * 对话补全请求体。
 *
 * 不发送 max_tokens，由服务端按模型默认上限处理，避免思考模型被截断导致最终内容为空。
 *
 * @param model 模型名
 * @param messages 消息列表
 * @author Joker.X
 */
@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessageDto>,
    val temperature: Double = 0.2,
    val stream: Boolean = false,
    @SerialName("max_tokens") val maxTokens: Int? = null,
)

/**
 * 请求消息体。
 *
 * @param role 角色名
 * @param content 文本内容
 * @author Joker.X
 */
@Serializable
internal data class ChatMessageDto(
    val role: String,
    val content: JsonElement,
)

/**
 * 对话补全响应体。
 *
 * @param choices 候选结果
 * @author Joker.X
 */
@Serializable
internal data class ChatResponse(
    val choices: List<ChatChoice> = emptyList(),
)

/**
 * 单个候选结果。
 *
 * @param message 返回消息
 * @author Joker.X
 */
@Serializable
internal data class ChatChoice(
    val message: ChatResponseMessage? = null,
)

/**
 * 返回消息体。
 *
 * @param role 角色名
 * @param content 文本内容
 * @param reasoningContent 推理内容，部分推理模型把思考放在该字段
 * @author Joker.X
 */
@Serializable
internal data class ChatResponseMessage(
    val role: String? = null,
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
)