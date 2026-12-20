package com.joker.defthand.feature.ai.impl.model

import androidx.annotation.StringRes
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 校验供应商表单草稿，按字段返回首个错误。
 * @param draft 当前表单草稿
 * @return 字段标识到错误文案的映射，校验通过时为空
 */
internal fun validateProviderDraft(draft: ProviderConfigDraft): Map<ProviderEditorField, String> {
    val failure = draft.toConfig(AiProviderConfig()) as? ProviderConfigParseResult.Failure
        ?: return emptyMap()
    return failure.fieldErrorMap()
}

/**
 * 将校验失败结果转换为字段错误映射。
 * @return 单个字段对应的错误文案
 */
internal fun ProviderConfigParseResult.Failure.fieldErrorMap(): Map<ProviderEditorField, String> =
    mapOf(issue.toField() to message())

/** @return 校验失败对应的表单字段 */
internal fun ProviderConfigIssue.toField(): ProviderEditorField = when (this) {
    ProviderConfigIssue.NAME_MISSING -> ProviderEditorField.Name
    ProviderConfigIssue.BASE_URL_MISSING, ProviderConfigIssue.BASE_URL_INVALID -> ProviderEditorField.BaseUrl
    ProviderConfigIssue.API_KEY_MISSING -> ProviderEditorField.ApiKey
    ProviderConfigIssue.VERTEX_INVALID -> ProviderEditorField.Vertex
    ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> ProviderEditorField.Headers
    ProviderConfigIssue.CUSTOM_BODY_INVALID -> ProviderEditorField.CustomBody
    ProviderConfigIssue.MODEL_MISSING -> ProviderEditorField.Model
    ProviderConfigIssue.CONTEXT_WINDOW_INVALID -> ProviderEditorField.ContextWindow
    ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID -> ProviderEditorField.MaxOutputTokens
    ProviderConfigIssue.MODEL_BASE_URL_INVALID -> ProviderEditorField.ModelBaseUrlOverride
}

/** @return 校验失败对应的本地化文案 */
private fun ProviderConfigParseResult.Failure.message(): String = detail ?: when (issue) {
    ProviderConfigIssue.CUSTOM_BODY_INVALID -> string(AiImplRes.string.ai_provider_custom_body_invalid)
    ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> string(AiImplRes.string.ai_provider_err_headers)
    else -> string(issue.messageRes())
}

/** @return 校验失败原因对应的提示文案资源 */
@StringRes
private fun ProviderConfigIssue.messageRes(): Int = when (this) {
    ProviderConfigIssue.NAME_MISSING -> AiImplRes.string.ai_provider_err_name
    ProviderConfigIssue.BASE_URL_MISSING -> AiImplRes.string.ai_provider_err_base_url
    ProviderConfigIssue.BASE_URL_INVALID -> AiImplRes.string.ai_provider_err_base_url_invalid
    ProviderConfigIssue.MODEL_MISSING -> AiImplRes.string.ai_provider_err_model
    ProviderConfigIssue.API_KEY_MISSING -> AiImplRes.string.ai_provider_err_api_key
    ProviderConfigIssue.CONTEXT_WINDOW_INVALID -> AiImplRes.string.ai_provider_err_context_window
    ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID -> AiImplRes.string.ai_provider_err_max_output
    ProviderConfigIssue.MODEL_BASE_URL_INVALID -> AiImplRes.string.ai_provider_err_model_base_url
    ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> AiImplRes.string.ai_provider_err_headers
    ProviderConfigIssue.CUSTOM_BODY_INVALID -> AiImplRes.string.ai_provider_custom_body_invalid
    ProviderConfigIssue.VERTEX_INVALID -> AiImplRes.string.ai_provider_err_vertex
}

/** @return 字符串资源解析结果 */
private fun string(@StringRes resId: Int): String = AppRuntimeContext.application.getString(resId)