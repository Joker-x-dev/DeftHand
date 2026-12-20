package com.joker.defthand.feature.ai.impl.model

/**
 * 供应商表单按页面展示顺序排列的字段标识。
 */
internal sealed interface ProviderEditorField {
    /** 配置名称。 */
    data object Name : ProviderEditorField

    /** 接口地址。 */
    data object BaseUrl : ProviderEditorField

    /** API Key。 */
    data object ApiKey : ProviderEditorField

    /** Vertex AI 项目与地域。 */
    data object Vertex : ProviderEditorField

    /**
     * 自定义请求头字段。
     * @property id 稳定行标识
     * @property isValue 是否对应取值输入框
     */
    data class Header(val id: Int, val isValue: Boolean) : ProviderEditorField

    /** 自定义请求体。 */
    data object CustomBody : ProviderEditorField

    /** 当前模型标识。 */
    data object Model : ProviderEditorField

    /** 上下文窗口覆写。 */
    data object ContextWindow : ProviderEditorField

    /** 最大输出 Token 覆写。 */
    data object MaxOutputTokens : ProviderEditorField

    /** 模型级接口地址覆写。 */
    data object ModelBaseUrlOverride : ProviderEditorField
}
