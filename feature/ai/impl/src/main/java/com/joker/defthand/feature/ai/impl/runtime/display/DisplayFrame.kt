package com.joker.defthand.feature.ai.impl.runtime.display

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.Surface

/**
 * 把整帧缓冲转成应用逻辑坐标下的画面。
 *
 * 系统把逻辑画面顺时针旋转到固定的物理缓冲，这里反向转回来，让预览、截图和坐标换算共用同一套逻辑坐标。
 * 直接画到目标尺寸，不为每张预览另建一张全尺寸中间图；源矩形不含 ImageReader 的行填充。
 *
 * @param buffer 带行填充的整帧位图
 * @param geometry 画面几何
 * @param maxWidth 目标最大宽度
 * @param paint 画笔
 * @return 转正后的画面位图
 * @author Joker.X
 */
internal fun uprightDisplayFrame(
    buffer: Bitmap,
    geometry: DisplayFrameGeometry,
    maxWidth: Int = geometry.width,
    paint: Paint = Paint(Paint.FILTER_BITMAP_FLAG),
): Bitmap {
    val (width, height) = geometry.previewSize(maxWidth)
    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(result).apply {
        scale(width.toFloat() / geometry.width, height.toFloat() / geometry.height)
        when (geometry.rotation) {
            Surface.ROTATION_90 -> {
                translate(0f, geometry.bufferWidth.toFloat())
                rotate(-90f)
            }

            Surface.ROTATION_180 -> {
                translate(geometry.bufferWidth.toFloat(), geometry.bufferHeight.toFloat())
                rotate(180f)
            }

            Surface.ROTATION_270 -> {
                translate(geometry.bufferHeight.toFloat(), 0f)
                rotate(90f)
            }
        }
        val content = Rect(0, 0, geometry.bufferWidth, geometry.bufferHeight)
        drawBitmap(buffer, content, content, paint)
    }
    return result
}
