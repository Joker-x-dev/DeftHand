package com.joker.defthand.feature.ai.impl.runtime.imagegen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * 参考图预处理入口。
 *
 * 把用户选择的图片校验、降采样并压缩到接口可接受的尺寸与体积后，编码为统一的输入参考图。
 *
 * @author Joker.X
 */
internal interface ImageGenReferencePreparer {

    /**
     * 预处理参考图。
     *
     * @param rawBytes 原始图片字节
     * @param rawMimeType 声明的 MIME 类型
     * @return 校验并压缩后的参考图
     * @throws ImageGenException 文件不是有效图片或解码失败时
     * @author Joker.X
     */
    fun prepare(rawBytes: ByteArray, rawMimeType: String): ImageGenInputImage
}

/**
 * 基于 Android 位图解码的参考图预处理实现。
 *
 * 参考图限制长边 2048px、体积 4MB；带透明通道的 PNG 保留 PNG 编码，其余输出 JPEG。
 * 无法被位图解码器识别的字节一律拒绝，避免把未知文件内容发送给上游服务。
 *
 * @author Joker.X
 */
internal class AndroidImageGenReferencePreparer : ImageGenReferencePreparer {

    override fun prepare(rawBytes: ByteArray, rawMimeType: String): ImageGenInputImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        val detectedMime = bounds.outMimeType?.lowercase().orEmpty()
        if (!isValidImageBounds(width, height, detectedMime)) {
            throw ImageGenException("INVALID_REFERENCE_IMAGE", "参考文件不是有效的图片格式，已拒绝上传")
        }
        val normalizedMime = ImageGenClient.normalizeMimeType(detectedMime.ifEmpty { rawMimeType }, rawBytes)
        if (width <= MAX_REF_IMAGE_DIM && height <= MAX_REF_IMAGE_DIM && rawBytes.size <= MAX_REF_IMAGE_BYTES) {
            return ImageGenInputImage(rawBytes, normalizedMime, width = width, height = height)
        }
        val sampleSize = sampleSizeFor(width, height)
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: throw ImageGenException("INVALID_REFERENCE_IMAGE", "参考图片解码失败，无法用于图生图编辑")
        val scaled = try {
            val maxSide = maxOf(decoded.width, decoded.height)
            if (maxSide > MAX_REF_IMAGE_DIM) {
                val ratio = MAX_REF_IMAGE_DIM.toFloat() / maxSide.toFloat()
                val targetWidth = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val targetHeight = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        } catch (_: Throwable) {
            decoded
        }
        return try {
            val out = ByteArrayOutputStream()
            val outWidth = scaled.width
            val outHeight = scaled.height
            val keepAlpha = normalizedMime == "image/png" && scaled.hasAlpha()
            if (keepAlpha) {
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (out.size() <= MAX_REF_IMAGE_BYTES) {
                    return ImageGenInputImage(out.toByteArray(), "image/png", width = outWidth, height = outHeight)
                }
                out.reset()
            }
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            ImageGenInputImage(out.toByteArray(), "image/jpeg", width = outWidth, height = outHeight)
        } finally {
            scaled.recycle()
        }
    }

    companion object {
        /** 参考图长边上限（像素）。 */
        const val MAX_REF_IMAGE_DIM = 2048

        /** 参考图字节上限。 */
        const val MAX_REF_IMAGE_BYTES = 4 * 1024 * 1024

        /**
         * 判断解码得到的图片边界是否有效。
         *
         * @param width 图片宽度
         * @param height 图片高度
         * @param detectedMime 解码器识别的 MIME 类型
         * @return 尺寸为正且类型为图片时为 true
         * @author Joker.X
         */
        fun isValidImageBounds(width: Int, height: Int, detectedMime: String): Boolean =
            width > 0 && height > 0 && detectedMime.startsWith("image/")

        /**
         * 计算把长边降到上限以内所需的二倍降采样倍数。
         *
         * @param width 原始宽度
         * @param height 原始高度
         * @return 降采样倍数，不超过上限时为 1
         * @author Joker.X
         */
        fun sampleSizeFor(width: Int, height: Int): Int {
            var sampleSize = 1
            while ((width / sampleSize) > MAX_REF_IMAGE_DIM || (height / sampleSize) > MAX_REF_IMAGE_DIM) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
