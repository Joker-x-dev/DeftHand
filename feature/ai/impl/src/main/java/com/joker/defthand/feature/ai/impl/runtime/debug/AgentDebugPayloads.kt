package com.joker.defthand.feature.ai.impl.runtime.debug

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Agent 运行原始数据的序列化。
 *
 * 把协议无关的请求、响应与失败信息整理为 JSON 文本，供调试记录展示；API Key 与敏感请求头
 * 在序列化时脱敏，其余字段保持原始取值。
 *
 * @author Joker.X
 */
internal object AgentDebugPayloads {

    /** 脱敏后的密钥占位文本。 */
    private const val REDACTED = "***"

    /** 需要脱敏的请求头关键字。 */
    private val SENSITIVE_HEADER_NAMES = listOf("authorization", "token", "key", "secret", "cookie")

    /**
     * 生成一次模型请求的调试 JSON。
     *
     * @param request 协议无关的模型请求
     * @param round 请求轮次
     * @return 紧凑 JSON 文本
     * @author Joker.X
     */
    fun request(request: ProviderRequest, round: Int): String {
        val config = request.effectiveConfig
        return buildJsonObject {
            put("round", round)
            put("purpose", request.purpose.name)
            put("providerId", config.providerId)
            put("providerName", config.providerName)
            put("providerType", config.providerType)
            put("baseUrl", config.baseUrl)
            put("model", config.model)
            put("modelDisplayName", config.modelDisplayName)
            put("contextWindow", config.contextWindow)
            put("apiKey", if (config.apiKey.isBlank()) "" else REDACTED)
            put("thinkingEnabled", config.thinkingEnabled)
            put("reasoningEffort", config.effectiveReasoningEffort.name)
            put("autoCompactionEnabled", config.autoCompactionEnabled)
            put("terminalTools", config.terminalTools)
            put("browserTools", config.browserTools)
            put("deviceDirectTools", config.deviceDirectTools)
            put("deviceSensitiveReadTools", config.deviceSensitiveReadTools)
            put("deviceSensitiveActionTools", config.deviceSensitiveActionTools)
            put("hostedWebSearchEnabled", config.hostedWebSearchEnabled)
            put("extraBodyJson", config.extraBodyJson)
            put("customHeaders", JsonArray(config.customHeaders.map { header ->
                buildJsonObject {
                    put("name", header.name)
                    put("value", maskHeaderValue(header.name, header.value))
                }
            }))
            put("customBody", JsonArray(config.customBody.map { body ->
                buildJsonObject {
                    put("key", body.key)
                    put("value", body.value)
                }
            }))
            put("systemPrompt", config.systemPrompt)
            put("toolsCount", request.effectiveTools.size)
            put("tools", request.effectiveTools)
            put("messagesCount", request.messages.size)
            put("messages", request.messages)
        }.toString()
    }

    /**
     * 生成一次模型响应的调试 JSON。
     *
     * @param request 产生响应的模型请求
     * @param round 请求轮次
     * @param response 模型响应
     * @return 紧凑 JSON 文本
     * @author Joker.X
     */
    fun response(request: ProviderRequest, round: Int, response: ProviderResponse): String =
        buildJsonObject {
            put("round", round)
            put("purpose", request.purpose.name)
            put("providerType", request.effectiveConfig.providerType)
            put("model", request.effectiveConfig.model)
            put("stopReason", response.stopReason.name)
            put("assistant", response.assistantMessage)
        }.toString()

    /**
     * 生成一次模型请求失败的调试 JSON。
     *
     * @param round 请求轮次
     * @param error 失败原因
     * @return 紧凑 JSON 文本
     * @author Joker.X
     */
    fun failure(round: Int, error: Throwable): String = buildJsonObject {
        put("round", round)
        put("errorType", error.javaClass.name)
        put("message", error.message.orEmpty())
        error.cause?.let { cause ->
            put("causeType", cause.javaClass.name)
            put("causeMessage", cause.message.orEmpty())
        }
    }.toString()

    /**
     * 生成一次带模型失败分类的调试 JSON。
     *
     * @param round 请求轮次
     * @param code 失败原因码
     * @param retryable 是否可重试
     * @param message 失败说明
     * @param cause 底层异常
     * @return 紧凑 JSON 文本
     * @author Joker.X
     */
    fun modelFailure(
        round: Int,
        code: String,
        retryable: Boolean,
        message: String,
        cause: Throwable?,
    ): String = buildJsonObject {
        put("round", round)
        put("code", code)
        put("retryable", retryable)
        put("message", message)
        cause?.let { error ->
            put("errorType", error.javaClass.name)
            put("causeMessage", error.message.orEmpty())
        }
    }.toString()

    /**
     * 生成工具被拒绝时的调试 JSON。
     *
     * @param argumentsJson 模型下发的原始参数文本
     * @param resultContent 拒绝结果 JSON
     * @return 紧凑 JSON 文本
     * @author Joker.X
     */
    fun rejectedTool(argumentsJson: String, resultContent: String): String = buildJsonObject {
        put("arguments", argumentsJson)
        put("result", resultContent)
    }.toString()

    /**
     * 按请求头名称脱敏敏感值。
     *
     * @param name 请求头名称
     * @param value 请求头原始值
     * @return 可展示的请求头值
     * @author Joker.X
     */
    private fun maskHeaderValue(name: String, value: String): String {
        val lower = name.lowercase()
        val sensitive = SENSITIVE_HEADER_NAMES.any { keyword -> lower.contains(keyword) }
        return if (sensitive && value.isNotEmpty()) REDACTED else value
    }
}