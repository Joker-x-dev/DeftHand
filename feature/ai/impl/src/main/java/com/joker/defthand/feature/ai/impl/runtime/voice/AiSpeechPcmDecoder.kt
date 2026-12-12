package com.joker.defthand.feature.ai.impl.runtime.voice

import okio.Buffer

/**
 * 语音音频解码器。
 *
 * 云端合成返回的音频有两种形态：裸 PCM，或带 WAV 容器的 PCM。文件头与采样都可能跨网络分片，
 * 因此按到达顺序增量识别；只接受 24 kHz、单声道、16 位 PCM，其余格式视为协议错误。
 * 解码结果直接交给播放器，避免整段音频驻留内存。
 *
 * @param onAudio 解码出的 PCM 数据回调
 * @author Joker.X
 */
internal class AiSpeechPcmDecoder(private val onAudio: (ByteArray) -> Unit) {

    /** 解码阶段。 */
    private enum class Phase { DETECT, RIFF_HEADER, WAV_HEADER, PCM }

    /** 待解析缓冲。 */
    private val buffer = Buffer()

    /** 当前阶段。 */
    private var phase = Phase.DETECT

    /** 已消费的头部字节数。 */
    private var headerBytes = 0L

    /** 是否已校验采样格式。 */
    private var formatValidated = false

    /** 已输出的 PCM 字节数。 */
    private var pcmBytes = 0L

    /**
     * 写入一段音频。
     *
     * @param bytes 音频分片
     * @author Joker.X
     */
    fun write(bytes: ByteArray) {
        buffer.write(bytes)
        decodeHeader()
    }

    /**
     * 结束解码并校验完整性。
     *
     * @author Joker.X
     */
    fun end() {
        decodeHeader()
        if (phase == Phase.DETECT) {
            phase = Phase.PCM
            emitFrames()
        }
        if (phase != Phase.PCM || buffer.size != 0L || pcmBytes == 0L) invalid()
    }

    /** 解析容器头，进入 PCM 阶段后立即输出数据。 */
    private fun decodeHeader() {
        if (phase == Phase.DETECT) {
            if (buffer.size < 4) return
            if (buffer.peek().readUtf8(4) != "RIFF") {
                phase = Phase.PCM
            } else {
                phase = Phase.RIFF_HEADER
            }
        }
        if (phase == Phase.RIFF_HEADER) {
            if (buffer.size < 12) return
            buffer.skip(8)
            if (buffer.readUtf8(4) != "WAVE") invalid()
            headerBytes = 12
            phase = Phase.WAV_HEADER
        }
        while (phase == Phase.WAV_HEADER) {
            if (buffer.size < 8) return
            val chunk = buffer.peek()
            val id = chunk.readUtf8(4)
            val size = chunk.readIntLe().toLong() and 0xffffffffL
            if (id == "data") {
                if (!formatValidated) invalid()
                buffer.skip(8)
                // 流式 WAV 的长度字段可能是占位值，以服务商的成功终止事件为准。
                phase = Phase.PCM
                break
            }
            val padded = size + (size and 1L)
            if (headerBytes + 8 + padded > MAX_HEADER_BYTES) invalid()
            if (buffer.size < 8 + padded) return
            buffer.skip(8)
            if (id == "fmt ") {
                if (formatValidated || size < 16) invalid()
                val encoding = buffer.readShortLe().toInt() and 0xffff
                val channels = buffer.readShortLe().toInt() and 0xffff
                val sampleRate = buffer.readIntLe()
                val byteRate = buffer.readIntLe()
                val frameSize = buffer.readShortLe().toInt() and 0xffff
                val bits = buffer.readShortLe().toInt() and 0xffff
                if (encoding != 1 || channels != 1 || sampleRate != SAMPLE_RATE ||
                    byteRate != SAMPLE_RATE * 2 || frameSize != 2 || bits != 16
                ) {
                    invalid()
                }
                buffer.skip(padded - 16)
                formatValidated = true
            } else {
                buffer.skip(padded)
            }
            headerBytes += 8 + padded
        }
        if (phase == Phase.PCM) emitFrames()
    }

    /** 输出整采样 PCM。 */
    private fun emitFrames() {
        val count = buffer.size - buffer.size % 2
        if (count == 0L) return
        pcmBytes += count
        onAudio(buffer.readByteArray(count))
    }

    /**
     * 音频格式非法。
     *
     * @throws AiSpeechFailure 始终抛出
     * @author Joker.X
     */
    private fun invalid(): Nothing =
        throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "invalid_audio_format")

    private companion object {

        /** 采样率。 */
        const val SAMPLE_RATE = 24_000

        /** WAV 头部上限。 */
        const val MAX_HEADER_BYTES = 65_536L
    }
}
