package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 各生图渠道的独立 API Key。
 *
 * 凭据与普通设置分开持久化，存储层使用 AndroidKeyStore 密钥加密；摘要输出固定脱敏，
 * 不包含任何密钥内容。
 *
 * @param geminiApiKey Gemini 独立 API Key
 * @param openAiApiKey OpenAI 兼容渠道独立 API Key
 * @param xaiApiKey xAI 独立 API Key
 * @param doubaoApiKey 豆包独立 API Key
 * @param qwenApiKey 千问独立 API Key
 * @param siliconFlowApiKey 硅基流动独立 API Key
 * @author Joker.X
 */
@Serializable
data class ImageGenCredentials(
    val geminiApiKey: String = "",
    val openAiApiKey: String = "",
    val xaiApiKey: String = "",
    val doubaoApiKey: String = "",
    val qwenApiKey: String = "",
    val siliconFlowApiKey: String = "",
) {

    /**
     * 读取指定渠道的 API Key。
     *
     * @param backend 生图渠道
     * @return 已保存的密钥，未配置时为空字符串
     * @author Joker.X
     */
    fun value(backend: ImageGenBackend): String = when (backend) {
        ImageGenBackend.GEMINI -> geminiApiKey
        ImageGenBackend.OPENAI_COMPATIBLE -> openAiApiKey
        ImageGenBackend.XAI -> xaiApiKey
        ImageGenBackend.DOUBAO -> doubaoApiKey
        ImageGenBackend.QWEN -> qwenApiKey
        ImageGenBackend.SILICONFLOW -> siliconFlowApiKey
    }

    /**
     * 写入指定渠道的 API Key。
     *
     * @param backend 生图渠道
     * @param value 新密钥
     * @return 更新后的凭据
     * @author Joker.X
     */
    fun withValue(backend: ImageGenBackend, value: String): ImageGenCredentials = when (backend) {
        ImageGenBackend.GEMINI -> copy(geminiApiKey = value)
        ImageGenBackend.OPENAI_COMPATIBLE -> copy(openAiApiKey = value)
        ImageGenBackend.XAI -> copy(xaiApiKey = value)
        ImageGenBackend.DOUBAO -> copy(doubaoApiKey = value)
        ImageGenBackend.QWEN -> copy(qwenApiKey = value)
        ImageGenBackend.SILICONFLOW -> copy(siliconFlowApiKey = value)
    }

    /**
     * 清空指定渠道的独立 API Key。
     *
     * @param backend 生图渠道
     * @return 更新后的凭据
     * @author Joker.X
     */
    fun clear(backend: ImageGenBackend): ImageGenCredentials = withValue(backend, "")

    /**
     * 凭据摘要，禁止输出密钥。
     *
     * @return 固定脱敏文本
     * @author Joker.X
     */
    override fun toString(): String = "ImageGenCredentials(redacted)"
}
/**
 * AI 生图独立凭据不可用。
 *
 * 密文损坏或密钥库不可用时由凭据数据源抛出，页面提示用户重新填写并保存。
 *
 * @author Joker.X
 */
class ImageGenCredentialsUnavailable : IllegalStateException("AI 生图凭据暂时不可用，请重新填写并保存")

/**
 * AI 生图独立凭据的 JSON 编解码。
 *
 * 仅在凭据存储与仓库之间使用，编码结果由数据源加密后再落盘。
 *
 * @author Joker.X
 */
internal object ImageGenCredentialsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * 编码凭据。
     *
     * @param credentials 生图凭据
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(credentials: ImageGenCredentials): String =
        json.encodeToString(ImageGenCredentials.serializer(), credentials)

    /**
     * 解码凭据。
     *
     * @param raw JSON 文本
     * @return 凭据，文本缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): ImageGenCredentials? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { json.decodeFromString(ImageGenCredentials.serializer(), text) }.getOrNull()
    }
}