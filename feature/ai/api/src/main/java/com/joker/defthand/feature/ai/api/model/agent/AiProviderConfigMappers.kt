package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * 模型供应商配置与运行期模型配置的互转。
 *
 * 持久化配置承担默认值、端侧模型偏好与跨版本演进，运行期 [ModelConfig] 承担 Provider 请求与
 * Agent 循环输入；转换只在此处实现，调用方不重复映射字段。
 *
 * 系统提示为空时由调用方提供的默认提示补齐：Agent 层拥有默认提示的所有权，配置层只保存用户
 * 覆盖值。
 *
 * @author Joker.X
 */

/**
 * 转换到运行期模型配置。
 *
 * @param defaultSystemPrompt 配置未保存系统提示时使用的默认提示
 * @return 运行期模型配置
 * @author Joker.X
 */
fun AiProviderConfig.toModelConfig(defaultSystemPrompt: String): ModelConfig = ModelConfig(
    providerId = providerId,
    providerName = providerName,
    providerType = providerType,
    providerSourceType = providerSourceType,
    baseUrl = baseUrl,
    apiKey = apiKey,
    model = model,
    modelDisplayName = modelDisplayName,
    contextWindow = contextWindow,
    supportsVision = supportsVision,
    systemPrompt = systemPrompt.ifBlank { defaultSystemPrompt },
    anthropicVersion = anthropicVersion,
    openAiEndpointMode = openAiEndpointMode,
    hostedWebSearchEnabled = hostedWebSearchEnabled,
    supportsSearchSuggestions = supportsSearchSuggestions,
    terminalTools = toolGroups.terminalTools,
    browserTools = toolGroups.browserTools,
    deviceDirectTools = toolGroups.deviceDirectTools,
    deviceSensitiveReadTools = toolGroups.deviceSensitiveReadTools,
    deviceSensitiveActionTools = toolGroups.deviceSensitiveActionTools,
    thinkingEnabled = thinkingEnabled,
    reasoningEffort = reasoningEffort,
    reasoningCapabilities = reasoningCapabilities,
    extraBodyJson = extraBodyJson,
    customHeaders = customHeaders,
    // 配置层声明的最大输出通过协议对应的请求体字段生效，用户显式声明的同名字段优先。
    customBody = customBody + maxOutputBodies(this),
    autoCompactionEnabled = autoCompactionEnabled,
    subagentTools = toolGroups.subagentTools,
    authMode = authMode,
)

/**
 * 构造最大输出对应的请求体字段。
 *
 * 三个协议族使用不同的输出上限字段名：Anthropic 使用 `max_tokens`，Gemini 使用 `maxOutputTokens`，
 * OpenAI 兼容协议的 Chat Completions 使用 `max_tokens`、Responses 使用 `max_output_tokens`。
 * 用户已在自定义请求体或请求体 JSON 中声明同名字段时不再追加，保留显式配置的优先级。
 *
 * @param config 持久化配置
 * @return 需要追加的请求体字段列表；未声明最大输出时为空列表
 * @author Joker.X
 */
private fun maxOutputBodies(config: AiProviderConfig): List<ProviderCustomBody> {
    val maxOutput = config.maxOutputTokens?.takeIf { it > 0 } ?: return emptyList()
    val key = when {
        config.providerType == ProviderTypes.ANTHROPIC -> "max_tokens"
        config.providerType == ProviderTypes.GEMINI -> "maxOutputTokens"
        config.openAiEndpointMode == OpenAiEndpointMode.RESPONSES -> "max_output_tokens"
        else -> "max_tokens"
    }
    // 自定义请求体里已有的同名字段由用户显式控制。
    if (config.customBody.any { body -> body.key == key }) return emptyList()
    if (config.extraBodyJson.declaresKey(key)) return emptyList()
    return listOf(ProviderCustomBody(key = key, value = JsonPrimitive(maxOutput)))
}

/**
 * 判断额外请求体 JSON 文本是否包含指定字段。
 *
 * 文本无法解析时按未声明处理，格式校验由配置页在保存前完成。
 *
 * @param key 请求体字段名
 * @return 包含该字段时为 true
 * @author Joker.X
 */
private fun String.declaresKey(key: String): Boolean {
    if (isBlank()) return false
    return runCatching {
        Json.parseToJsonElement(this).jsonObject.containsKey(key)
    }.getOrDefault(false)
}

/**
 * 从运行期模型配置转换到持久化配置。
 *
 * 运行期配置不包含配置实例标识与端侧模型偏好：前者由仓库分配并保持稳定，后者只在持久化层保存。
 *
 * @param localModel 端侧模型偏好，运行期配置不包含该部分
 * @param configId 配置实例标识，空字符串表示由仓库分配
 * @param maxOutputTokens 最大输出 Token，运行期配置通过请求体字段表达该取值
 * @return 持久化配置
 * @author Joker.X
 */
fun ModelConfig.toProviderConfig(
    localModel: LocalModelPreference = LocalModelPreference(),
    configId: String = "",
    maxOutputTokens: Int? = null,
): AiProviderConfig = AiProviderConfig(
    configId = configId,
    providerId = providerId,
    providerName = providerName,
    providerType = providerType,
    providerSourceType = providerSourceType,
    baseUrl = baseUrl,
    authMode = authMode,
    apiKey = apiKey,
    model = model,
    modelDisplayName = modelDisplayName,
    contextWindow = contextWindow,
    maxOutputTokens = maxOutputTokens,
    openAiEndpointMode = openAiEndpointMode,
    anthropicVersion = anthropicVersion,
    thinkingEnabled = thinkingEnabled,
    reasoningEffort = reasoningEffort,
    reasoningCapabilities = reasoningCapabilities,
    systemPrompt = systemPrompt,
    customHeaders = customHeaders,
    customBody = customBody,
    extraBodyJson = extraBodyJson,
    hostedWebSearchEnabled = hostedWebSearchEnabled,
    supportsSearchSuggestions = supportsSearchSuggestions,
    toolGroups = AgentToolGroupSwitches(
        terminalTools = terminalTools,
        browserTools = browserTools,
        deviceDirectTools = deviceDirectTools,
        deviceSensitiveReadTools = deviceSensitiveReadTools,
        deviceSensitiveActionTools = deviceSensitiveActionTools,
        subagentTools = subagentTools,
    ),
    autoCompactionEnabled = autoCompactionEnabled,
    localModel = localModel,
)
