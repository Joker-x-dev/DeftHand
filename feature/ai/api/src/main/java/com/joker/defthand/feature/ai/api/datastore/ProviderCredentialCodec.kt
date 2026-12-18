package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.ProviderCredential
import kotlinx.serialization.json.Json

/**
 * 订阅凭据的 JSON 编解码。
 *
 * 凭据密文载荷以 JSON 表达；读取容忍缺失字段与未知完整字段，损坏内容返回 null 并由调用方要求重新登录。
 */
object ProviderCredentialCodec {

    /** 凭据编解码配置。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * 编码凭据。
     *
     * @param credential 凭据
     * @return JSON 文本
     */
    fun encode(credential: ProviderCredential): String =
        json.encodeToString(ProviderCredential.serializer(), credential)

    /**
     * 解码凭据。
     *
     * @param raw JSON 文本
     * @return 凭据，无法解析时为 null
     */
    fun decodeOrNull(raw: String?): ProviderCredential? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { json.decodeFromString(ProviderCredential.serializer(), text) }.getOrNull()
    }
}
