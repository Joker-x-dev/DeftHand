package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 阿里云 OSS V4 签名器。
 *
 * 上传使用私有对象与 UNSIGNED-PAYLOAD 内容摘要；读取链接通过查询参数携带签名与较短有效期，
 * 供外部转写服务拉取录音。对象地址只接受标准地域域名，不使用路径风格或自定义端口。
 *
 * @author Joker.X
 */
internal object AiOssSigner {

    /** 时间戳格式。 */
    private val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /**
     * 构造签名请求。
     *
     * @param config OSS 配置
     * @param secrets OSS 凭据
     * @param key 对象键
     * @param method 请求方法
     * @param body 请求体
     * @param now 签名时间
     * @return 已签名请求
     * @author Joker.X
     */
    fun request(
        config: AiSpeechOssConfig,
        secrets: AiSpeechCredentials,
        key: String,
        method: String,
        body: RequestBody? = null,
        now: Instant = Instant.now(),
    ): Request {
        val time = timestamp.format(now)
        val scope = time.take(8) + "/" + config.region + "/oss/aliyun_v4_request"
        val headers = sortedMapOf("x-oss-content-sha256" to "UNSIGNED-PAYLOAD", "x-oss-date" to time)
        body?.contentType()?.let { headers["content-type"] = it.toString() }
        if (method == "PUT") headers["x-oss-object-acl"] = "private"
        val canonical = method + "\n" + encode("/" + config.bucket + "/" + key, true) + "\n\n" +
            headers.entries.joinToString("") { it.key + ":" + it.value + "\n" } + "\n\nUNSIGNED-PAYLOAD"
        val signature = signature(secrets.ossAccessKeySecret, config.region, time, scope, canonical)
        return Request.Builder().url(objectUrl(config, key)).method(method, body).apply {
            headers.forEach { (name, value) -> header(name, value) }
            header(
                "Authorization",
                "OSS4-HMAC-SHA256 Credential=" + secrets.ossAccessKeyId + "/" + scope +
                    ", Signature=" + signature,
            )
        }.build()
    }

    /**
     * 生成带时效签名的读取地址。
     *
     * @param config OSS 配置
     * @param secrets OSS 凭据
     * @param key 对象键
     * @param now 签名时间
     * @return 读取地址
     * @author Joker.X
     */
    fun readUrl(
        config: AiSpeechOssConfig,
        secrets: AiSpeechCredentials,
        key: String,
        now: Instant = Instant.now(),
    ): String {
        val time = timestamp.format(now)
        val scope = time.take(8) + "/" + config.region + "/oss/aliyun_v4_request"
        val url = objectUrl(config, key)
        val query = sortedMapOf(
            "x-oss-signature-version" to "OSS4-HMAC-SHA256",
            "x-oss-credential" to secrets.ossAccessKeyId + "/" + scope,
            "x-oss-date" to time,
            "x-oss-expires" to READ_URL_EXPIRES_SECONDS,
            "x-oss-additional-headers" to "host",
        ).entries.joinToString("&") { encode(it.key) + "=" + encode(it.value) }
        val canonical = "GET\n" + encode("/" + config.bucket + "/" + key, true) + "\n" + query +
            "\nhost:" + url.host + "\n\nhost\nUNSIGNED-PAYLOAD"
        return url.newBuilder()
            .encodedQuery(
                query + "&x-oss-signature=" +
                    signature(secrets.ossAccessKeySecret, config.region, time, scope, canonical),
            )
            .build()
            .toString()
    }

    /**
     * 计算 OSS V4 请求签名。
     *
     * @param secret AccessKey Secret
     * @param region 地域
     * @param time 时间字符串
     * @param scope 凭证范围
     * @param canonical 规范请求
     * @return 十六进制签名
     * @author Joker.X
     */
    fun signature(secret: String, region: String, time: String, scope: String, canonical: String): String {
        var key = ("aliyun_v4" + secret).toByteArray(Charsets.UTF_8)
        for (value in listOf(time.take(8), region, "oss", "aliyun_v4_request")) key = hmac(key, value)
        val hash = sha256(canonical)
        return hex(hmac(key, "OSS4-HMAC-SHA256\n" + time + "\n" + scope + "\n" + hash))
    }

    /**
     * 计算 SHA-256 十六进制摘要。
     *
     * @param value 文本
     * @return 十六进制摘要
     * @author Joker.X
     */
    fun sha256(value: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)))

    /**
     * HMAC-SHA256 计算。
     *
     * @param key 密钥
     * @param value 文本
     * @return 结果字节
     */
    private fun hmac(key: ByteArray, value: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(value.toByteArray(Charsets.UTF_8))
    }

    /**
     * 字节转十六进制文本。
     *
     * @param bytes 字节
     * @return 十六进制文本
     */
    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    /**
     * 解析对象地址，校验地域域名要求。
     *
     * @param config OSS 配置
     * @param key 对象键
     * @return 对象地址
     */
    private fun objectUrl(config: AiSpeechOssConfig, key: String): okhttp3.HttpUrl =
        speechBaseUrl(config.endpoint).toHttpUrl().let { endpoint ->
            if (endpoint.encodedPath != "/" || endpoint.port != 443) {
                throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, detail = "oss_endpoint_invalid")
            }
            endpoint.newBuilder()
                .host(config.bucket.trim() + "." + endpoint.host)
                .encodedPath("/" + encode(key, true))
                .build()
        }

    /**
     * 按 OSS 规范做百分号编码。
     *
     * @param value 待编码文本
     * @param slash 是否保留路径斜杠
     * @return 编码结果
     * @author Joker.X
     */
    fun encode(value: String, slash: Boolean = false): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val n = byte.toInt() and 255
            if (n in 65..90 || n in 97..122 || n in 48..57 || n.toChar() in "-_.~" || (slash && n == 47)) {
                append(n.toChar())
            } else {
                append("%%%02X".format(n))
            }
        }
    }

    /** 读取链接有效期秒数。 */
    private const val READ_URL_EXPIRES_SECONDS = "900"
}

/**
 * 待清理的 OSS 录音记录。
 *
 * @param config 上传时使用的 OSS 配置
 * @param key 对象键
 * @param accessKeyId 上传时使用的 AccessKey ID
 * @author Joker.X
 */
@Serializable
internal data class AiSpeechOssPendingEntry(
    val config: AiSpeechOssConfig,
    val key: String,
    val accessKeyId: String,
)

/**
 * OSS 待清理记录存储。
 *
 * 以单键 JSON 文本保存待删除录音列表，写入在创建记录时立即生效，使上传结果不明或进程退出后
 * 仍能在下次启动补删。记录只包含对象位置与 AccessKey ID，不保存 Secret。
 *
 * @param readRaw 读取已保存 JSON
 * @param writeRaw 写入 JSON
 * @author Joker.X
 */
internal class AiSpeechOssPendingStore(
    private val readRaw: () -> String = { MMKVUtils.getString(KEY_PENDING, "") },
    private val writeRaw: (String) -> Unit = { value -> MMKVUtils.putString(KEY_PENDING, value) },
) {

    /** 记录编解码器。 */
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * 读取待清理记录。
     *
     * @return 记录列表
     * @author Joker.X
     */
    fun pending(): List<AiSpeechOssPendingEntry> {
        val raw = readRaw()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AiSpeechOssPendingEntry>>(raw) }.getOrDefault(emptyList())
    }

    /**
     * 记录待清理对象。
     *
     * @param entry 待清理记录
     * @throws AiSpeechFailure 待清理记录达到上限时
     * @author Joker.X
     */
    fun remember(entry: AiSpeechOssPendingEntry) {
        val current = pending().toMutableList()
        if (current.size >= MAX_PENDING) {
            throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, detail = "oss_cleanup_pending_limit")
        }
        current += entry
        writeRaw(json.encodeToString(current))
    }

    /**
     * 移除已成功删除的记录。
     *
     * @param entry 待清理记录
     * @author Joker.X
     */
    fun remove(entry: AiSpeechOssPendingEntry) {
        val remaining = pending().filterNot { it == entry }
        if (remaining.isEmpty()) {
            writeRaw("")
        } else {
            writeRaw(json.encodeToString(remaining))
        }
    }

    private companion object {
        /** 待清理记录存储键。 */
        const val KEY_PENDING = "ai_speech_oss_pending_cleanup"

        /** 待清理记录数量上限。 */
        const val MAX_PENDING = 100
    }
}

/**
 * 千问文件转写使用的 OSS 临时录音上传与清理。
 *
 * 上传前先持久化待清理记录，进程中断或上传结果不明时仍能在下次启动补删；删除失败保留记录等待重试，
 * 清理请求只使用记录中对应的 AccessKey 配置，避免错用其他账号凭据。
 *
 * @author Joker.X
 */
internal class AiSpeechOssUploader(
    private val store: AiSpeechOssPendingStore = AiSpeechOssPendingStore(),
) {

    /**
     * 上传录音并在任务结束后清理对象。
     *
     * @param wav WAV 录音
     * @param config OSS 配置
     * @param credentials OSS 凭据
     * @param upload 对象上传执行入口
     * @param deleteObject 对象删除执行入口
     * @param consume 使用签名读取地址执行转写
     * @return 转写结果
     * @author Joker.X
     */
    suspend fun <T> withAudio(
        wav: ByteArray,
        config: AiSpeechOssConfig,
        credentials: AiSpeechCredentials,
        upload: suspend (Request) -> Unit,
        deleteObject: suspend (Request) -> Unit,
        consume: suspend (String) -> T,
    ): T {
        val key = config.prefix.trim('/').let { if (it.isBlank()) "" else it + "/" } +
            UUID.randomUUID().toString() + ".wav"
        val entry = AiSpeechOssPendingEntry(
            config = config,
            key = key,
            accessKeyId = credentials.ossAccessKeyId.trim(),
        )
        store.remember(entry)
        synchronized(ACTIVE_LOCK) { ACTIVE_ENTRIES += entry }
        var uploadFinished = false
        try {
            upload(AiOssSigner.request(config, credentials, key, "PUT", wav.toRequestBody(AUDIO_WAV_MEDIA_TYPE)))
            uploadFinished = true
            return consume(AiOssSigner.readUrl(config, credentials, key))
        } finally {
            try {
                cleanup(entry, credentials, deleteObject, removeOnSuccess = uploadFinished)
            } finally {
                synchronized(ACTIVE_LOCK) { ACTIVE_ENTRIES -= entry }
            }
        }
    }

    /**
     * 重试尚未确认删除的录音清理。
     *
     * @param credentials 当前 OSS 凭据
     * @param deleteObject OSS 删除请求执行入口
     * @author Joker.X
     */
    suspend fun retryPending(
        credentials: AiSpeechCredentials,
        deleteObject: suspend (Request) -> Unit,
    ) {
        for (entry in store.pending().take(MAX_RETRY_PER_RUN)) {
            if (synchronized(ACTIVE_LOCK) { entry in ACTIVE_ENTRIES }) continue
            cleanup(entry, credentials, deleteObject, removeOnSuccess = true)
        }
    }

    /**
     * 删除单个对象，成功后移除待清理记录。
     *
     * @param entry 待清理记录
     * @param secrets 当前 OSS 凭据
     * @param deleteObject 删除请求执行入口
     * @param removeOnSuccess 删除成功后是否移除记录
     * @author Joker.X
     */
    private suspend fun cleanup(
        entry: AiSpeechOssPendingEntry,
        secrets: AiSpeechCredentials,
        deleteObject: suspend (Request) -> Unit,
        removeOnSuccess: Boolean,
    ) {
        try {
            if (entry.accessKeyId != secrets.ossAccessKeyId.trim() || secrets.ossAccessKeySecret.isBlank()) return
            val request = AiOssSigner.request(entry.config, secrets, entry.key, "DELETE")
            kotlinx.coroutines.withTimeout(DELETE_TIMEOUT_MS) { deleteObject(request) }
            if (removeOnSuccess) store.remove(entry)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // 清理请求被取消时保留记录，由下次启动或重试补删。
        } catch (_: Exception) {
            // 删除失败保留待清理记录，不阻断转写结果交付。
        }
    }

    private companion object {

        /** 录音类型。 */
        val AUDIO_WAV_MEDIA_TYPE = "audio/wav".toMediaType()

        /** 单次删除超时毫秒数。 */
        const val DELETE_TIMEOUT_MS = 10_000L

        /** 单次启动补删上限。 */
        const val MAX_RETRY_PER_RUN = 20

        /** 活跃上传记录的锁。 */
        val ACTIVE_LOCK = Any()

        /** 当前进程内活跃上传记录。 */
        val ACTIVE_ENTRIES = mutableSetOf<AiSpeechOssPendingEntry>()
    }
}
