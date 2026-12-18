package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * 千问异步文件转写客户端。
 *
 * 录音先经 OSS 签名上传并生成时效读取地址，随后提交异步转写任务并轮询任务状态；
 * 任务成功后下载转写结果文本，下载请求不携带百炼认证信息。任务处于等待或运行中时会继续轮询，
 * 服务端返回失败、未知状态或无效任务标识时转换为明确的语音异常。
 *
 * @param http 语音 HTTP 客户端
 * @param uploader OSS 临时录音上传与清理
 * @author Joker.X
 */
@Singleton
internal class AiQwenFileAsrClient @Inject constructor(
    private val http: AiSpeechHttp,
    private val uploader: AiSpeechOssUploader,
) {

    /** 轮询间隔毫秒数。 */
    private val pollIntervalMs: Long = 1_500L

    /**
     * 识别一段录音。
     *
     * @param settings 语音设置
     * @param credentials 语音凭据
     * @param wav WAV 录音
     * @param onProgress 进度说明回调
     * @return 识别文本
     * @author Joker.X
     */
    suspend fun recognize(
        settings: AiSpeechSettings,
        credentials: AiSpeechCredentials,
        wav: ByteArray,
        onProgress: (String) -> Unit = {},
    ): String {
        val apiKey = credentials.qwenAsr.requireSpeechKey(asrProvider = PROVIDER)
        val base = speechBaseUrl(settings.qwenAsr.endpoint())
        onProgress(PROGRESS_UPLOADING)
        return uploader.withAudio(
            wav = wav,
            config = settings.oss,
            credentials = credentials,
            upload = { request -> http.read(request) { response -> response.body.string() } },
            deleteObject = { request -> http.read(request) { response -> response.body.string() } },
        ) { audioUrl ->
            val submitted = http.json(qwenFileSubmitRequest(settings, apiKey, audioUrl))
            val task = submitted.str("task_id")
                ?: submitted.obj("output")?.str("task_id")
                ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_task_id")
            if (!TASK_ID_PATTERN.matches(task)) {
                throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "invalid_task_id")
            }
            onProgress(PROGRESS_WAITING)
            awaitTranscript(base, apiKey, task)
        }
    }

    /**
     * 轮询任务直到完成并下载转写结果。
     *
     * @param base 千问服务根地址
     * @param key 千问识别 API Key
     * @param task 任务标识
     * @return 转写文本
     * @author Joker.X
     */
    private suspend fun awaitTranscript(base: String, key: String, task: String): String {
        while (true) {
            delay(pollIntervalMs)
            val response = http.json(
                Request.Builder()
                    .url(base + "/api/v1/tasks/" + task)
                    .header("Authorization", "Bearer " + key)
                    .build(),
            )
            val output = response.obj("output")
                ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_output")
            when (output.str("task_status")) {
                "PENDING", "RUNNING" -> Unit
                "SUCCEEDED" -> {
                    val rawUrl = output.obj("result")?.str("transcription_url")
                        ?: throw AiSpeechFailure(
                            AiSpeechErrorCode.PROTOCOL,
                            asrProvider = PROVIDER,
                            detail = "missing_transcription_url",
                        )
                    val url = rawUrl.toHttpUrlOrNull()?.newBuilder()?.scheme("https")?.build()
                        ?: throw AiSpeechFailure(
                            AiSpeechErrorCode.PROTOCOL,
                            asrProvider = PROVIDER,
                            detail = "invalid_transcription_url",
                        )
                    // 下载签名结果链接时不附带百炼认证，避免凭据随跨域请求外传。
                    val transcription = http.json(Request.Builder().url(url).build())
                    return fileTranscript(transcription)
                }
                "FAILED", "CANCELED", "UNKNOWN" -> throw AiSpeechFailure(
                    AiSpeechErrorCode.SERVER,
                    asrProvider = PROVIDER,
                    detail = "file_task_failed",
                )
                else -> throw AiSpeechFailure(
                    AiSpeechErrorCode.PROTOCOL,
                    asrProvider = PROVIDER,
                    detail = "unknown_task_status",
                )
            }
        }
    }

    /**
     * 补删上次进程遗留的 OSS 临时录音。
     *
     * @param credentials 当前 OSS 凭据
     * @author Joker.X
     */
    suspend fun retryPending(credentials: AiSpeechCredentials) {
        uploader.retryPending(credentials) { request -> http.read(request) { response -> response.body.string() } }
    }

    internal companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.QWEN_FILE

        /** 任务标识合法格式。 */
        val TASK_ID_PATTERN = Regex("[A-Za-z0-9_-]+")

        /** 上传阶段进度说明标识。 */
        const val PROGRESS_UPLOADING = "uploading"

        /** 等待阶段进度说明标识。 */
        const val PROGRESS_WAITING = "waiting"
    }
}

/**
 * 构造千问文件转写任务提交请求。
 *
 * @param settings 语音设置
 * @param key 千问识别 API Key
 * @param audioUrl OSS 签名读取地址
 * @return 请求
 * @author Joker.X
 */
internal fun qwenFileSubmitRequest(settings: AiSpeechSettings, key: String, audioUrl: String): Request {
    val base = speechBaseUrl(settings.qwenAsr.endpoint())
    val resolved = AiSpeechModelCatalog.resolveAsr(settings.copy(asrProvider = AiAsrProvider.QWEN_FILE))
    val language = settings.qwenLanguage().trim()
    val body = buildJsonObject {
        put("model", resolved.modelId)
        putJsonObject("input") { put("file_url", audioUrl) }
        putJsonObject("parameters") {
            put("channel_id", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(0)) })
            put("enable_itn", true)
            if (language.isNotBlank()) put("language", language)
        }
    }
    return Request.Builder()
        .url(base + "/api/v1/services/audio/asr/transcription")
        .header("Authorization", "Bearer " + key.trim())
        .header("X-DashScope-Async", "enable")
        .post(body.toString().toSpeechBody())
        .build()
}

/**
 * 读取千问文件转写结果文本。
 *
 * @param result 转写结果 JSON
 * @return 按通道拼接的转写文本
 * @throws AiSpeechFailure 缺少转写结果数组时
 * @author Joker.X
 */
internal fun fileTranscript(result: JsonObject): String {
    val transcripts = result.arr("transcripts")
        ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = AiAsrProvider.QWEN_FILE, detail = "missing_transcripts")
    return buildList {
        for (index in 0 until transcripts.size) {
            val item = transcripts.objAt(index) ?: continue
            item.str("text")?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        }
    }.joinToString("\n").trim()
}
