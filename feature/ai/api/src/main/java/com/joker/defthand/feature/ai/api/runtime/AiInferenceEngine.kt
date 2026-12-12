package com.joker.defthand.feature.ai.api.runtime

/**
 * 统一推理接口。
 *
 * 屏蔽本地与云端、文本与视觉的差异，上层 Agent 只依赖本接口。
 *
 * @author Joker.X
 */
interface AiInferenceEngine {

    /**
     * 执行一轮推理。
     *
     * 支持流式的引擎会先通过 [onDelta] 逐段交付增量，再在返回时给出完整结果；
     * 不支持的引擎直接返回完整结果，[onDelta] 一次也不会被调用。
     * [onDelta] 在调用方的 IO 线程上触发，界面侧需自行切换线程与节流。
     *
     * @param messages 对话历史
     * @param imageBase64 可选截图（Base64 JPEG），非空时附加到本轮最后一条用户消息，
     *   仅用于本次请求，不写入历史，避免多张图片堆积
     * @param onDelta 增量回调，参数为本次新增的正文与思考内容，两者不会同时非空
     * @return 推理结果
     * @author Joker.X
     */
    suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String? = null,
        onDelta: ((content: String, reasoning: String) -> Unit)? = null,
    ): AiResponse
}