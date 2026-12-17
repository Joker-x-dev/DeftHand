package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAccountVoice
import com.joker.defthand.feature.ai.api.datastore.AiAccountVoiceCategory
import com.joker.defthand.feature.ai.api.datastore.AiGeminiSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiMiniMaxSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * 账号可用音色客户端。
 *
 * 从支持音色列表接口的播报服务商拉取当前 API Key 下的复刻、设计与系统音色：
 * MiniMax 调用 `/v1/get_voice`，Gemini 分页调用 `/v1beta/voices` 并按分类排序。
 * 返回列表去重并限制数量，单次拉取超时后中止。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiSpeechAccountVoicesClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 拉取当前账号可用音色。
     *
     * @param settings 当前草稿语音设置
     * @param credentials 当前草稿语音凭据
     * @return 可用音色列表
     * @throws AiSpeechFailure 服务商不支持、缺少凭据或接口返回错误时
     * @author Joker.X
     */
    suspend fun fetch(settings: AiSpeechSettings, credentials: AiSpeechCredentials): List<AiAccountVoice> =
        withTimeout(FETCH_VOICES_TIMEOUT_MS) {
            when (settings.ttsProvider) {
                AiTtsProvider.MINIMAX -> {
                    val key = credentials.minimaxTts.requireSpeechKey(ttsProvider = AiTtsProvider.MINIMAX)
                    parseMiniMaxAccountVoices(http.json(minimaxAccountVoicesRequest(settings.minimax, key)))
                }
                AiTtsProvider.GEMINI -> {
                    val key = credentials.geminiTts.requireSpeechKey(ttsProvider = AiTtsProvider.GEMINI)
                    fetchGeminiVoices(settings.gemini, key)
                }
                else -> throw AiSpeechFailure(
                    AiSpeechErrorCode.CONFIGURATION,
                    settings.ttsProvider,
                    detail = "account_voices_unsupported",
                )
            }
        }

    /**
     * 分页拉取 Gemini 账号音色。
     *
     * @param config Gemini 配置
     * @param key Gemini API Key
     * @return 去重并按分类排序后的音色
     * @author Joker.X
     */
    private suspend fun fetchGeminiVoices(config: AiGeminiSpeechConfig, key: String): List<AiAccountVoice> {
        val seen = LinkedHashSet<String>()
        val collected = mutableListOf<AiAccountVoice>()
        val visitedTokens = mutableSetOf<String>()
        var pageToken: String? = null
        for (page in 0 until MAX_GEMINI_VOICE_PAGES) {
            val response = http.json(geminiAccountVoicesRequest(config, key, pageToken))
            val (voices, nextToken) = parseGeminiAccountVoicesPage(response)
            for (voice in voices) {
                if (collected.size >= MAX_ACCOUNT_VOICES) break
                if (seen.add(voice.id)) collected += voice
            }
            if (collected.size >= MAX_ACCOUNT_VOICES || nextToken.isNullOrBlank() || !visitedTokens.add(nextToken)) {
                break
            }
            pageToken = nextToken
        }
        return collected.sortedBy { voiceCategoryOrder(it.category) }
    }

    private companion object {

        /** 拉取账号音色超时毫秒数。 */
        const val FETCH_VOICES_TIMEOUT_MS = 20_000L

        /** Gemini 音色分页上限。 */
        const val MAX_GEMINI_VOICE_PAGES = 5

        /** 账号音色数量上限。 */
        const val MAX_ACCOUNT_VOICES = 500

        /** 音色说明长度上限。 */
        const val MAX_DESCRIPTION_CHARS = 160
    }
}

/**
 * 构造 MiniMax 账号音色列表请求。
 *
 * @param config MiniMax 播报配置
 * @param key MiniMax API Key
 * @return 请求
 * @author Joker.X
 */
internal fun minimaxAccountVoicesRequest(config: AiMiniMaxSpeechConfig, key: String): Request {
    val body = buildJsonObject { put("voice_type", "all") }.toString()
    return Request.Builder()
        .url(speechBaseUrl(config.baseUrl) + "/v1/get_voice")
        .header("Authorization", "Bearer " + key.trim())
        .post(body.toSpeechBody())
        .build()
}

/**
 * 解析 MiniMax 账号音色列表响应。
 *
 * @param response 响应 JSON
 * @return 去重后的音色列表
 * @throws AiSpeechFailure 账号接口返回非零状态码时
 * @author Joker.X
 */
internal fun parseMiniMaxAccountVoices(response: JsonObject): List<AiAccountVoice> {
    val baseResp = response.obj("base_resp")
    val code = baseResp?.int("status_code") ?: 0
    if (code != 0) throw AiSpeechFailure(AiSpeechErrorCode.SERVER, AiTtsProvider.MINIMAX, detail = "minimax_$code")
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<AiAccountVoice>()
    fun collect(field: String, category: AiAccountVoiceCategory) {
        val items = response.arr(field) ?: return
        for (i in 0 until items.size) {
            if (result.size >= MAX_ACCOUNT_VOICES_LIMIT) return
            val obj = items.objAt(i) ?: continue
            val id = obj.str("voice_id")?.trim().orEmpty()
            if (id.isEmpty() || !seen.add(id)) continue
            val name = obj.str("voice_name")?.trim().orEmpty().ifEmpty { id }
            val desc = extractVoiceDescription(obj["description"])
            result += AiAccountVoice(id = id, name = name, category = category, description = desc)
        }
    }
    // 优先展示用户自己复刻和设计的音色，便于快速定位。
    collect("voice_cloning", AiAccountVoiceCategory.CLONED)
    collect("voice_generation", AiAccountVoiceCategory.DESIGNED)
    collect("system_voice", AiAccountVoiceCategory.SYSTEM)
    return result
}

/**
 * 构造 Gemini 账号音色分页请求。
 *
 * @param config Gemini 配置
 * @param key Gemini API Key
 * @param pageToken 分页令牌
 * @return 请求
 * @author Joker.X
 */
internal fun geminiAccountVoicesRequest(
    config: AiGeminiSpeechConfig,
    key: String,
    pageToken: String? = null,
): Request {
    val builder = (speechBaseUrl(config.baseUrl) + "/v1beta/voices").toHttpUrl().newBuilder()
    pageToken?.trim()?.takeIf { it.isNotEmpty() }?.let { builder.addQueryParameter("pageToken", it) }
    return Request.Builder()
        .url(builder.build())
        .header("x-goog-api-key", key.trim())
        .get()
        .build()
}

/**
 * 解析 Gemini 账号音色分页响应。
 *
 * @param response 响应 JSON
 * @return 当前页音色列表与下一页令牌
 * @throws AiSpeechFailure 响应带错误对象时
 * @author Joker.X
 */
internal fun parseGeminiAccountVoicesPage(response: JsonObject): Pair<List<AiAccountVoice>, String?> {
    val error = response["error"]
    if (error != null && error !is kotlinx.serialization.json.JsonNull) {
        val status = (error as? JsonObject)?.str("status").orEmpty()
        val code = when {
            status.contains("RESOURCE_EXHAUSTED") -> AiSpeechErrorCode.RATE_LIMITED
            status.contains("UNAUTHENTICATED") || status.contains("PERMISSION_DENIED") -> AiSpeechErrorCode.AUTHENTICATION
            else -> AiSpeechErrorCode.SERVER
        }
        throw AiSpeechFailure(code, AiTtsProvider.GEMINI, detail = "gemini_voices_error")
    }
    val items = response.arr("voices") ?: JsonArray(emptyList())
    val voices = buildList {
        for (i in 0 until items.size) {
            val obj = items.objAt(i) ?: continue
            val id = firstNonBlank(
                obj.str("voice_id"),
                obj.str("voiceId"),
                obj.str("id"),
                obj.str("name")?.substringAfterLast('/'),
            )
            if (id.isEmpty()) continue
            val displayName = firstNonBlank(obj.str("display_name"), obj.str("displayName"), id)
            val rawType = firstNonBlank(obj.str("type"), obj.str("voice_type")).uppercase()
            val category = when {
                rawType.contains("REPLICAT") || rawType.contains("CLON") -> AiAccountVoiceCategory.CLONED
                rawType.contains("PROMPT") || rawType.contains("DESIGN") -> AiAccountVoiceCategory.DESIGNED
                rawType.contains("PREBUILT") || rawType.contains("SYSTEM") -> AiAccountVoiceCategory.SYSTEM
                id.startsWith("voice_") -> AiAccountVoiceCategory.DESIGNED
                else -> AiAccountVoiceCategory.OTHER
            }
            val language = firstNonBlank(obj.str("language_code"), obj.str("languageCode"))
            val description = firstNonBlank(
                extractVoiceDescription(obj["description"]),
                listOfNotNull(
                    obj.str("gender")?.trim()?.ifEmpty { null },
                    obj.str("accent")?.trim()?.ifEmpty { null },
                ).joinToString(" · "),
            )
            add(AiAccountVoice(id = id, name = displayName, category = category, description = description, language = language))
        }
    }
    val nextToken = firstNonBlank(response.str("next_page_token"), response.str("nextPageToken")).ifEmpty { null }
    return voices to nextToken
}

/**
 * 提取音色说明文本。
 *
 * @param raw 原始说明，可为字符串或字符串数组
 * @return 截断后的说明文本
 */
private fun extractVoiceDescription(raw: kotlinx.serialization.json.JsonElement?): String = when (raw) {
    is JsonPrimitive -> if (raw.isString) raw.content.trim().take(MAX_DESCRIPTION_CHARS) else ""
    is JsonArray -> raw.mapNotNull {
        (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim()?.ifEmpty { null }
    }.joinToString("；").take(MAX_DESCRIPTION_CHARS)
    else -> ""
}

/**
 * 返回首个非空白值。
 *
 * @param values 候选文本
 * @return 去除首尾空白的首个非空白值
 */
private fun firstNonBlank(vararg values: String?): String =
    values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

/**
 * 音色分类排序优先级。
 *
 * @param category 分类
 * @return 排序值
 */
private fun voiceCategoryOrder(category: AiAccountVoiceCategory): Int = when (category) {
    AiAccountVoiceCategory.CLONED -> 0
    AiAccountVoiceCategory.DESIGNED -> 1
    AiAccountVoiceCategory.SYSTEM -> 2
    AiAccountVoiceCategory.OTHER -> 3
}

/** 账号音色数量上限。 */
private const val MAX_ACCOUNT_VOICES_LIMIT = 500

/** 音色说明长度上限。 */
private const val MAX_DESCRIPTION_CHARS = 160
