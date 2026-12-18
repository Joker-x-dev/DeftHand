package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * 模型供应商配置与运行期模型配置的互转。
 *
 * 持久化配置承担连接、模型目录与能力声明，运行期 [ModelConfig] 承担 Provider 请求与 Agent 循环输入。
 * 模型条目的协议、地址、上下文窗口、思考能力与请求字段覆写统一在此收敛，调用方不重复实现。
 *
 * 系统提示为空时由调用方提供的默认提示补齐：Agent 层拥有默认提示的所有权，配置层只保存用户覆盖值。
 */

/**
 * 转换到运行期模型配置。
 *
 * @param defaultSystemPrompt 配置未保存系统提示时使用的默认提示
 * @param model 待解析的模型条目，null 时取当前选中的模型
 * @return 运行期模型配置
 */
fun AiProviderConfig.toModelConfig(
    defaultSystemPrompt: String,
    model: ProviderModel? = activeModel,
): ModelConfig {
    val protocol = effectiveProtocolFor(model)
    val effectiveMaxOutput = model?.effectiveMaxOutputTokens ?: maxOutputTokens
    return ModelConfig(
        providerId = providerId,
        configId = configId,
        providerName = providerName,
        providerType = effectiveProviderTypeFor(model),
        providerSourceType = providerSourceType,
        baseUrl = effectiveBaseUrlFor(model),
        apiKey = apiKey,
        model = model?.modelId?.takeIf { it.isNotBlank() } ?: this.model,
        modelDisplayName = model?.displayName ?: modelDisplayName,
        contextWindow = model?.effectiveContextWindow ?: contextWindow,
        supportsVision = model?.supportsVision ?: supportsVision,
        systemPrompt = systemPrompt.ifBlank { defaultSystemPrompt },
        anthropicVersion = anthropicVersion,
        openAiEndpointMode = effectiveOpenAiEndpointModeFor(model),
        geminiEndpointMode = effectiveGeminiEndpointModeFor(model),
        vertexProject = vertexProject,
        vertexLocation = vertexLocation,
        hostedWebSearchEnabled = hostedWebSearchEnabled,
        supportsSearchSuggestions = supportsSearchSuggestions,
        terminalTools = toolGroups.terminalTools,
        browserTools = toolGroups.browserTools,
        deviceDirectTools = toolGroups.deviceDirectTools,
        deviceSensitiveReadTools = toolGroups.deviceSensitiveReadTools,
        deviceSensitiveActionTools = toolGroups.deviceSensitiveActionTools,
        thinkingEnabled = resolvedThinkingEnabled(model),
        reasoningEffort = resolvedReasoningEffort(model),
        reasoningCapabilities = model?.effectiveReasoningCapabilities ?: reasoningCapabilities,
        extraBodyJson = extraBodyJson,
        customHeaders = customHeaders + model?.customHeaders.orEmpty(),
        customBody = customBody + model?.customBody.orEmpty() + maxOutputBodies(this, protocol, effectiveMaxOutput, model),
        autoCompactionEnabled = autoCompactionEnabled,
        subagentTools = toolGroups.subagentTools,
        authMode = authMode,
    )
}

/**
 * 解析模型实际生效的思考开关。
 *
 * @param model 模型条目
 * @return 生效的思考开关
 */
private fun AiProviderConfig.resolvedThinkingEnabled(model: ProviderModel?): Boolean =
    when (model?.reasoningOverride) {
        false -> false
        true -> true
        null -> if (model != null && model.reasoning != null) model.reasoning else thinkingEnabled
    }

/**
 * 解析模型实际生效的思考强度。
 *
 * 模型声明覆写时以覆写后的思考开关与能力约束收敛；强制开启时保留连接选择的非关闭强度，
 * 未声明模型开关时沿用连接级设置。
 *
 * @param model 模型条目
 * @return 生效的思考强度
 */
private fun AiProviderConfig.resolvedReasoningEffort(model: ProviderModel?): ReasoningEffort {
    if (model?.reasoningOverride == null) return effectiveReasoningEffort
    val capabilities = model.reasoningCapabilitiesOverride
    val requested = when {
        !model.reasoningOverride -> ReasoningEffort.OFF
        // 模型级强制开启时沿用连接选择的非关闭强度，未选择时由服务商默认决定。
        effectiveReasoningEffort.enablesReasoning -> effectiveReasoningEffort
        else -> ReasoningEffort.DEFAULT
    }
    return capabilities?.normalize(requested) ?: requested
}

/**
 * 构造最大输出对应的请求体字段。
 *
 * Anthropic 与 Gemini 使用 max_tokens / maxOutputTokens，OpenAI Chat 使用 max_tokens，
 * OpenAI Responses 使用 max_output_tokens。用户已在自定义请求体或请求体 JSON 中声明同名字段时不再追加。
 *
 * @param config 持久化配置
 * @param protocol 模型生效协议
 * @param maxOutput 最大输出 Token
 * @param model 模型条目
 * @return 需要追加的请求体字段列表；未声明最大输出时为空列表
 */
private fun maxOutputBodies(
    config: AiProviderConfig,
    protocol: ApiProtocol,
    maxOutput: Int?,
    model: ProviderModel?,
): List<ProviderCustomBody> {
    val limit = maxOutput?.takeIf { it > 0 } ?: return emptyList()
    val key = when {
        protocol == ApiProtocol.ANTHROPIC_MESSAGES -> "max_tokens"
        protocol.isGemini -> "maxOutputTokens"
        protocol == ApiProtocol.OPENAI_RESPONSES -> "max_output_tokens"
        else -> "max_tokens"
    }
    // 自定义请求体里已有的同名字段由用户显式控制。
    if (config.customBody.any { body -> body.key == key }) return emptyList()
    if (model?.customBody.orEmpty().any { body -> body.key == key }) return emptyList()
    if (config.extraBodyJson.declaresKey(key)) return emptyList()
    return listOf(ProviderCustomBody(key = key, value = JsonPrimitive(limit)))
}

/**
 * 判断额外请求体 JSON 文本是否包含指定字段。
 *
 * @param key 请求体字段名
 * @return 包含该字段时为 true
 */
private fun String.declaresKey(key: String): Boolean {
    if (isBlank()) return false
    return runCatching { Json.parseToJsonElement(this).jsonObject.containsKey(key) }.getOrDefault(false)
}

/**
 * 从运行期模型配置转换到持久化配置。
 *
 * @param localModel 端侧模型偏好，运行期配置不包含该部分
 * @param configId 配置实例标识，空字符串表示由仓库分配
 * @param maxOutputTokens 最大输出 Token
 * @param models 已有模型目录
 * @param selectedModelKey 当前模型条目标识
 * @return 持久化配置
 */
fun ModelConfig.toProviderConfig(
    localModel: LocalModelPreference = LocalModelPreference(),
    configId: String = "",
    maxOutputTokens: Int? = null,
    models: List<ProviderModel> = emptyList(),
    selectedModelKey: String = "",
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
    supportsVision = supportsVision,
    maxOutputTokens = maxOutputTokens,
    openAiEndpointMode = openAiEndpointMode,
    geminiEndpointMode = geminiEndpointMode,
    vertexProject = vertexProject,
    vertexLocation = vertexLocation,
    models = models,
    selectedModelKey = selectedModelKey,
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
