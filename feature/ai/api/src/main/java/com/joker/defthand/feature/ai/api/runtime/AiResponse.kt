package com.joker.defthand.feature.ai.api.runtime

/**
 * 单轮推理结果。
 *
 * @author Joker.X
 */
/**
 * 一次模型调用的 Token 用量。
 *
 * 服务端未返回 usage 时整体为空，上层按未知处理，不做估算；
 * 端侧引擎按已有计数上报，未统计的字段保持 0。
 *
 * @param inputTokens 输入 Token
 * @param outputTokens 输出 Token
 * @param cachedTokens 命中缓存的输入 Token
 * @author Joker.X
 */
data class AiUsage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cachedTokens: Int = 0,
)

sealed interface AiResponse {

    /**
     * 推理成功，返回模型文本。
     *
     * @param content 模型输出文本，通常为动作 JSON
     * @author Joker.X
     */
    data class Success(
        val content: String,
        /** 本次调用的 Token 用量，服务端未上报时为空。 */
        val usage: AiUsage? = null,
    ) : AiResponse

    /**
     * 推理失败。
     *
     * @param message 失败原因
     * @author Joker.X
     */
    data class Failure(val message: String) : AiResponse

    /**
     * 推理成功但内容为空。
     *
     * 多由服务端瞬时波动、思考模型输出被截断或请求异常引起，属可恢复状态：
     * 上层应提示模型重新输出，而不是直接终止任务。
     *
     * @param detail 诊断信息
     * @author Joker.X
     */
    data class Empty(val detail: String) : AiResponse
}

/**
 * 可供模型调用的工具描述。
 *
 * 工具以文本形式写入系统提示，模型按 JSON 输出调用，因此纯文本模型同样可用。
 *
 * @param name 工具名
 * @param description 用途说明
 * @param parametersJson 参数 JSON Schema 文本
 * @author Joker.X
 */
data class AiTool(
    val name: String,
    val description: String,
    val parametersJson: String,
)