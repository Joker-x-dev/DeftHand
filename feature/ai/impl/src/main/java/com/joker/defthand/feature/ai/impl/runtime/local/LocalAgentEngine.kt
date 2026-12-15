package com.joker.defthand.feature.ai.impl.runtime.local

import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 端侧引擎的 Agent 访问契约。
 *
 * Provider 层只依赖本契约使用端侧推理能力：预加载、释放与单轮推理。模型加载、会话复用与上下文
 * 溢出重试由端侧引擎承担，测试以替身实现本契约即可覆盖消息投影与能力降级行为。
 *
 * @author Joker.X
 */
internal interface LocalAgentEngine {

    /**
     * 预加载端侧引擎。
     *
     * 实现按模型文件与推理属性缓存引擎，重复调用不会重建实例。
     *
     * @return 引擎可用时为 true
     * @author Joker.X
     */
    suspend fun preload(): Boolean

    /**
     * 释放已加载的端侧引擎。
     *
     * @author Joker.X
     */
    suspend fun release()

    /**
     * 执行一轮端侧推理。
     *
     * @param messages 对话历史，系统角色最多一条
     * @param imageBase64 本轮截图（Base64 JPEG），不带截图时为 null
     * @param onDelta 增量回调，引擎不交付增量时一次也不会被调用
     * @param enableThinking 思考开关覆盖值，null 表示沿用模型设置
     * @param cancelToken 本次请求的取消令牌，用于把取消限定在发起方自己的请求上
     * @param isCancelled 取消状态查询，用于在排队等待推理锁期间及时退出
     * @return 推理结果
     * @author Joker.X
     */
    suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean? = null,
        cancelToken: Any? = null,
        isCancelled: () -> Boolean = { false },
    ): AiResponse

    /**
     * 使用原生工具声明执行一轮端侧推理。
     *
     * 默认实现忽略工具声明并回退到 [chat]，供不感知原生工具的替身实现使用。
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
    suspend fun chatWithNativeTools(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean? = null,
        cancelToken: Any? = null,
        isCancelled: () -> Boolean = { false },
        nativeTools: List<LocalNativeTool>,
        automaticToolCalling: Boolean = true,
        onNativeToolCalls: ((List<LocalToolCall>) -> Unit)? = null,
    ): AiResponse = chat(
        messages = messages,
        imageBase64 = imageBase64,
        onDelta = onDelta,
        enableThinking = enableThinking,
        cancelToken = cancelToken,
        isCancelled = isCancelled,
    )

    /**
     * 中止与令牌匹配的生成。
     *
     * 只向原生引擎发送取消信号，供运行控制与超时场景从其它线程调用；令牌不匹配时不做任何事，
     * 避免标题、推荐等辅助请求超时误取消正在进行的对话。
     *
     * @param token chat 调用时传入的取消令牌，null 表示不限定请求
     * @author Joker.X
     */
    fun cancel(token: Any?)
}
