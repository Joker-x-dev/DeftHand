package com.joker.defthand.feature.ai.impl.runtime.voice

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * PCM 播放器兼容性测试。
 *
 * 覆盖 Android 12 以下的静音补齐启动路径、Android 12 及以上的启动阈值设置路径，
 * 以及结束写入的幂等与边界帧数处理。
 *
 * @author Joker.X
 */
class AiSpeechPcmPlayerTest {

    /** Android 12 以下设置启动阈值不会调用平台接口，短音频以静音帧补齐到缓冲区容量。 */
    @Test
    fun legacyShortAudioPadsSilenceInsteadOfSettingThreshold() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 30)
        val audio = byteArrayOf(1, 0, 2, 0)
        player.write(audio)
        player.finish()

        assertFalse(output.thresholdSet)
        assertEquals(1, output.playCalls)
        assertEquals(8, output.totalBytesWritten / 2)
        assertContentEquals(audio, output.bytes.take(4).toByteArray())
        assertTrue(output.bytes.drop(4).all { byte -> byte == 0.toByte() })
    }

    /** 低版本已写入超过缓冲区容量时无需补齐静音帧。 */
    @Test
    fun legacyLongAudioDoesNotPad() {
        val output = FakeOutput(capacity = 4)
        val player = AiSpeechPcmPlayer(output, apiLevel = 30)
        player.write(ByteArray(16))
        player.finish()

        assertFalse(output.thresholdSet)
        assertEquals(16, output.totalBytesWritten)
        assertEquals(1, output.playCalls)
    }

    /** Android 12 及以上短音频按实际音频帧数设置启动阈值，不写静音帧。 */
    @Test
    fun modernShortAudioSetsActualFrameThreshold() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 31)
        player.write(ByteArray(4))
        player.finish()

        assertEquals(2, output.threshold)
        assertEquals(4, output.totalBytesWritten)
        assertEquals(1, output.playCalls)
    }

    /** Android 12 及以上阈值不超过缓冲区容量，避免写入进度超过容量后设置非法阈值。 */
    @Test
    fun modernThresholdIsCappedAtBufferCapacity() {
        val output = FakeOutput(capacity = 5)
        val player = AiSpeechPcmPlayer(output, apiLevel = 35)
        player.write(ByteArray(24))
        player.finish()

        assertEquals(5, output.threshold)
    }

    /** 重复结束写入不重复设置阈值或补写静音，结束后的写入被忽略。 */
    @Test
    fun finishIsIdempotent() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 31)
        player.write(ByteArray(4))
        player.finish()
        val written = output.totalBytesWritten
        player.finish()
        player.write(ByteArray(4))

        assertEquals(written, output.totalBytesWritten)
        assertEquals(1, output.thresholdSetCount)
        assertEquals(1, output.playCalls)
    }

    /** 没有音频帧时结束写入不启动播放。 */
    @Test
    fun finishWithoutAudioDoesNotPlay() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 31)
        player.finish()

        assertEquals(0, output.playCalls)
        assertFalse(output.thresholdSet)
        assertEquals(0, output.totalBytesWritten)
    }

    /** 已开始播放且处于播放态时结束写入不重复调用 play。 */
    @Test
    fun finishDoesNotReplayAlreadyPlayingTrack() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 31)
        player.write(ByteArray(4))
        output.playState = PLAYSTATE_PLAYING
        player.finish()

        assertEquals(1, output.playCalls)
        assertEquals(2, output.threshold)
    }

    /** 关闭播放器只释放一次底层音轨。 */
    @Test
    fun closeReleasesOutputOnce() {
        val output = FakeOutput(capacity = 8)
        val player = AiSpeechPcmPlayer(output, apiLevel = 31)
        player.close()
        player.close()
        player.write(ByteArray(4))
        player.finish()

        assertEquals(1, output.closeCalls)
        assertEquals(0, output.totalBytesWritten)
        assertEquals(0, output.playCalls)
    }

    /** 音频输出替身。 */
    private class FakeOutput(val capacity: Int) : AiSpeechPcmOutput {

        /** 已写入字节，按调用顺序追加。 */
        val bytes = mutableListOf<Byte>()

        /** 写入总字节数。 */
        val totalBytesWritten: Int get() = bytes.size

        /** 是否调用过启动阈值设置。 */
        var thresholdSet = false

        /** 最近一次设置的启动阈值。 */
        var threshold = 0

        /** 设置启动阈值的次数。 */
        var thresholdSetCount = 0

        /** 调用播放次数。 */
        var playCalls = 0

        /** 调用关闭次数。 */
        var closeCalls = 0

        /** 模拟播放状态。 */
        override var playState = PLAYSTATE_STOPPED

        override val bufferCapacityInFrames: Int get() = capacity

        override val playbackHeadPosition: Int get() = 0

        override fun write(bytes: ByteArray, offset: Int, size: Int): Int {
            val accepted = minOf(size, 4096)
            for (index in offset until offset + accepted) this.bytes.add(bytes[index])
            return accepted
        }

        override fun play() {
            playCalls += 1
            playState = PLAYSTATE_PLAYING
        }

        override fun setStartThresholdInFrames(frames: Int) {
            thresholdSet = true
            thresholdSetCount += 1
            threshold = frames
        }

        override fun close() {
            closeCalls += 1
        }
    }

    private companion object {
        /** 模拟播放状态。 */
        const val PLAYSTATE_STOPPED = 1

        /** 模拟播放状态。 */
        const val PLAYSTATE_PLAYING = 3
    }
}
