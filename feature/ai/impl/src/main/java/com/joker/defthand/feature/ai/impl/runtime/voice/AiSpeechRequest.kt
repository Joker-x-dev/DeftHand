package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import java.util.UUID
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 语音请求构造辅助。
 *
 * 收敛 JSON 请求体与豆包鉴权头：豆包新版本使用单凭据，旧版本需要应用标识与访问密钥两个值，
 * 两种方式由配置开关切换，调用方只传凭据与默认资源标识。
 *
 * @author Joker.X
 */

/**
 * JSON 文本转请求体。
 *
 * @return 请求体
 * @author Joker.X
 */
internal fun String.toSpeechBody(): RequestBody =
    toRequestBody("application/json; charset=utf-8".toMediaType())

/**
 * 追加豆包鉴权头。
 *
 * @param config 豆包连接配置
 * @param key 播报或识别凭据
 * @param resource 默认资源标识
 * @return 请求构造器
 * @author Joker.X
 */
internal fun Request.Builder.doubaoHeaders(
    config: AiDoubaoSpeechConfig,
    key: String,
    resource: String,
): Request.Builder {
    if (config.legacyAuth) {
        header("X-Api-App-Key", config.appId.trim())
        header("X-Api-Access-Key", key.trim())
    } else {
        header("X-Api-Key", key.trim())
    }
    return header("X-Api-Resource-Id", config.resourceId.trim().ifEmpty { resource })
        .header("X-Api-Request-Id", UUID.randomUUID().toString())
        .header("X-Api-Connect-Id", UUID.randomUUID().toString())
}
