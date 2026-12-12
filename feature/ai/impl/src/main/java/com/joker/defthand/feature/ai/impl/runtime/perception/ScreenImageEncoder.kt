package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * 截图为多模态模型准备的编码器。
 *
 * 在截图上按元素编号绘制红框，便于多模态模型把图上目标与文本元素表对应；
 * 随后降采样并压缩为 JPEG、Base64 编码，控制体积与请求开销。
 *
 * @author Joker.X
 */
object ScreenImageEncoder {

    /** 图片最长边上限，超过则等比缩小。 */
    private const val MAX_LONG_SIDE = 1080

    /** JPEG 压缩质量。 */
    private const val JPEG_QUALITY = 55

    /** 编号框描边宽度。 */
    private const val STROKE_WIDTH = 4f

    /** 编号文字大小。 */
    private const val LABEL_TEXT_SIZE = 32f

    /**
     * 把截图连同元素编号编码为 Base64 JPEG。
     *
     * @param bitmap 原始截图
     * @param elements 当轮元素列表
     * @return Base64 字符串，编码失败时为 null
     * @author Joker.X
     */
    fun encode(bitmap: Bitmap, elements: List<ScreenElement>): String? = runCatching {
        val annotated = annotate(bitmap, elements)
        val scaled = downscale(annotated, MAX_LONG_SIDE)
        val stream = ByteArrayOutputStream()
        if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) return null
        Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    /**
     * 在截图上绘制元素编号红框。
     *
     * 截图可能来自硬件位图，先复制为可写 ARGB_8888，复制失败时退回原图。
     *
     * @param bitmap 原始截图
     * @param elements 元素列表
     * @return 标注后的位图
     * @author Joker.X
     */
    private fun annotate(bitmap: Bitmap, elements: List<ScreenElement>): Bitmap {
        val output = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return bitmap
        if (elements.isEmpty()) return output
        val canvas = Canvas(output)
        val boxPaint = Paint().apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = STROKE_WIDTH
            isAntiAlias = true
        }
        val labelPaint = Paint().apply {
            color = Color.YELLOW
            textSize = LABEL_TEXT_SIZE
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        elements.forEach { element ->
            val bounds = element.bounds
            if (bounds.width() <= 0 || bounds.height() <= 0) return@forEach
            canvas.drawRect(bounds, boxPaint)
            val baseline = (bounds.top + LABEL_TEXT_SIZE).coerceAtMost(bounds.bottom.toFloat())
            canvas.drawText(element.index.toString(), bounds.left + 6f, baseline, labelPaint)
        }
        return output
    }

    /**
     * 按最长边等比降采样。
     *
     * @param bitmap 位图
     * @param maxLongSide 最长边上限
     * @return 降采样后的位图，未超限时返回原图
     * @author Joker.X
     */
    private fun downscale(bitmap: Bitmap, maxLongSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxLongSide) return bitmap
        val scale = maxLongSide.toFloat() / longest
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(bitmap, width, height, true) }.getOrDefault(bitmap)
    }
}