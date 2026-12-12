package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.providerMessageText
import java.util.concurrent.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 任务完成校验器。
 *
 * 在自动化运行自然结束前，把任务与最终答复交给同一模型复核，要求只返回
 * `{"verified": true/false, "reason": "..."}`。校验只读取当前会话上下文，不新增工具调用，
 * 因此不会产生新的界面副作用。
 *
 * @author Joker.X
 */
internal object AgentTaskVerifier {

    /** 校验模型输出解析结果。 */
    data class Result(
        val verified: Boolean,
        val reason: String,
    )

    /**
     * 请求模型校验任务是否完成。
     *
     * @param provider 当前 Provider 客户端
     * @param request 原运行请求
     * @param task 用户任务
     * @param answer 最终答复
     * @param observation 最近一次界面观察文本，可为空
     * @param control 运行控制
     * @return 校验结果；模型未返回可解析结论时为 null
     * @author Joker.X
     */
    fun verify(
        provider: AgentProviderClient,
        request: ProviderRequest,
        task: String,
        answer: String,
        observation: String?,
        control: AgentRunControl,
    ): Result? {
        if (control.isCancelled) throw CancellationException()
        val userContent = "任务：\n" + task.take(MAX_TASK_CHARS) +
            "\n\n最终答复：\n" + answer.take(MAX_ANSWER_CHARS) +
            "\n\n最近界面观察：\n" + (observation?.take(MAX_OBSERVATION_CHARS) ?: "无可用观察内容") +
            "\n\n只返回 JSON：{\"verified\":true} 或 {\"verified\":false,\"reason\":\"未完成原因\"}。"
        val messages = JsonArray(
            listOf(
                buildJsonObject {
                    put("role", AgentMessageRoles.SYSTEM)
                    put(
                        "content",
                        "你是任务完成校验器。只根据任务、最终答复和最近界面判断是否完成，" +
                            "不调用工具，不输出 JSON 以外的内容。",
                    )
                },
                buildJsonObject {
                    put("role", AgentMessageRoles.USER)
                    put("content", userContent)
                },
            ),
        )
        val verificationRequest = request.copy(
            messages = messages,
            tools = JsonArray(emptyList()),
        )
        val response = provider.complete(verificationRequest, control) { }
        val text = providerMessageText(response.assistantMessage["content"]).trim()
        val verified = VERIFIED_REGEX.find(text)?.groupValues?.get(1)
            ?.equals("true", ignoreCase = true) ?: return null
        val reason = REASON_REGEX.find(text)?.groupValues?.get(1).orEmpty()
        return Result(verified = verified, reason = reason)
    }

    /** 最终答复截断长度。 */
    private const val MAX_TASK_CHARS = 2000

    /** 最终答复截断长度。 */
    private const val MAX_ANSWER_CHARS = 4000

    /** 最近观察截断长度。 */
    private const val MAX_OBSERVATION_CHARS = 6000

    /** 校验结果匹配。 */
    private val VERIFIED_REGEX = Regex("\"verified\"\\s*:\\s*(true|false)", RegexOption.IGNORE_CASE)

    /** 失败原因匹配。 */
    private val REASON_REGEX = Regex("\"reason\"\\s*:\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
}
