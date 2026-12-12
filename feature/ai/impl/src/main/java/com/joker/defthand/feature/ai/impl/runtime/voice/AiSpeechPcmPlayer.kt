package com.joker.defthand.feature.ai.impl.runtime.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import java.io.Closeable
import kotlinx.coroutines.delay

/**
 * PCM 播放器。
 *
 * 云端合成按分片到达，播放器以 24 kHz 单声道 16 位流式写入，写入即按实时节奏阻塞，
 * 不需要把整段音频放入内存。播放结束以实际播放头位置判定，避免把缓冲中的音频提前判为结束。
 * 写入与结束都在 IO 线程调用。
 *
 * @author Joker.X
 */
internal class AiSpeechPcmPlayer : Closeable {

    /** 音轨实例。 */
    private val track: AudioTrack = run {
        val minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "audio_track_unavailable")
        }
        runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minimum * 2, SAMPLE_RATE * BYTES_PER_SAMPLE))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrElse {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "audio_track_create_failed")
        }
    }

    /** 已写入的采样帧数。 */
    private var framesWritten = 0L

    /** 是否已开始播放。 */
    private var started = false

    /** 是否已结束写入。 */
    private var finished = false

    /** 是否已释放。 */
    @Volatile
    private var closed = false

    /**
     * 写入 PCM 分片。
     *
     * @param bytes 16 位小端单声道 PCM
     * @author Joker.X
     */
    @Synchronized
    fun write(bytes: ByteArray) {
        if (finished || closed) return
        var offset = 0
        while (offset < bytes.size) {
            val written = track.write(bytes, offset, bytes.size - offset)
            if (written < 0) {
                throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "audio_write_$written")
            }
            if (written == 0) {
                Thread.sleep(WRITE_RETRY_MS)
                continue
            }
            framesWritten += written / BYTES_PER_SAMPLE
            offset += written
        }
        if (!started) {
            track.play()
            started = true
        }
    }

    /**
     * 结束写入。
     *
     * 短音频可能填不满启动阈值，按实际帧数设置启动阈值，不补静音也不截掉正文。
     *
     * @author Joker.X
     */
    @Synchronized
    fun finish() {
        if (finished) return
        finished = true
        if (!started && framesWritten > 0) {
            track.setStartThresholdInFrames(framesWritten.toInt())
            track.play()
            started = true
        }
    }

    /**
     * 等待播放结束。
     *
     * @param timeoutMs 最长等待毫秒数
     * @return 播放头到达末尾时为 true，超时为 false
     * @author Joker.X
     */
    suspend fun awaitDrained(timeoutMs: Long = DRAIN_TIMEOUT_MS): Boolean {
        if (closed) return false
        finish()
        if (framesWritten == 0L) return true
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val position = track.playbackHeadPosition.toLong() and 0xffffffffL
            if (position >= framesWritten) return true
            delay(POLL_INTERVAL_MS)
        }
        return false
    }

    /**
     * 停止并释放音轨。
     *
     * @author Joker.X
     */
    override fun close() {
        if (closed) return
        closed = true
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.release() }
    }

    private companion object {

        /** 采样率。 */
        const val SAMPLE_RATE = 24_000

        /** 每采样字节数。 */
        const val BYTES_PER_SAMPLE = 2

        /** 写入重试间隔毫秒数。 */
        const val WRITE_RETRY_MS = 5L

        /** 播放结束轮询间隔毫秒数。 */
        const val POLL_INTERVAL_MS = 20L

        /** 播放结束最长等待毫秒数。 */
        const val DRAIN_TIMEOUT_MS = 120_000L
    }
}
