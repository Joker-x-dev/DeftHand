package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * 像素差分工具。
 *
 * 把两张截图缩放到固定小尺寸灰度后逐像素比较，得到变化像素比例，
 * 用于判断动作是否真的改变了界面。不依赖 OpenCV，纯端侧位图运算。
 *
 * @author Joker.X
 */
object PixelDiff {

    /** 比较用的缩略图边长。 */
    private const val SAMPLE_SIZE = 64

    /** 视为变化的灰度差阈值。 */
    private const val DEFAULT_THRESHOLD = 25

    /**
     * 计算两张截图的变化像素比例。
     *
     * @param before 动作前截图
     * @param after 动作后截图
     * @param threshold 灰度差阈值
     * @return 0..1 的变化比例
     * @author Joker.X
     */
    fun changedRatio(before: Bitmap, after: Bitmap, threshold: Int = DEFAULT_THRESHOLD): Float {
        if (before.width <= 0 || before.height <= 0 || after.width <= 0 || after.height <= 0) return 1f
        val a = gray(before)
        val b = gray(after)
        if (a.size != b.size || a.isEmpty()) return 1f
        var changed = 0
        for (index in a.indices) {
            if (abs(a[index] - b[index]) > threshold) changed++
        }
        return changed.toFloat() / a.size
    }

    /**
     * 把位图缩放为固定尺寸灰度像素数组。
     *
     * @param bitmap 原始位图
     * @return 灰度像素数组
     * @author Joker.X
     */
    private fun gray(bitmap: Bitmap): IntArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, SAMPLE_SIZE, SAMPLE_SIZE, true)
        val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
        scaled.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            pixels[index] = (red * 299 + green * 587 + blue * 114) / 1000
        }
        if (scaled !== bitmap) scaled.recycle()
        return pixels
    }
}
