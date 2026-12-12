package com.joker.defthand.feature.ai.impl.runtime.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 语音录音器。
 *
 * 以 16 kHz 单声道 16 位采集，分片写入通道供流式识别消费，同时输出归一化音量供界面与本地停顿判定使用。
 * 录音循环在 IO 线程阻塞读取，[finish] 通过停止录音解除阻塞，由采集协程唯一释放实例。
 *
 * @author Joker.X
 */
internal class AiSpeechRecorder {

    /** 音频分片通道，录音结束时关闭。 */
    val frames = Channel<ByteArray>(CAPACITY)

    /** 归一化音量，0 到 1。 */
    private val _level = MutableStateFlow(0f)

    /** 对外暴露的归一化音量。 */
    val level: StateFlow<Float> = _level.asStateFlow()

    /** 是否已请求结束。 */
    private val finishing = AtomicBoolean(false)

    /** 录音实例。 */
    @Volatile
    private var record: AudioRecord? = null

    /**
     * 采集音频，直到结束或失败。
     *
     * @throws AiSpeechFailure 录音设备不可用或读取失败时
     * @author Joker.X
     */
    @SuppressLint("MissingPermission")
    suspend fun capture() = withContext(Dispatchers.IO) {
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "unsupported_audio_format")
        }
        val audio = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimum, FRAME_BYTES * 2),
        )
        record = audio
        try {
            if (audio.state != AudioRecord.STATE_INITIALIZED) {
                throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "record_init_failed")
            }
            audio.startRecording()
            if (audio.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "record_start_failed")
            }
            var total = 0
            while (!finishing.get() && total < MAX_BYTES) {
                val frame = ByteArray(minOf(FRAME_BYTES, MAX_BYTES - total))
                val count = audio.read(frame, 0, frame.size)
                if (count <= 0) {
                    if (finishing.get()) break
                    throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "record_read_failed")
                }
                if (count % 2 != 0) {
                    throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, detail = "record_alignment")
                }
                val bytes = if (count == frame.size) frame else frame.copyOf(count)
                _level.value = levelOf(bytes)
                val sent = frames.trySend(bytes)
                if (sent.isFailure) {
                    if (sent.isClosed) break
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "record_backpressure")
                }
                total += count
            }
        } finally {
            finishing.set(true)
            record = null
            _level.value = 0f
            runCatching { audio.release() }
            frames.close()
        }
    }

    /** 请求结束采集。 */
    fun finish() {
        finishing.set(true)
        // stop 解除阻塞读取；实例由采集协程在 finally 中释放。
        runCatching { record?.stop() }
    }

    /** 取消采集并丢弃剩余分片。 */
    fun cancel() {
        finish()
        frames.cancel()
    }

    /**
     * 计算归一化音量。
     *
     * @param bytes 16 位小端 PCM 分片
     * @return 0 到 1 的音量
     * @author Joker.X
     */
    private fun levelOf(bytes: ByteArray): Float {
        var energy = 0.0
        var index = 0
        while (index + 1 < bytes.size) {
            val sample = ((bytes[index].toInt() and 0xff) or (bytes[index + 1].toInt() shl 8)).toShort()
            energy += sample.toDouble() * sample.toDouble()
            index += 2
        }
        val samples = bytes.size / 2
        if (samples == 0) return 0f
        return (sqrt(energy / samples) / LEVEL_CEILING).toFloat().coerceIn(0f, 1f)
    }

    internal companion object {

        /** 采样率。 */
        const val RATE = 16_000

        /** 单帧字节数，约 200 毫秒。 */
        const val FRAME_BYTES = 6_400

        /** 单次录音上限，60 秒。 */
        const val MAX_BYTES = RATE * 2 * 60

        /** 分片通道容量。 */
        const val CAPACITY = 16

        /** 音量归一化上限。 */
        const val LEVEL_CEILING = 4_000.0
    }
}

/**
 * PCM 转 WAV 容器。
 *
 * @param pcm 16 位小端单声道 PCM
 * @return WAV 字节
 * @author Joker.X
 */
internal fun pcmToWav(pcm: ByteArray): ByteArray = ByteBuffer.allocate(WAV_HEADER_BYTES + pcm.size)
    .order(ByteOrder.LITTLE_ENDIAN)
    .apply {
        put("RIFF".toByteArray())
        putInt(36 + pcm.size)
        put("WAVEfmt ".toByteArray())
        putInt(16)
        putShort(1)
        putShort(1)
        putInt(AiSpeechRecorder.RATE)
        putInt(AiSpeechRecorder.RATE * 2)
        putShort(2)
        putShort(16)
        put("data".toByteArray())
        putInt(pcm.size)
        put(pcm)
    }
    .array()

/**
 * 汇聚全部分片为 WAV。
 *
 * @param frames 音频分片通道
 * @return WAV 字节
 * @throws AiSpeechFailure 没有录到语音时
 * @author Joker.X
 */
internal suspend fun collectSpeechWav(frames: kotlinx.coroutines.channels.ReceiveChannel<ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    for (frame in frames) {
        out.write(frame)
    }
    if (out.size() == 0) {
        throw AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, detail = "no_audio")
    }
    return pcmToWav(out.toByteArray())
}

/**
 * WAV 头字节数。
 *
 * @author Joker.X
 */
internal const val WAV_HEADER_BYTES = 44
