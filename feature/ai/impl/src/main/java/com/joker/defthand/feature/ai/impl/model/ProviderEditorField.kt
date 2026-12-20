package com.joker.defthand.feature.ai.impl.model

/**
 * 供应商表单按页面展示顺序排列的字段标识。
 */
internal enum class ProviderEditorField {
    /** 配置名称。 */
    Name,

    /** 接口地址。 */
    BaseUrl,

    /** API Key。 */
    ApiKey,

    /** Vertex AI 项目与地域。 */
    Vertex,

    /** 自定义请求头。 */
    Headers,

    /** 自定义请求体。 */
    CustomBody,

    /** 当前模型标识。 */
    Model,

    /** 上下文窗口覆写。 */
    ContextWindow,

    /** 最大输出 Token 覆写。 */
    MaxOutputTokens,

    /** 模型级接口地址覆写。 */
    ModelBaseUrlOverride,
}