package com.joker.defthand.feature.ai.impl.runtime.browser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * 浏览器视口截图。
 *
 * 在主线程把当前 WebView 绘制到软件位图，按最长边上限等比缩放后编码为 JPEG 数据地址；
 * 位图在编码完成后回收，截图失败返回结构化失败而不是空图片。
 *
 * @param maxLongSide 图片最长边上限
 * @return 编码后的图片附件
 * @throws BrowserFailure 当前没有页面、绘制失败或编码失败时
 * @author Joker.X
 */
internal fun BrowserPage.captureImage(maxLongSide: Int = MAX_CAPTURE_LONG_SIDE): ModelImage {
    val view = currentWebView
        ?: throw BrowserFailure("BROWSER_NO_PAGE", "当前没有可见网页，请先执行 navigate")
    val bitmap = callOnMain {
        val sourceWidth = view.width.coerceAtLeast(1)
        val sourceHeight = view.height.coerceAtLeast(1)
        val scale = minOf(1f, maxLongSide.toFloat() / maxOf(sourceWidth, sourceHeight))
        val width = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
        val captured = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(captured).also { canvas ->
                canvas.drawColor(Color.WHITE)
                canvas.scale(scale, scale)
                view.draw(canvas)
            }
            captured
        } catch (failure: Throwable) {
            captured.recycle()
            throw failure
        }
    }
    val width = bitmap.width
    val height = bitmap.height
    val bytes = try {
        ByteArrayOutputStream().use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, CAPTURE_QUALITY, stream)) {
                throw BrowserFailure("BROWSER_SCRIPT_FAILED", "网页截图编码失败")
            }
            stream.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
    if (bytes.isEmpty()) throw BrowserFailure("BROWSER_SCRIPT_FAILED", "网页截图为空")
    return ModelImage(
        reference = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP),
        mimeType = "image/jpeg",
        bytes = bytes.size,
        width = width,
        height = height,
        source = IMAGE_SOURCE,
    )
}

/** 截图最长边上限。 */
internal const val MAX_CAPTURE_LONG_SIDE = 1_080

/** 截图 JPEG 质量。 */
private const val CAPTURE_QUALITY = 80

/** 图片来源标记。 */
private const val IMAGE_SOURCE = "browser_use"
