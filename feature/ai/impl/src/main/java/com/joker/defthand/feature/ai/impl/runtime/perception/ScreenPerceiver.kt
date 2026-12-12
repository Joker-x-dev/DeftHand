package com.joker.defthand.feature.ai.impl.runtime.perception

import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.impl.runtime.screen.AiScreenSource
import com.joker.defthand.feature.ai.impl.runtime.screen.MainScreenSource
import kotlinx.coroutines.delay

/**
 * 屏幕感知器。
 *
 * 按识别模式采集界面：节点模式下只读节点树；视觉模式下只截图识别；
 * 综合模式先读节点树，节点不足时再截图识别作为兜底。
 *
 * @author Joker.X
 */
object ScreenPerceiver {

    /** 触发视觉兜底的节点质量阈值：低于该值时节点树不足以支撑操作。 */
    private const val VISION_TRIGGER_THRESHOLD = 0.5f

    /** 稳定判定的默认超时（毫秒）。 */
    private const val SETTLE_TIMEOUT_MS = 1000L

    /** 稳定判定的轮询间隔（毫秒）。 */
    private const val SETTLE_INTERVAL_MS = 150L

    /**
     * 采集当前界面。
     *
     * @param mode 识别模式
     * @param vision 当前模型是否具备视觉能力；为 false 时不生成标注截图，仅用 OCR 补元素表
     * @return 观察结果
     * @author Joker.X
     */
    suspend fun perceive(
        source: AiScreenSource = MainScreenSource,
        mode: RecognitionMode = RecognitionMode.AUTO,
        vision: Boolean = true,
        maxElements: Int = NodeExtractor.DEFAULT_MAX_ELEMENTS,
    ): ScreenObservation {
        val startNanos = System.nanoTime()
        // 单次感知只读一次根节点，元素采集与前台包名共用，避免重复 IPC。
        val root = source.root()
        val nodes = if (mode == RecognitionMode.VISION) emptyList() else NodeExtractor.collect(root, maxElements)
        val collectMs = (System.nanoTime() - startNanos) / 1_000_000L
        val packageName = root?.packageName?.toString().orEmpty()
        // 节点模式始终只用节点；视觉模式始终只用截图；综合模式按节点质量决定是否兜底。
        val needVision = when (mode) {
            RecognitionMode.NODE -> false
            RecognitionMode.VISION -> true
            RecognitionMode.AUTO -> ElementQualityScorer.score(nodes) < VISION_TRIGGER_THRESHOLD
        }
        var imageBase64: String? = null
        var capturedBitmap: android.graphics.Bitmap? = null
        var screenshotMs = 0L
        var ocrMs = 0L
        var encodeMs = 0L
        val elements = if (!needVision) {
            // 节点模式同样留一张画面：执行过程回看需要看到当时的界面。
            runCatching { source.screenshot() }.getOrNull()?.let {
                capturedBitmap = it
                if (vision) imageBase64 = ScreenImageEncoder.encode(it, nodes)
            }
            nodes
        } else {
            val screenshotStart = System.nanoTime()
            val bitmap = source.screenshot()
            screenshotMs = (System.nanoTime() - screenshotStart) / 1_000_000L
            capturedBitmap = bitmap
            if (bitmap == null) {
                nodes
            } else {
                val ocrStart = System.nanoTime()
                val ocr = OcrExtractor.recognize(bitmap)
                ocrMs = (System.nanoTime() - ocrStart) / 1_000_000L
                // 节点为空时（虚拟屏常见）只有 OCR 元素，同样要按顺序编号，否则整表都是 0。
                val fused = if (nodes.isEmpty()) {
                    ElementFusion.renumber(ocr)
                } else {
                    ElementFusion.merge(nodes, ocr)
                }
                // 标注截图仅供多模态模型使用；纯文本模型只取 OCR 元素表，跳过编码省时省内存。
                if (vision) {
                    val encodeStart = System.nanoTime()
                    imageBase64 = ScreenImageEncoder.encode(bitmap, fused)
                    encodeMs = (System.nanoTime() - encodeStart) / 1_000_000L
                }
                fused
            }
        }
        // 虚拟屏链路缺节点、少画面时模型只能空转，这里保留每轮采集结果便于定位。
        AppLogger.d(
            "感知：virtual=${source.isVirtual} root=${root != null} nodes=${nodes.size} " +
                "vision=${needVision} bitmap=${capturedBitmap != null} ocr=${ocrMs}ms",
        )
        // 分阶段耗时打点：定位感知瓶颈（节点采集 / 截图 / OCR / 编码）。
        return ScreenObservation(
            packageName = packageName,
            elements = elements,
            table = ScreenDescriber.describe(elements),
            signature = buildSignature(packageName, elements),
            imageBase64 = imageBase64,
            screenshot = capturedBitmap,
        )
    }

    /**
     * 读取当前界面的节点签名。
     *
     * 仅采集节点树与前台包名，不含截图与 OCR，用于低成本判定界面是否发生变化。
     *
     * @return 界面签名
     * @author Joker.X
     */
    fun nodeSignature(source: AiScreenSource = MainScreenSource): String {
        val root = source.root()
        val nodes = NodeExtractor.collect(root)
        val packageName = root?.packageName?.toString().orEmpty()
        return buildSignature(packageName, nodes)
    }

    /**
     * 等待界面稳定后采集完整观察。
     *
     * 以节点签名为稳定依据：连续两次签名一致即认为界面稳定，返回完整观察；
     * 超时则直接返回当前观察，避免在持续动画界面（视频、加载条）上无限等待。
     *
     * @param mode 识别模式
     * @param vision 当前模型是否具备视觉能力
     * @param maxElements 最大元素数量
     * @param timeoutMs 稳定等待超时（毫秒）
     * @param intervalMs 稳定轮询间隔（毫秒）
     * @return 观察结果
     * @author Joker.X
     */
    suspend fun perceiveSettled(
        source: AiScreenSource = MainScreenSource,
        mode: RecognitionMode = RecognitionMode.AUTO,
        vision: Boolean = true,
        maxElements: Int = NodeExtractor.DEFAULT_MAX_ELEMENTS,
        timeoutMs: Long = SETTLE_TIMEOUT_MS,
        intervalMs: Long = SETTLE_INTERVAL_MS,
    ): ScreenObservation {
        val startNanos = System.nanoTime()
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastSignature = nodeSignature(source)
        while (System.currentTimeMillis() < deadline) {
            delay(intervalMs)
            val current = nodeSignature(source)
            if (current == lastSignature) break
            lastSignature = current
        }
        return perceive(source, mode, vision, maxElements)
    }

    /**
     * 构建界面签名。
     *
     * 由包名与元素标签拼接，用于判断相邻两步是否停留在同一界面。
     *
     * @param packageName 前台包名
     * @param elements 元素列表
     * @return 界面签名
     * @author Joker.X
     */
    private fun buildSignature(packageName: String, elements: List<ScreenElement>): String {
        return packageName + "#" + elements.joinToString("|") { it.label }
    }
}