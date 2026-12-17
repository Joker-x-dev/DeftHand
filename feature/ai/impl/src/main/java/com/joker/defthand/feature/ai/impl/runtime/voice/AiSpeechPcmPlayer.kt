package com.joker.defthand.feature.ai.impl.runtime.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.io.Closeable
import kotlinx.coroutines.delay

/**
 * PCM 播放器。
 *
 * 云端合成按分片到达，播放器以 24 kHz 单声道 16 位流式写入，写入即按实时节奏阻塞，
 * 不需要把整段音频放入内存。Android 12 及以上在写入完成后按实际总帧数确定启动阈值；
 * 更低版本不调用该平台接口，短音频通过补齐静音帧跨过默认启动阈值。
 * 播放结束以实际播放头位置判定，避免把缓冲中的音频提前判为结束。
 * 写入与结束都在 IO 线程调用。
 *
 * @param output 音轨输出实现
 * @param apiLevel 当前系统 API 级别，用于选择可用的 AudioTrack 启动阈值接口
 * @author Joker.X
 */
internal class AiSpeechPcmPlayer(
    private val output: AiSpeechPcmOutput = AndroidPcmOutput.create(),
    private val apiLevel: Int = Build.VERSION.SDK_INT,
) : Closeable {

    /** 已写入的采样帧数，不包含旧系统兼容补齐的静音帧。 */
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
            val written = output.write(bytes, offset, bytes.size - offset)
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
            output.play()
            started = true
        }
    }

    /**
     * 结束写入。
     *
     * 短音频可能填不满当前启动阈值，结束写入时按实际帧数（不超过缓冲区容量）确定阈值，
     * 不补写正文也不截掉正文；Android 12 以下通过补齐静音帧达到默认启动阈值。
     *
     * @author Joker.X
     */
    @Synchronized
    fun finish() {
        if (finished) return
        finished = true
        if (framesWritten <= 0) return
        if (apiLevel >= Build.VERSION_CODES.S) {
            // 即使已调用 play，AudioTrack 仍需缓冲达到阈值才真正推进播放头；
            // 短句不足默认阈值时，在写入结束后按实际帧数启动。
            val capacity = output.bufferCapacityInFrames.coerceAtLeast(1)
            val threshold = minOf(framesWritten, capacity.toLong())
                .coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
            output.setStartThresholdInFrames(threshold)
        } else {
            // 低版本没有启动阈值设置接口，短音频需以静音帧填满缓冲才能触发起播。
            padLegacyStartThreshold()
        }
        if (!started || output.playState != AudioTrack.PLAYSTATE_PLAYING) output.play()
        started = true
    }

    /**
     * 以静音帧补齐低版本默认启动阈值。
     *
     * 默认阈值等于缓冲区容量，已写满缓冲或写入量超过容量的音频无需补齐；
     * 补齐帧不计入实际音频帧数，播放结束仍按原始正文长度判定。
     *
     * @author Joker.X
     */
    private fun padLegacyStartThreshold() {
        val capacity = output.bufferCapacityInFrames
        if (capacity <= 0 || framesWritten >= capacity) return
        var remaining = capacity - framesWritten
        val silence = ByteArray(LEGACY_SILENCE_BYTES)
        while (remaining > 0) {
            val bytesToWrite = minOf(remaining * BYTES_PER_SAMPLE, silence.size.toLong()).toInt()
            val written = output.write(silence, 0, bytesToWrite)
            if (written < BYTES_PER_SAMPLE) return
            remaining -= written / BYTES_PER_SAMPLE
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
            val position = output.playbackHeadPosition.toLong() and 0xffffffffL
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
        runCatching { output.close() }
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

        /** 低版本补齐启动阈值的单次静音写入字节数。 */
        const val LEGACY_SILENCE_BYTES = 8_192
    }
}

/**
 * PCM 音轨输出契约。
 *
 * 隔离 AudioTrack 平台对象，便于验证不同系统版本的启动阈值与补帧行为。
 *
 * @author Joker.X
 */
internal interface AiSpeechPcmOutput : Closeable {

    /** 缓冲区容量，单位采样帧。 */
    val bufferCapacityInFrames: Int

    /** 当前播放头位置，单位采样帧。 */
    val playbackHeadPosition: Int

    /** 当前播放状态，取值同 AudioTrack.playState。 */
    val playState: Int

    /**
     * 写入 PCM 数据。
     *
     * @param bytes 待写入数据
     * @param offset 起始偏移
     * @param size 写入字节数
     * @return 实际写入的字节数，负数为错误码
     */
    fun write(bytes: ByteArray, offset: Int, size: Int): Int

    /** 开始或恢复播放。 */
    fun play()

    /**
     * 设置开始播放所需的最小缓冲帧数。
     *
     * @param frames 启动阈值帧数
     */
    fun setStartThresholdInFrames(frames: Int)
}

/**
 * Android AudioTrack 输出实现。
 *
 * @author Joker.X
 */
private class AndroidPcmOutput(private val track: AudioTrack) : AiSpeechPcmOutput {

    /** 缓冲区容量。 */
    override val bufferCapacityInFrames: Int get() = track.bufferCapacityInFrames

    /** 当前播放头位置。 */
    override val playbackHeadPosition: Int get() = track.playbackHeadPosition

    /** 当前播放状态。 */
    override val playState: Int get() = track.playState

    /**
     * 写入 PCM 数据。
     *
     * @param bytes 待写入数据
     * @param offset 起始偏移
     * @param size 写入字节数
     * @return 实际写入的字节数
     */
    override fun write(bytes: ByteArray, offset: Int, size: Int): Int = track.write(bytes, offset, size)

    /** 开始播放。 */
    override fun play() {
        track.play()
    }

    /**
     * 设置启动阈值。
     *
     * @param frames 启动阈值帧数
     */
    @RequiresApi(Build.VERSION_CODES.S)
    override fun setStartThresholdInFrames(frames: Int) {
        track.setStartThresholdInFrames(frames)
    }

    /** 暂停、清空缓冲并释放音轨。 */
    override fun close() {
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.release() }
    }

    companion object {

        /**
         * 创建流式音轨输出。
         *
         * @return AudioTrack 输出实现
         * @throws AiSpeechFailure 缓冲区不可用或音轨创建失败时
         * @author Joker.X
         */
        fun create(): AndroidPcmOutput {
            val minimum = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minimum <= 0) {
                throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "audio_track_unavailable")
            }
            val track = runCatching {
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
            return AndroidPcmOutput(track)
        }

        /** 采样率。 */
        private const val SAMPLE_RATE = 24_000

        /** 每采样字节数。 */
        private const val BYTES_PER_SAMPLE = 2
    }
}
