package com.joker.defthand.feature.ai.impl.runtime.local

import com.joker.defthand.feature.ai.api.runtime.AiResponse
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 端侧引擎的 Agent 访问实现。
 *
 * 把 [LocalAgentEngine] 契约转发到单例 [LocalLlmEngine]，使 Provider 层与单元测试不直接依赖
 * LiteRT-LM 引擎类；引擎实例由 Hilt 单例持有，跨请求复用。
 *
 * @param localLlmEngine 端侧推理引擎
 * @author Joker.X
 */
@Singleton
internal class LocalLlmAgentEngine @Inject constructor(
    private val localLlmEngine: LocalLlmEngine,
) : LocalAgentEngine {

    /**
     * 预加载端侧引擎。
     *
     * @return 引擎可用时为 true
     * @author Joker.X
     */
    override suspend fun preload(): Boolean = localLlmEngine.preload()

    /**
     * 释放已加载的端侧引擎。
     *
     * @author Joker.X
     */
    override suspend fun release() {
        localLlmEngine.release()
    }

    /**
     * 执行一轮端侧推理。
     *
     * @param messages 对话历史
     * @param imageBase64 本轮截图（Base64 JPEG）
     * @param onDelta 增量回调
     * @param enableThinking 思考开关覆盖值
     * @param cancelToken 取消令牌
     * @param isCancelled 取消状态查询
     * @return 推理结果
     * @author Joker.X
     */
    override suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean?,
        cancelToken: Any?,
        isCancelled: () -> Boolean,
    ): AiResponse = localLlmEngine.chatWithThinking(
        messages = messages,
        imageBase64 = imageBase64,
        onDelta = onDelta,
        enableThinking = enableThinking,
        cancelToken = cancelToken,
        isCancelled = isCancelled,
    )

    /**
     * 使用原生工具声明执行一轮端侧推理。
     *
     * @param messages 对话历史
     * @param imageBase64 本轮截图（Base64 JPEG）
     * @param onDelta 增量回调
     * @param enableThinking 思考开关覆盖值
     * @param cancelToken 取消令牌
     * @param isCancelled 取消状态查询
     * @param nativeTools 原生工具声明
     * @param automaticToolCalling 是否由引擎自动执行工具
     * @param onNativeToolCalls 引擎解析出的原生工具调用回调
     * @return 推理结果
     * @author Joker.X
     */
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
    ): AiResponse = localLlmEngine.chatWithThinking(
        messages = messages,
        imageBase64 = imageBase64,
        onDelta = onDelta,
        enableThinking = enableThinking,
        cancelToken = cancelToken,
        isCancelled = isCancelled,
        nativeTools = nativeTools,
        automaticToolCalling = automaticToolCalling,
        onNativeToolCalls = onNativeToolCalls,
    )

    /**
     * 中止与令牌匹配的生成。
     *
     * @param token 取消令牌
     * @author Joker.X
     */
    override fun cancel(token: Any?) {
        localLlmEngine.cancel(token)
    }
}
