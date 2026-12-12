package com.joker.defthand.feature.ai.impl.runtime.agent.provider

/**
 * Provider 端点地址拼接。
 *
 * 服务商配置里填写的是接口基础地址，各协议在其后追加固定路径；基础地址统一去掉尾部斜杠，
 * 路径统一去掉前导斜杠，避免出现双斜杠或被服务端拒绝的末尾斜杠。
 *
 * @author Joker.X
 */
internal object ProviderUrls {

    /**
     * 规范化基础地址。
     *
     * @param baseUrl 用户填写的基础地址
     * @return 去空白与尾部斜杠后的基础地址
     * @author Joker.X
     */
    fun normalizeBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    /**
     * OpenAI 兼容协议的 Chat Completions 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun openAiChatCompletionsUrl(baseUrl: String): String =
        appendPath(baseUrl, "chat/completions")

    /**
     * OpenAI 兼容协议的 Responses 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun openAiResponsesUrl(baseUrl: String): String =
        appendPath(baseUrl, "responses")

    /**
     * OpenAI 兼容协议的模型列表地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun openAiModelsUrl(baseUrl: String): String =
        appendPath(baseUrl, "models")

    /**
     * Anthropic 协议的 Messages 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun anthropicMessagesUrl(baseUrl: String): String =
        appendPath(baseUrl, "v1/messages")

    /**
     * Anthropic 协议的模型列表地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun anthropicModelsUrl(baseUrl: String): String =
        appendPath(baseUrl, "v1/models")

    /**
     * Gemini 协议的 Interactions 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun geminiInteractionsUrl(baseUrl: String): String =
        appendPath(baseUrl, "interactions")

    /**
     * Gemini 协议的模型列表地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     * @author Joker.X
     */
    fun geminiModelsUrl(baseUrl: String): String =
        appendPath(baseUrl, "models")

    /**
     * 在基础地址后追加路径。
     *
     * @param baseUrl 接口基础地址
     * @param path 协议固定路径
     * @return 完整请求地址
     * @author Joker.X
     */
    private fun appendPath(baseUrl: String, path: String): String =
        "${normalizeBaseUrl(baseUrl)}/${path.trimStart('/')}"
}
