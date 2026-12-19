package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import android.util.Log
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import org.webrtc.EglBase
import org.webrtc.EncodedImage
import org.webrtc.HardwareVideoEncoderFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpSender
import org.webrtc.VideoCodecInfo
import org.webrtc.VideoCodecStatus
import org.webrtc.VideoEncoder
import org.webrtc.VideoEncoderFactory
import org.webrtc.VideoFrame

/**
 * Skydive 编码帧时间戳注入。
 *
 * 在首个编码切片前插入 STIME v3 user_data_unregistered SEI，回传本机单调时间戳，
 * 供远端标识其操作所基于的画面；仅处理 H.264 编码帧。
 *
 * @author Joker.X
 */
internal object VoiceControlFrameTiming {

    /** STIME 载荷前缀。 */
    private val header =
        "0528768bb58b6d65473fa68d5354494d4503".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    /** 插入 SEI 预留的直接缓冲区头空间。 */
    const val HEADROOM = 72

    /**
     * 生成带时间戳 SEI 的编码样本。
     *
     * @param input 原始 H.264 编码数据
     * @param ms 帧时间戳毫秒
     * @param elapsedUs 相对会话开始经过的微秒数
     * @param out 复用的直接缓冲区
     * @return 带 SEI 的样本视图
     */
    fun timedSample(
        input: ByteBuffer,
        ms: Long,
        elapsedUs: Long,
        out: ByteBuffer = ByteBuffer.allocateDirect(input.remaining() + HEADROOM),
    ): ByteBuffer {
        val sample = input.slice()
        val cut = (0 until sample.limit() - 3).firstOrNull { index ->
            sample.get(index).toInt() == 0 && sample.get(index + 1).toInt() == 0 &&
                sample.get(index + 2).toInt() == 1 &&
                (sample.get(index + 3).toInt() and 31) in 1..5
        } ?: error("Missing H.264 slice")
        val at = if (cut > 0 && sample.get(cut - 1).toInt() == 0) cut - 1 else cut
        val fraction = (((ms % 1000) shl 32) + 999) / 1000
        val payload = ByteBuffer.allocate(42)
            .put(header)
            .putInt((ms / 1000).toInt())
            .putInt(fraction.toInt())
            .putLong(elapsedUs)
            .putLong(Long.MIN_VALUE)
            .array()
        out.clear()
        out.put(sample.duplicate().apply { limit(at) }).putInt(1).put(6)
        var zeros = 0
        for (byte in payload) {
            if (zeros == 2 && (byte.toInt() and 255) <= 3) {
                out.put(3)
                zeros = 0
            }
            out.put(byte)
            zeros = if (byte.toInt() == 0) zeros + 1 else 0
        }
        out.put(0x80.toByte()).put(sample.apply { position(at) })
        // JNI 会读取整个直接缓冲区容量，编码样本必须按实际写入长度翻转。
        out.flip()
        return out.slice()
    }
}

/**
 * 语音操控视频编码器工厂。
 *
 * 只提供 H.264 编码，编码完成后注入帧时间戳并按帧关联窗口代次，
 * 供协议层校验当前帧所属窗口。
 *
 * @param context EGL 上下文
 * @param generation 当前窗口代次提供器
 * @param frame 帧完成回调，参数为窗口代次、时间戳、宽、高
 * @param failed 编码失败回调
 * @author Joker.X
 */
internal class VoiceControlVideoEncoderFactory(
    context: EglBase.Context,
    private val generation: () -> Long,
    private val frame: (Long, Long, Int, Int) -> Unit,
    private val failed: () -> Unit,
) : VideoEncoderFactory {

    /** 硬件编码器工厂，仅启用 H.264。 */
    private val factory = HardwareVideoEncoderFactory(context, false, false)

    /** 会话开始单调时间。 */
    private val start = System.nanoTime()

    /** 与 WebRTC 时钟对齐的 NTP 基准。 */
    private val ntp = System.currentTimeMillis() + 2_208_988_800_000L

    /** 返回受支持的 H.264 编码器列表。 */
    override fun getSupportedCodecs(): Array<VideoCodecInfo> =
        factory.supportedCodecs.filter { it.name == "H264" }.toTypedArray()

    /** 创建 H.264 编码器并包装帧时间戳回调。 */
    override fun createEncoder(codec: VideoCodecInfo): VideoEncoder? {
        if (codec.name != "H264") return null
        val encoder = factory.createEncoder(codec) ?: return null
        return object : VideoEncoder by encoder {
            /** WebRTC 释放上一帧后复用的直接缓冲区。 */
            private val spare = AtomicReference<ByteBuffer>()

            /** 捕获时间毫秒到窗口代次的映射。 */
            private val inputs = ConcurrentHashMap<Long, Long>()

            /** 编码前记录帧所属窗口代次。 */
            override fun encode(frame: VideoFrame, info: VideoEncoder.EncodeInfo): VideoCodecStatus {
                if (inputs.size > 64) inputs.clear()
                inputs[frame.timestampNs / 1_000_000] = generation()
                return encoder.encode(frame, info)
            }

            /** 初始化编码器并在编码结果上注入时间戳 SEI。 */
            override fun initEncode(
                settings: VideoEncoder.Settings,
                callback: VideoEncoder.Callback,
            ): VideoCodecStatus = encoder.initEncode(settings) { image, info ->
                try {
                    val elapsed = (System.nanoTime() - start) / 1000
                    val stamp = ntp + elapsed / 1000
                    val needed = image.buffer.remaining() + VoiceControlFrameTiming.HEADROOM
                    val storage = spare.getAndSet(null)?.takeIf { it.capacity() >= needed }
                        ?: ByteBuffer.allocateDirect(needed)
                    val data = VoiceControlFrameTiming.timedSample(image.buffer, stamp, elapsed, storage)
                    val timed = EncodedImage.builder().setBuffer(data) {
                        spare.compareAndSet(null, storage)
                    }
                        .setEncodedWidth(image.encodedWidth)
                        .setEncodedHeight(image.encodedHeight)
                        .setCaptureTimeNs(image.captureTimeNs)
                        .setRotation(image.rotation)
                        .setFrameType(image.frameType)
                        .setQp(image.qp)
                        .createEncodedImage()
                    try {
                        val epoch = inputs.remove(image.captureTimeNs / 1_000_000)
                        if (epoch != null && epoch >= 0) {
                            frame(epoch, stamp, image.encodedWidth, image.encodedHeight)
                        }
                        callback.onEncodedFrame(timed, info)
                    } finally {
                        timed.release()
                    }
                } catch (_: Exception) {
                    failed()
                }
            }
        }
    }

    companion object {

        /** 日志标签。 */
        private const val TAG = "VoiceControlVideo"

        /** 捕获帧率上限。 */
        const val MAX_FPS = 30

        /**
         * 计算双向均衡的捕获尺寸，保证 H.264 宽高为偶数。
         *
         * @param width 源宽
         * @param height 源高
         * @return 目标宽高
         */
        fun captureSize(width: Int, height: Int): Pair<Int, Int> {
            val longEdge = 270 * maxOf(width, height) / minOf(width, height) * 2
            return if (width > height) longEdge to 540 else 540 to longEdge
        }

        /**
         * 配置发送端降级策略与码率上限。
         *
         * @param sender 视频发送端
         */
        fun configure(sender: RtpSender) {
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            params.encodings.forEach { it.maxBitrateBps = 1_500_000 }
            if (!sender.setParameters(params)) Log.w(TAG, "Using WebRTC default rate control")
        }
    }
}
