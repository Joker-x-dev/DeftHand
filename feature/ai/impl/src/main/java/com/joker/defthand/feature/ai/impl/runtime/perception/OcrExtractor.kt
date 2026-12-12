package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 光学字符识别提取器。
 *
 * 使用端侧 ML Kit 中文模型（内置拉丁字母），把截图识别为带包围盒的文字元素。
 * OCR 是文本模型对 Compose、Flutter、WebView 等节点树不完整界面的「眼睛」，
 * 定位仍由端侧完成，模型只负责从元素表中选择。
 *
 * @author Joker.X
 */
object OcrExtractor {

    /** 单次识别保留的最大文本元素数量。 */
    private const val MAX_ELEMENTS = 40

    /** 过滤过短噪声文本的最小长度。 */
    private const val MIN_TEXT_LENGTH = 1

    /** 延迟创建的文字识别客户端。 */
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    /**
     * 识别截图中的文字。
     *
     * @param bitmap 界面截图
     * @return 文字元素列表，识别失败时为空
     * @author Joker.X
     */
    suspend fun recognize(bitmap: Bitmap): List<ScreenElement> = suspendCancellableCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { text ->
                if (continuation.isActive) continuation.resume(convert(text))
            }
            .addOnFailureListener {
                if (continuation.isActive) continuation.resume(emptyList())
            }
    }

    /**
     * 把识别结果转换为元素列表。
     *
     * 以行为单位保留文本与包围盒，行是界面文字的自然粒度，避免字符级碎片。
     *
     * @param text 识别结果
     * @return 元素列表
     * @author Joker.X
     */
    private fun convert(text: com.google.mlkit.vision.text.Text): List<ScreenElement> {
        val result = ArrayList<ScreenElement>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val value = line.text?.trim().orEmpty()
                val box = line.boundingBox ?: continue
                if (value.length < MIN_TEXT_LENGTH || box.isEmpty) continue
                result.add(
                    ScreenElement(
                        index = 0,
                        text = value,
                        desc = null,
                        bounds = box,
                        source = ElementSource.OCR,
                        // 文字元素通常即为可操作目标，按可点击处理便于模型选择。
                        clickable = true,
                    )
                )
                if (result.size >= MAX_ELEMENTS) return result
            }
        }
        return result
    }
}