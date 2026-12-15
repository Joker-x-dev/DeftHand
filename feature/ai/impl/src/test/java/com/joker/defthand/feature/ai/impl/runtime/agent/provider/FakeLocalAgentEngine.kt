package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.runtime.AiMessage
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.impl.runtime.local.LocalAgentEngine
import com.joker.defthand.feature.ai.impl.runtime.local.LocalNativeTool
import com.joker.defthand.feature.ai.impl.runtime.local.LocalToolCall

/**
 * 端侧引擎替身。
 *
 * 记录 Provider 层实际传给引擎的历史、截图、思考开关与调用次数，返回预置结果，使消息投影与能力降级
 * 测试不加载真实模型文件；需要验证流式时通过 [deltas] 预置增量序列。
 *
 * @param response 推理返回值
 * @param preloadResult 预加载返回值
 * @author Joker.X
 */
internal class FakeLocalAgentEngine(
    var response: AiResponse = AiResponse.Success("端侧回复"),
    var preloadResult: Boolean = true,
) : LocalAgentEngine {

    /** 预加载调用次数。 */
    var preloadCount: Int = 0

    /** 释放调用次数。 */
    var releaseCount: Int = 0

    /** 推理调用次数。 */
    var chatCount: Int = 0

    /** 取消调用次数。 */
    var cancelCount: Int = 0

    /** 最近一次推理收到的对话历史。 */
    var lastMessages: List<AiMessage> = emptyList()

    /** 最近一次推理收到的截图。 */
    var lastImageBase64: String? = null

    /** 最近一次推理收到的思考开关覆盖值。 */
    var lastEnableThinking: Boolean? = null

    /** 最近一次推理收到的取消令牌。 */
    var lastCancelToken: Any? = null

    /** 最近一次取消传入的令牌。 */
    var lastCancelledToken: Any? = null

    /** 最近一次推理收到的原生工具声明。 */
    var lastNativeTools: List<LocalNativeTool> = emptyList()

    /** 最近一次推理是否允许引擎自动执行工具。 */
    var lastAutomaticToolCalling: Boolean = true

    /** 最近一次原生工具使用的输入语言模型。 */
    var lastNativeToolCaller: ((List<LocalToolCall>) -> Unit)? = null

    /** 推理过程中需要分片回调的增量（正文 to 思考）。 */
    var deltas: List<Pair<String, String>> = emptyList()

    /** 按调用顺序消费的响应队列；为空时返回 [response]。 */
    val responseQueue: ArrayDeque<AiResponse> = ArrayDeque()

    /** 预加载并返回可用状态。 */
    override suspend fun preload(): Boolean {
        preloadCount += 1
        return preloadResult
    }

    /** 记录释放调用。 */
    override suspend fun release() {
        releaseCount += 1
    }

    /** 记录推理入参、回放预置增量并返回预置结果。 */
    override suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean?,
        cancelToken: Any?,
        isCancelled: () -> Boolean,
    ): AiResponse {
        chatCount += 1
        lastMessages = messages
        lastImageBase64 = imageBase64
        lastEnableThinking = enableThinking
        lastCancelToken = cancelToken
        deltas.forEach { (content, reasoning) -> onDelta?.invoke(content, reasoning) }
        return if (responseQueue.isNotEmpty()) responseQueue.removeFirst() else response
    }

    /** 记录原生工具声明并回放预置增量，返回预置结果。 */
    override suspend fun chatWithNativeTools(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean?,
        cancelToken: Any?,
        isCancelled: () -> Boolean,
        nativeTools: List<LocalNativeTool>,
        automaticToolCalling: Boolean,
        onNativeToolCalls: ((List<LocalToolCall>) -> Unit)?,
    ): AiResponse {
        chatCount += 1
        lastMessages = messages
        lastImageBase64 = imageBase64
        lastEnableThinking = enableThinking
        lastCancelToken = cancelToken
        lastNativeTools = nativeTools
        lastAutomaticToolCalling = automaticToolCalling
        lastNativeToolCaller = onNativeToolCalls
        deltas.forEach { (content, reasoning) -> onDelta?.invoke(content, reasoning) }
        return if (responseQueue.isNotEmpty()) responseQueue.removeFirst() else response
    }

    /** 记录取消调用。 */
    override fun cancel(token: Any?) {
        cancelCount += 1
        lastCancelledToken = token
    }
}
