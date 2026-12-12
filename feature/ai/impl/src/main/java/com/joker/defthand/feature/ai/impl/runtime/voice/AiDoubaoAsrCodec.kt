package com.joker.defthand.feature.ai.impl.runtime.voice

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider

/**
 * 豆包识别二进制协议编解码。
 *
 * 帧头 4 字节依次为版本与头长、消息类型与标志、序列化与压缩方式、保留位；带事件标志的帧依次是
 * 事件号、会话标识、负载长度与负载，全部大端。请求负载压缩后发送，响应负载按压缩位解压。
 *
 * @author Joker.X
 */
internal object AiDoubaoAsrCodec {

    /**
     * 解码结果。
     *
     * @param body 业务 JSON
     * @param final 是否为最后一帧
     * @author Joker.X
     */
    class Result(val body: JsonObject, val final: Boolean)

    /**
     * 构造会话配置帧。
     *
     * @param body 配置 JSON
     * @return 二进制帧
     * @author Joker.X
     */
    fun configuration(body: String): ByteArray = encode(TYPE_FULL_REQUEST, 0, SERIALIZATION_JSON, body.toByteArray(Charsets.UTF_8))

    /**
     * 构造音频帧。
     *
     * @param bytes PCM 分片
     * @param final 是否为最后一帧
     * @return 二进制帧
     * @author Joker.X
     */
    fun audio(bytes: ByteArray, final: Boolean): ByteArray =
        encode(TYPE_AUDIO, if (final) FLAG_LAST else 0, 0, bytes)

    /**
     * 编码一帧。
     *
     * @param type 消息类型
     * @param flags 标志位
     * @param serialization 序列化方式
     * @param payload 负载
     * @return 二进制帧
     * @author Joker.X
     */
    private fun encode(type: Int, flags: Int, serialization: Int, payload: ByteArray): ByteArray {
        val compressed = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { gzip -> gzip.write(payload) }
        }.toByteArray()
        return ByteBuffer.allocate(HEADER_BYTES + compressed.size)
            .order(ByteOrder.BIG_ENDIAN)
            .put(0x11.toByte())
            .put(((type shl 4) or flags).toByte())
            .put(((serialization shl 4) or COMPRESSION_GZIP).toByte())
            .put(0)
            .putInt(compressed.size)
            .put(compressed)
            .array()
    }

    /**
     * 解码一帧。
     *
     * @param bytes 二进制帧
     * @return 解码结果
     * @author Joker.X
     */
    fun decode(bytes: ByteArray): Result {
        if (bytes.size < HEADER_BYTES || bytes.size > MAX_FRAME_BYTES) invalid()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val version = buffer.get().toInt() and 0xff
        val typeFlags = buffer.get().toInt() and 0xff
        val encoding = buffer.get().toInt() and 0xff
        val headerSize = (version and 15) * 4
        if (version shr 4 != 1 || headerSize < HEADER_BYTES || headerSize > bytes.size - 4) invalid()
        buffer.position(headerSize)
        val type = typeFlags shr 4
        val flags = typeFlags and 15
        if (type == TYPE_ERROR) {
            if (buffer.remaining() < 4) invalid()
            throw AiSpeechFailure(
                AiSpeechErrorCode.SERVER,
                asrProvider = com.joker.defthand.feature.ai.api.datastore.AiAsrProvider.DOUBAO,
                detail = "doubao_${buffer.int}",
            )
        }
        if (type != TYPE_RESULT || encoding shr 4 != SERIALIZATION_JSON || flags !in 0..3) invalid()
        if (flags and 1 != 0) {
            if (buffer.remaining() < 4) invalid()
            buffer.int
        }
        val size = buffer.int
        if (size < 0 || size != buffer.remaining()) invalid()
        var payload = ByteArray(size).also(buffer::get)
        if (encoding and 15 == COMPRESSION_GZIP) {
            payload = GZIPInputStream(ByteArrayInputStream(payload)).use { gzip ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                while (true) {
                    val read = gzip.read(chunk)
                    if (read == -1) break
                    if (out.size() + read > MAX_FRAME_BYTES) invalid()
                    out.write(chunk, 0, read)
                }
                out.toByteArray()
            }
        }
        return Result(AiSpeechJson.parse(payload.toString(Charsets.UTF_8)), flags and FLAG_LAST != 0)
    }

    /**
     * 协议帧非法。
     *
     * @throws AiSpeechFailure 始终抛出
     * @author Joker.X
     */
    private fun invalid(): Nothing =
        throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = com.joker.defthand.feature.ai.api.datastore.AiAsrProvider.DOUBAO, detail = "invalid_frame")

    /** 头字节数。 */
    private const val HEADER_BYTES = 8

    /** 完整请求帧类型。 */
    private const val TYPE_FULL_REQUEST = 1

    /** 音频帧类型。 */
    private const val TYPE_AUDIO = 2

    /** 结果帧类型。 */
    private const val TYPE_RESULT = 9

    /** 错误帧类型。 */
    private const val TYPE_ERROR = 15

    /** 序列化方式为 JSON。 */
    private const val SERIALIZATION_JSON = 1

    /** 压缩方式为 GZIP。 */
    private const val COMPRESSION_GZIP = 1

    /** 最后一帧标志。 */
    private const val FLAG_LAST = 2

    /** 单帧上限。 */
    private const val MAX_FRAME_BYTES = 4 * 1024 * 1024
}
