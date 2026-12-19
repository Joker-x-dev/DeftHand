package com.joker.defthand.feature.ai.impl.runtime.display

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.KeyEvent
import android.view.Surface
import com.joker.defthand.core.automation.display.DisplayHost
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.impl.service.AiPipWindowService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 移植自 Mika（Apache-2.0, Copyright 2026 wangzan101）
 * 原文件：app/src/main/java/com/wangzan101/mika/cap/phone/display/AgentDisplay.kt
 * 改动：建屏改为经 priv-kit 用户服务下发；帧限速与位图复用沿用原实现
 *
 * 小窗虚拟屏会话。
 *
 * 在应用进程持有画面缓冲，虚拟屏本体由特权进程创建；帧经 [ImageReader] 回流后
 * 限速压成预览位图供悬浮窗绘制，全尺寸帧留给识别使用。会话随任务建立与释放，
 * 未建屏时所有查询返回空值。
 *
 * @author Joker.X
 */
object AiDisplaySession {

    /** 未建屏时的屏号。 */
    const val INVALID_DISPLAY = DisplayHost.INVALID_DISPLAY

    /** 预览位图的短边上限（像素）。 */
    private const val PREVIEW_SHORT_SIDE = 320

    /** 帧处理间隔（毫秒），约 10 帧每秒。 */
    private const val FRAME_INTERVAL_MS = 100L

    /** 空帧检测的抽样网格边长。 */
    private const val SAMPLE_GRID = 8

    /** 画面占比检测的抽样网格边长。 */
    private const val AREA_SAMPLE_GRID = 16

    /** 新画面占比低于上一帧该百分比时视为退场动画。 */
    private const val SHRINK_KEEP_PERCENT = 85

    /** 上一张正常画面的不透明占比（百分比的乘积）。 */
    private var lastOpaqueArea = 0

    /** 建屏与释放的互斥锁。 */
    private val mutex = Mutex()

    private val _frames = MutableStateFlow<Bitmap?>(null)

    /** 限速后的预览帧，供悬浮窗绘制。 */
    val frames: StateFlow<Bitmap?> = _frames.asStateFlow()

    private val _displayId = MutableStateFlow(INVALID_DISPLAY)

    /** 当前虚拟屏屏号，未建屏时为 [INVALID_DISPLAY]。 */
    val displayId: StateFlow<Int> = _displayId.asStateFlow()

    /** 当前屏号，供同步读取。 */
    val currentDisplayId: Int get() = _displayId.value

    /** 会话是否已建屏。 */
    val active: Boolean get() = _displayId.value != INVALID_DISPLAY

    /** 虚拟屏逻辑宽度，未建屏时为 0。 */
    val displayWidth: Int get() = geometry().width

    /** 虚拟屏逻辑高度，未建屏时为 0。 */
    val displayHeight: Int get() = geometry().height

    /**
     * 读取当前画面几何。
     *
     * 缓冲尺寸固定为行跨度换算后的宽度与建屏高度，逻辑方向取自虚拟屏当前的显示方向。
     *
     * @return 画面几何
     * @author Joker.X
     */
    private fun geometry(): DisplayFrameGeometry {
        val rotation = runCatching {
            AppRuntimeContext.application.getSystemService(DisplayManager::class.java)
                ?.getDisplay(_displayId.value)
                ?.rotation
        }.getOrNull() ?: Surface.ROTATION_0
        return DisplayFrameGeometry(frameWidth, frameHeight, rotation)
    }

    private val _operable = MutableStateFlow(false)

    /** 是否允许用户在小窗内直接操作虚拟屏。 */
    val operable: StateFlow<Boolean> = _operable.asStateFlow()

    /**
     * 设置小窗是否允许用户直接操作。
     *
     * @param value 是否允许
     * @author Joker.X
     */
    fun setOperable(value: Boolean) {
        _operable.value = value
    }

    /** 画面缓冲。 */
    private var reader: ImageReader? = null

    /** 帧处理线程。 */
    private var thread: HandlerThread? = null

    /** 帧处理线程的 Handler。 */
    private var handler: Handler? = null

    /** 带行填充的整帧位图，宽为行跨度换算后的宽度。 */
    private var fullFrame: Bitmap? = null

    /** 建屏时的缓冲宽度。 */
    private var frameWidth = 0

    /** 建屏时的缓冲高度。 */
    private var frameHeight = 0

    /** 上次处理帧的时刻。 */
    private var lastProcessedAt = 0L


    /** 是否已有一次延迟处理在排队。 */
    private var pending = false

    /** 保护整帧位图的锁。 */
    private val frameLock = Any()

    /** 复用同一份画笔，避免每帧分配。 */
    /**
     * 建立虚拟屏并开始接收画面。
     *
     * 虚拟屏尺寸取主屏真实像素，保持与用户设备一致的显示比例；
     * 建屏失败时清理本地资源并返回 false，调用方据此回退主屏模式。
     *
     * @return 建屏成功时为 true
     * @author Joker.X
     */
    suspend fun acquire(): Boolean = mutex.withLock {
        if (active) return@withLock true
        val metrics = realMetrics()
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val dpi = metrics.densityDpi
        if (width <= 0 || height <= 0 || dpi <= 0) return@withLock false
        val imageReader = runCatching {
            ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        }.getOrNull() ?: return@withLock false
        val displayId = DisplayHost.createDisplay(imageReader.surface, width, height, dpi)
        if (displayId == INVALID_DISPLAY) {
            runCatching { imageReader.close() }
            AppLogger.d("小窗建屏失败", "displayId=$displayId")
            return@withLock false
        }
        val frameThread = HandlerThread("ai-pip-display").apply { start() }
        val frameHandler = Handler(frameThread.looper)
        reader = imageReader
        thread = frameThread
        handler = frameHandler
        frameWidth = width
        frameHeight = height
        lastProcessedAt = 0L
        pending = false
        lastOpaqueArea = 0
        _displayId.value = displayId
        imageReader.setOnImageAvailableListener({ schedule() }, frameHandler)
        // 建屏期间可能已有帧排入，先调度一次再交给监听器。
        frameHandler.post { schedule() }
        AppLogger.d("小窗建屏完成", "displayId=$displayId size=${width}x${height}")
        true
    }

    /**
     * 把应用启动到当前虚拟屏。
     *
     * @param packageName 目标应用包名
     * @return 启动是否成功
     * @author Joker.X
     */
    suspend fun startApp(packageName: String): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        val started = DisplayHost.startApp(displayId, packageName) == DisplayHost.START_OK
        // 记录目标应用，供收起态展示应用图标。
        if (started) {
            _targetPackage.value = packageName
        }
        return started
    }

    private val _targetPackage = MutableStateFlow<String?>(null)

    /** 当前运行在虚拟屏上的目标应用包名，未启动应用时为 null。 */
    val targetPackage: StateFlow<String?> = _targetPackage.asStateFlow()

    /**
     * 取最新一帧的全尺寸画面。
     *
     * @return 画面副本，尚无画面时为 null
     * @author Joker.X
     */
    fun latestFrame(): Bitmap? = synchronized(frameLock) {
        val source = fullFrame ?: return@synchronized null
        val geometry = geometry()
        if (geometry.width <= 0 || geometry.height <= 0) return@synchronized null
        runCatching {
            uprightDisplayFrame(source, geometry, geometry.width)
        }.getOrNull()
    }

    /**
     * 取按最大边缩放后的逻辑画面，供语音操控编码使用。
     *
     * 只从整帧缓冲直接缩放到目标尺寸，不额外生成全尺寸中间图；
     * 调用方负责回收返回位图。
     *
     * @param maxEdge 输出画面最大边长
     * @return 缩放后的画面，尚无画面或尺寸非法时为 null
     */
    fun latestFrameScaled(maxEdge: Int): Bitmap? = synchronized(frameLock) {
        if (maxEdge <= 0) return null
        val source = fullFrame ?: return null
        val geometry = geometry()
        if (geometry.width <= 0 || geometry.height <= 0) return null
        val maxWidth = if (geometry.width >= geometry.height) {
            maxEdge
        } else {
            (maxEdge.toLong() * geometry.width / geometry.height).toInt().coerceAtLeast(1)
        }
        runCatching { uprightDisplayFrame(source, geometry, maxWidth) }.getOrNull()
    }

    /**
     * 向虚拟屏注入一次长按。
     *
     * @param x 逻辑横坐标
     * @param y 逻辑纵坐标
     * @param durationMs 按压时长
     * @return 注入成功时为 true
     */
    suspend fun longPress(x: Int, y: Int, durationMs: Long): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        val duration = durationMs.coerceIn(100L, 3000L)
        return DisplayHost.injectStroke(
            displayId = displayId,
            xs = intArrayOf(x, x),
            ys = intArrayOf(y, y),
            times = longArrayOf(0L, duration),
        )
    }

    /**
     * 向虚拟屏注入一次按键。
     *
     * @param keyCode Android 键码
     * @return 注入成功时为 true
     */
    suspend fun pressKey(keyCode: Int): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        return DisplayHost.injectKey(displayId, keyCode)
    }

    /**
     * 向虚拟屏注入一次点击。
     *
     * @param x 逻辑横坐标
     * @param y 逻辑纵坐标
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun tap(x: Int, y: Int): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        return DisplayHost.injectStroke(
            displayId = displayId,
            xs = intArrayOf(x, x),
            ys = intArrayOf(y, y),
            times = longArrayOf(0L, 60L),
        )
    }

    /**
     * 向虚拟屏注入一次滑动。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param durationMs 滑动时长
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        val duration = durationMs.coerceIn(100L, 1500L)
        val steps = 6
        val xs = IntArray(steps + 1)
        val ys = IntArray(steps + 1)
        val times = LongArray(steps + 1)
        for (index in 0..steps) {
            val fraction = index.toFloat() / steps
            xs[index] = (x1 + (x2 - x1) * fraction).toInt()
            ys[index] = (y1 + (y2 - y1) * fraction).toInt()
            times[index] = (duration * fraction).toLong()
        }
        return DisplayHost.injectStroke(displayId, xs, ys, times)
    }

    /**
     * 向虚拟屏注入一次返回键。
     *
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun back(): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY) return false
        return DisplayHost.injectKey(displayId, KeyEvent.KEYCODE_BACK)
    }

    /**
     * 把文字输入到虚拟屏上的输入框。
     *
     * 虚拟屏上没有可用的输入法，改走剪贴板：先写入系统剪贴板，再向当前焦点注入 Ctrl+V。
     * 注入前调用方需先把焦点落到目标输入框上。
     *
     * @param text 待输入文本
     * @return 注入成功时为 true
     * @author Joker.X
     */
    suspend fun inputText(text: String): Boolean {
        val displayId = _displayId.value
        if (displayId == INVALID_DISPLAY || text.isEmpty()) return false
        val clipboard = AppRuntimeContext.application
            .getSystemService(ClipboardManager::class.java) ?: return false
        val written = runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText("defthand", text))
            true
        }.getOrDefault(false)
        if (!written) return false
        return DisplayHost.injectKey(
            displayId = displayId,
            keyCode = KeyEvent.KEYCODE_V,
            metaState = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON,
        )
    }

    /**
     * 释放虚拟屏并清理本地资源。
     *
     * @author Joker.X
     */
    suspend fun release() {
        mutex.withLock {
            val displayId = _displayId.value
            _displayId.value = INVALID_DISPLAY
            if (displayId != INVALID_DISPLAY) {
                runCatching { DisplayHost.releaseDisplay(displayId) }
                    .onFailure { AppLogger.d("释放小窗虚拟屏失败", it) }
            }
            handler?.removeCallbacksAndMessages(null)
            handler = null
            runCatching { reader?.close() }
            reader = null
            thread?.quitSafely()
            thread = null
            synchronized(frameLock) {
                fullFrame?.recycle()
                fullFrame = null
            }
            frameWidth = 0
            frameHeight = 0
            _frames.value = null
            // 会话释放后画面不再产生，悬浮窗必须同时关闭，否则只剩一块空白窗口。
            AiPipWindowService.stop()
        }
    }

    /**
     * 调度一次帧处理。
     *
     * 限速到固定间隔，间隔内的新帧由取最新帧时丢弃，避免处理积压。
     *
     * @author Joker.X
     */
    private fun schedule() {
        if (pending || !active) return
        pending = true
        val frameHandler = handler ?: return
        val wait = lastProcessedAt + FRAME_INTERVAL_MS - SystemClock.uptimeMillis()
        if (wait > 0) frameHandler.postDelayed(processTask, wait) else frameHandler.post(processTask)
    }

    /** 帧处理任务。 */
    private val processTask = Runnable {
        pending = false
        lastProcessedAt = SystemClock.uptimeMillis()
        processLatest()
    }

    /**
     * 取最新一帧并发布预览。
     *
     * @author Joker.X
     */
    private fun processLatest() {
        if (!active) return
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull() ?: return
        try {
            val plane = image.planes.firstOrNull() ?: return
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            if (pixelStride <= 0 || rowStride <= 0) return
            val strideWidth = rowStride / pixelStride
            if (strideWidth <= 0) return
            val height = image.height
            val width = image.width
            if (height <= 0 || width <= 0) return
            val preview = synchronized(frameLock) {
                var buffer = fullFrame
                if (buffer == null || buffer.width != strideWidth || buffer.height != height) {
                    buffer?.recycle()
                    buffer = Bitmap.createBitmap(strideWidth, height, Bitmap.Config.ARGB_8888)
                    fullFrame = buffer
                }
                buffer.copyPixelsFromBuffer(plane.buffer.rewind())
                uprightDisplayFrame(buffer, geometry(), PREVIEW_SHORT_SIDE)
            }
            // 虚拟屏缓冲区被清空时整帧不透明度为零，直接绘制会得到一块白屏；
            // 有效画面（含纯白页面）不透明度恒为 255，据此丢弃空帧并保留上一张有效画面。
            if (!hasOpaquePixel(preview)) return
            // 应用关闭时窗口一边缩小一边退场，此时抓到的帧只剩半块画面；
            // 与上一张正常画面相比不透明区域明显变小就丢弃，保留上一张完整画面。
            val area = opaqueArea(preview)
            if (area * 100 < lastOpaqueArea * SHRINK_KEEP_PERCENT) return
            lastOpaqueArea = area
            _frames.value = preview
        } catch (error: Throwable) {
            AppLogger.d("小窗取帧失败", error)
        } finally {
            runCatching { image.close() }
        }
    }

    /**
     * 估算画面中不透明像素的外接区域面积。
     *
     * 按固定网格抽样，只用于比较前后两帧的画面占比，不做逐像素扫描。
     *
     * @param bitmap 预览位图
     * @return 不透明区域占整帧的比例，0 到 1
     * @author Joker.X
     */
    private fun opaqueArea(bitmap: Bitmap): Int {
        val stepX = (bitmap.width / AREA_SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (bitmap.height / AREA_SAMPLE_GRID).coerceAtLeast(1)
        var left = bitmap.width
        var top = bitmap.height
        var right = 0
        var bottom = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (bitmap.getPixel(x, y) ushr 24 != 0) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
                x += stepX
            }
            y += stepY
        }
        if (right <= left || bottom <= top) return 0
        return ((right - left) * 100 / bitmap.width) * ((bottom - top) * 100 / bitmap.height)
    }

    /**
     * 判断帧是否包含不透明像素。
     *
     * 按固定网格抽样，避免逐像素扫描整帧；仅用于区分「缓冲区已清空」与「真实画面」。
     *
     * @param bitmap 待检测的预览位图
     * @return 存在不透明像素时为 true
     * @author Joker.X
     */
    private fun hasOpaquePixel(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (bitmap.height / SAMPLE_GRID).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (bitmap.getPixel(x, y) ushr 24 != 0) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }


    /**
     * 按短边上限生成预览位图。
     *
     * 整帧可能带行填充，只取逻辑宽高区域绘制，避免预览右侧出现噪点。
     *
     * @param source 整帧位图
     * @param width 逻辑宽度
     * @param height 逻辑高度
     * @return 预览位图
     * @author Joker.X
     */
    /**
     * 读取主屏真实像素与密度。
     *
     * @return 主屏显示参数
     * @author Joker.X
     */
    private fun realMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val manager = AppRuntimeContext.application
            .getSystemService(DisplayManager::class.java)
        manager?.getDisplay(Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
            val fallback = AppRuntimeContext.application.resources.displayMetrics
            metrics.setTo(fallback)
        }
        return metrics
    }
}
