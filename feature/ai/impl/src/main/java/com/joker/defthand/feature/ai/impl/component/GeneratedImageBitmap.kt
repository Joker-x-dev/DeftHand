package com.joker.defthand.feature.ai.impl.component

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.remember
import com.joker.defthand.core.ui.component.image.rememberDataUrlImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 解码本地生成图片为可绘制位图。
 *
 * 文件读取与降采样解码在 IO 线程完成，长边按 [maxDimensionPx] 采样，避免大图同时驻留内存；
 * data URL 复用统一的数据地址图片缓存。
 *
 * @param path 本地图片绝对路径或 data URL
 * @param maxDimensionPx 解码后长边上限（像素）
 * @return 可绘制位图，解码中、文件缺失或不是有效图片时为 null
 * @author Joker.X
 */
@Composable
internal fun rememberGeneratedImageBitmap(path: String, maxDimensionPx: Int = 1600): ImageBitmap? {
    if (path.startsWith("data:image/", ignoreCase = true)) return rememberDataUrlImage(path)
    if (path.startsWith(PREVIEW_SCHEME)) return remember(path) { previewBitmap(path) }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path, maxDimensionPx) {
        value = withContext(Dispatchers.IO) { decodeSampledFile(path, maxDimensionPx) }
    }
    return bitmap
}

/**
 * 判断本地图片文件是否存在。
 *
 * @param path 图片路径或 data URL
 * @return 文件存在或为 data URL 时为 true
 * @author Joker.X
 */
internal fun isGeneratedImageSourcePresent(path: String): Boolean {
    if (path.startsWith("data:", ignoreCase = true)) return true
    if (path.startsWith(PREVIEW_SCHEME)) return true
    return runCatching { File(path.removePrefix("file://")).isFile }.getOrDefault(false)
}

private fun decodeSampledFile(path: String, maxDimensionPx: Int): ImageBitmap? = runCatching {
    val file = File(path.removePrefix("file://"))
    if (path.startsWith(PREVIEW_SCHEME)) return@runCatching null
    if (!file.isFile) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return@runCatching null
    var sampleSize = 1
    while (longest / (sampleSize * 2) >= maxDimensionPx) sampleSize *= 2
    BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    )?.asImageBitmap()
}.getOrNull()

/** 预览专用图片地址前缀，仅在 Compose Preview 中使用。 */
internal const val PREVIEW_SCHEME = "preview://"

/**
 * 构造预览展示用的合成渐变位图。
 *
 * 预览渲染没有真实生成文件，按地址名称生成带渐变与主体的示意图，用于检查卡片尺寸、裁切与深浅色对比。
 *
 * @param path 预览地址
 * @return 合成位图
 * @author Joker.X
 */
private fun previewBitmap(path: String): ImageBitmap {
    val width = 320
    val height = if (path.contains("tall")) 480 else 240
    val palette = when {
        path.contains("violet") -> Triple(0xFF3B1C7A.toInt(), 0xFFB07CFF.toInt(), 0xFFFFE0A3.toInt())
        path.contains("orange") -> Triple(0xFF9A3412.toInt(), 0xFFFB923C.toInt(), 0xFFFFF3C4.toInt())
        else -> Triple(0xFF0B3B60.toInt(), 0xFF38BDF8.toInt(), 0xFFFFE08A.toInt())
    }
    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val shader = android.graphics.LinearGradient(
        0f, 0f, width.toFloat(), height.toFloat(),
        intArrayOf(palette.first, palette.second),
        null,
        android.graphics.Shader.TileMode.CLAMP,
    )
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    val sunPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = palette.third }
    canvas.drawCircle(width * 0.7f, height * 0.34f, height * 0.16f, sunPaint)
    val hillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA10243A.toInt() }
    val hill = android.graphics.Path().apply {
        moveTo(0f, height.toFloat())
        lineTo(width * 0.28f, height * 0.58f)
        lineTo(width * 0.52f, height * 0.82f)
        lineTo(width * 0.78f, height * 0.48f)
        lineTo(width.toFloat(), height * 0.76f)
        lineTo(width.toFloat(), height.toFloat())
        close()
    }
    canvas.drawPath(hill, hillPaint)
    return bitmap.asImageBitmap()
}