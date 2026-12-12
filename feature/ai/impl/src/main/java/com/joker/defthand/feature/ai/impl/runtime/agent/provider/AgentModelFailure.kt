package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import javax.net.ssl.SSLException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 模型请求失败分类。
 *
 * Provider 边界只负责把 HTTP 状态、服务端错误体与传输异常归类为稳定的原因码与可重试标记；
 * 重试预算、上下文保留与用户提示由上层决定。所有失败都以异常表达，成功响应不携带失败分支。
 *
 * @param code 失败原因码
 * @param retryable 是否值得重试
 * @param message 面向用户的失败说明
 * @param cause 底层异常
 * @author Joker.X
 */
internal class AgentModelFailure(
    val code: String,
    val retryable: Boolean,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause) {

    companion object {

        /** 可重试的 HTTP 状态码。 */
        private val TRANSIENT_STATUS = setOf(408, 429, 500, 502, 503, 504, 524, 529)

        /** 表示额度或计费受限的原因码，重试无意义。 */
        private val PERMANENT_CODES = setOf(
            "insufficient_quota", "quota_exceeded", "billing_error", "usage_limit_reached",
        )

        /** 表示服务端暂时不可用的原因码。 */
        private val TRANSIENT_CODES = setOf(
            "rate_limit_exceeded", "rate_limit_error", "overloaded_error", "server_error",
            "api_error", "internal_error", "provider_unavailable", "service_unavailable",
            "RESOURCE_EXHAUSTED", "UNAVAILABLE", "INTERNAL", "DEADLINE_EXCEEDED",
        )

        /** 表示 API Key 无效的原因码。 */
        private val INVALID_API_KEY_REASONS = setOf("API_KEY_INVALID", "API_KEY_EXPIRED")

        /**
         * 归类 HTTP 失败响应。
         *
         * @param status HTTP 状态码
         * @param body 响应体文本，仅用于识别错误类型与字段位置
         * @param includeParameterDetails 是否把服务端参数诊断合并进失败说明
         * @return 失败分类
         * @author Joker.X
         */
        fun http(
            status: Int,
            body: String,
            includeParameterDetails: Boolean = false,
        ): AgentModelFailure {
            val error = runCatching {
                Json.parseToJsonElement(body).jsonObject["error"] as? JsonObject
            }.getOrNull()
            authenticationFailure(error)?.let { return it }
            if (isContextOverflow(error)) {
                return AgentModelFailure("CONTEXT_OVERFLOW", false, "模型上下文超过容量限制。")
            }
            val permanent = isPermanent(error, body)
            if (status == 400 && includeParameterDetails && !permanent) {
                ProviderParameterDiagnostics.describe(error)?.let { details ->
                    return AgentModelFailure(
                        "HTTP_400",
                        false,
                        "模型请求参数无效（HTTP 400；${details}），请检查模型配置。",
                    )
                }
            }
            return AgentModelFailure(
                code = "HTTP_$status",
                retryable = status in TRANSIENT_STATUS && !permanent,
                message = if (permanent) {
                    "模型接口额度或计费受限（HTTP $status），请检查服务商账户。"
                } else {
                    when (status) {
                        400 -> "模型请求参数无效（HTTP 400），请检查模型配置。"
                        401 -> "模型接口认证失败（HTTP 401），请检查 API Key。"
                        403 -> "模型接口拒绝访问（HTTP 403），请检查账户与模型权限。"
                        404 -> "模型接口或模型不存在（HTTP 404），请检查接口地址与模型名称。"
                        429 -> "模型接口暂时限流（HTTP 429）。"
                        else -> "模型接口返回 HTTP $status"
                    }
                },
            )
        }

        /**
         * 归类流式响应中的错误事件。
         *
         * @param error 流内错误对象
         * @param message 面向用户的失败说明
         * @return 失败分类
         * @author Joker.X
         */
        fun stream(error: JsonObject, message: String): AgentModelFailure {
            authenticationFailure(error)?.let { return it }
            if (isContextOverflow(error)) {
                return AgentModelFailure("CONTEXT_OVERFLOW", false, "模型上下文超过容量限制。")
            }
            val codes = listOf(
                error.stringValue("code"),
                error.stringValue("type"),
                error.stringValue("status"),
                error.objectValue("metadata")?.stringValue("error_type"),
            ).filterNotNull()
            val transient = codes.any { code ->
                code in TRANSIENT_CODES || (code.toIntOrNull()?.let { it in TRANSIENT_STATUS } == true)
            }
            return AgentModelFailure(
                code = "PROVIDER_STREAM_ERROR",
                retryable = !isPermanent(error, error.stringValue("message").orEmpty()) && transient,
                message = message,
            )
        }

        /**
         * 归类未完整结束的流。
         *
         * @param message 面向用户的失败说明
         * @return 失败分类
         * @author Joker.X
         */
        fun incompleteStream(message: String): AgentModelFailure =
            AgentModelFailure("STREAM_INCOMPLETE", true, message)

        /**
         * 归类传输层异常。
         *
         * @param failure 请求过程中抛出的异常
         * @return 失败分类；无需重试或不属于传输异常时返回 null
         * @author Joker.X
         */
        fun transport(failure: Exception): AgentModelFailure? =
            when (failure) {
                is AgentModelFailure -> failure
                is InterruptedIOException -> AgentModelFailure(
                    "MODEL_TIMEOUT",
                    true,
                    "模型请求等待超时（连接或写入超时，或读取响应等待超过 " +
                        "${AgentHttpClient.MODEL_READ_TIMEOUT_MS / 60_000} 分钟）。",
                    failure,
                )
                is SSLException, is ProtocolException -> null
                is IOException -> AgentModelFailure(
                    "MODEL_CONNECTION_FAILED",
                    true,
                    "模型连接中断或暂时无法建立，请检查网络与服务商状态。",
                    failure,
                )
                else -> null
            }

        /**
         * 判断错误是否表示上下文超限。
         *
         * @param error 服务端错误对象
         * @return 上下文超限时为 true
         * @author Joker.X
         */
        private fun isContextOverflow(error: JsonObject?): Boolean {
            if (error == null) return false
            val codes = setOf(
                "context_length_exceeded",
                "context_window_exceeded",
                "prompt_too_long",
                "input_too_long",
            )
            val declared = listOf(error.stringValue("code"), error.stringValue("type"))
            if (declared.any { it != null && it in codes }) return true
            val message = error.stringValue("message").orEmpty().lowercase()
            return message.contains("maximum context length") ||
                message.contains("prompt is too long") ||
                message.contains("exceeds the context window") ||
                message.contains("input token count exceeds") ||
                message.contains("input token count") && message.contains("exceeds the maximum")
        }

        /**
         * 判断错误是否表示认证失败。
         *
         * @param error 服务端错误对象
         * @return 认证失败时为 true
         * @author Joker.X
         */
        private fun authenticationFailure(error: JsonObject?): AgentModelFailure? {
            if (error == null) return null
            val invalidKey = error.arrayValue("details")
                ?.any { detail ->
                    val reason = (detail as? JsonObject)?.stringValue("reason")
                    reason != null && reason in INVALID_API_KEY_REASONS
                }
                ?: false
            return if (invalidKey || error.stringValue("status") == "UNAUTHENTICATED") {
                AgentModelFailure("PROVIDER_AUTH_FAILED", false, "模型接口认证失败，请检查 API Key。")
            } else {
                null
            }
        }

        /**
         * 判断错误是否属于额度或计费受限。
         *
         * @param error 服务端错误对象
         * @param body 响应体或错误说明文本
         * @return 属于不可重试的额度限制时为 true
         * @author Joker.X
         */
        private fun isPermanent(error: JsonObject?, body: String): Boolean {
            val declared = listOf(error?.stringValue("code"), error?.stringValue("type"))
            if (declared.any { it != null && it in PERMANENT_CODES }) return true
            return listOf("insufficient_quota", "quota exceeded", "out of budget", "billing", "usage limit")
                .any { body.contains(it, ignoreCase = true) }
        }
    }
}
