package com.joker.defthand.feature.ai.impl.runtime.web
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 网页工具的失败原因。
 *
 * 原因码与 [com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolErrorCodes]
 * 中的网页系列一致，供工具执行器直接回填给模型；[status] 只在 HTTP 层失败时携带状态码，
 * 其说明文本不包含响应正文与请求凭据。
 *
 * @param code 稳定的失败原因码
 * @param message 面向模型的失败说明
 * @param status HTTP 状态码，非 HTTP 失败时为 null
 * @author Joker.X
 */
internal class WebToolException(
    val code: String,
    message: String,
    val status: Int? = null,
) : RuntimeException(message)
