package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import android.content.Context
import android.graphics.Bitmap
import com.joker.defthand.feature.ai.api.runtime.AutomationTargetGateway
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.atomic.AtomicBoolean
import org.webrtc.CapturerObserver
import org.webrtc.JavaI420Buffer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoFrame

/**
 * 小窗虚拟屏视频捕获器。
 *
 * 从共享目标网关读取缩放后的虚拟屏画面，按固定帧率转换为 I420 并交给 WebRTC 编码；
 * 画面来源始终是目标网关的小窗虚拟屏，不读取主屏，也不把主屏作为回退。
 *
 * @param targetGateway 自动化目标网关
 * @param maxEdge 输出画面最大边长
 * @author Joker.X
 */
internal class VoiceControlPipCapturer(
    private val targetGateway: AutomationTargetGateway,
    private val maxEdge: Int = 540,
) : VideoCapturer, AutoCloseable {

    private companion object {
        /** 捕获帧率。 */
        const val FPS = 15
    }

    /** 帧读取线程。 */
    private val worker: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { Thread(it, "VoiceControl-pip-capture") }

    /** 是否正在采集。 */
    private val running = AtomicBoolean(false)

    /** 观察者。 */
    private var observer: CapturerObserver? = null

    /** 采集任务。 */
    private val task = object : Runnable {
        override fun run() {
            if (!running.get()) return
            val startedAt = System.nanoTime()
            val bitmap = runCatching { targetGateway.latestFrameScaled(maxEdge) }.getOrNull()
            if (bitmap != null) {
                val frame = runCatching { toVideoFrame(bitmap, startedAt) }.getOrNull()
                if (frame != null) {
                    runCatching { observer?.onFrameCaptured(frame) }
                    frame.release()
                }
                bitmap.recycle()
            }
            if (running.get()) {
                val elapsed = (System.nanoTime() - startedAt) / 1_000_000
                val delay = (1000L / FPS - elapsed).coerceAtLeast(1L)
                worker.schedule(this, delay, java.util.concurrent.TimeUnit.MILLISECONDS)
            }
        }
    }

    /** 初始化采集器，记录观察者。 */
    override fun initialize(
        surfaceTextureHelper: SurfaceTextureHelper?,
        context: Context?,
        observer: CapturerObserver?,
    ) {
        this.observer = observer
    }

    /** 开始按帧率采集。 */
    override fun startCapture(width: Int, height: Int, fps: Int) {
        if (!running.compareAndSet(false, true)) return
        observer?.onCapturerStarted(true)
        worker.execute(task)
    }

    /** 停止采集并等待任务退出。 */
    override fun stopCapture() {
        if (!running.compareAndSet(true, false)) return
        worker.execute { observer?.onCapturerStopped() }
    }

    /** 输出分辨率由目标画面决定，忽略外部变更。 */
    override fun changeCaptureFormat(width: Int, height: Int, fps: Int) = Unit

    /** 释放线程资源。 */
    override fun dispose() {
        stopCapture()
        worker.shutdownNow()
    }

    /** 是否为屏幕采集。 */
    override fun isScreencast(): Boolean = true

    /** 释放线程资源。 */
    override fun close() = dispose()

    /** 把 ARGB 位图转换为 WebRTC I420 视频帧。 */
    private fun toVideoFrame(bitmap: Bitmap, timestampNs: Long): VideoFrame {
        val width = bitmap.width and 1.inv()
        val height = bitmap.height and 1.inv()
        if (width <= 0 || height <= 0) error("Invalid frame size")
        val argb = IntArray(width * height)
        if (bitmap.width == width && bitmap.height == height) {
            bitmap.getPixels(argb, 0, width, 0, 0, width, height)
        } else {
            val scaled = Bitmap.createScaledBitmap(bitmap, width, height, false)
            scaled.getPixels(argb, 0, width, 0, 0, width, height)
            if (scaled !== bitmap) scaled.recycle()
        }
        val buffer = JavaI420Buffer.allocate(width, height)
        val y = buffer.dataY
        val u = buffer.dataU
        val v = buffer.dataV
        val strideY = buffer.strideY
        val strideU = buffer.strideU
        val strideV = buffer.strideV
        // RGB 转 YUV420P，色度按 2x2 块平均。
        for (row in 0 until height) {
            for (column in 0 until width) {
                val rgb = argb[row * width + column]
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val yValue = (66 * r + 129 * g + 25 * b + 128 shr 8) + 16
                y.put(row * strideY + column, yValue.coerceIn(0, 255).toByte())
            }
        }
        var chromaRow = 0
        var row = 0
        while (row < height) {
            var column = 0
            while (column < width) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                var count = 0
                for (dy in 0 until 2) {
                    for (dx in 0 until 2) {
                        val yy = (row + dy).coerceAtMost(height - 1)
                        val xx = (column + dx).coerceAtMost(width - 1)
                        val rgb = argb[yy * width + xx]
                        rSum += (rgb shr 16) and 0xFF
                        gSum += (rgb shr 8) and 0xFF
                        bSum += rgb and 0xFF
                        count++
                    }
                }
                val rAvg = rSum / count
                val gAvg = gSum / count
                val bAvg = bSum / count
                val uValue = ((-38 * rAvg - 74 * gAvg + 112 * bAvg + 128) shr 8) + 128
                val vValue = ((112 * rAvg - 94 * gAvg - 18 * bAvg + 128) shr 8) + 128
                val chromaX = column / 2
                u.put(chromaRow * strideU + chromaX, uValue.coerceIn(0, 255).toByte())
                v.put(chromaRow * strideV + chromaX, vValue.coerceIn(0, 255).toByte())
                column += 2
            }
            row += 2
            chromaRow++
        }
        // VideoFrame 接管缓冲区所有权，由 frame.release() 统一释放；
        // 提前 release 会让原生编码器与 frame.release 重复回收同一块内存，直接触发 native 崩溃。
        return VideoFrame(buffer, 0, timestampNs)
    }
}
