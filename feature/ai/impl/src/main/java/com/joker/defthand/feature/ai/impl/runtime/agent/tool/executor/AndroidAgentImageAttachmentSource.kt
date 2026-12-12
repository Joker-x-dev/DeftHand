package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android 图片附件实现。
 *
 * 支持文件系统路径与 content URI：content URI 的访问由系统授权约束，文件路径由调用方先经文件沙箱校验。
 * 原图读取受 12 MiB 上限约束，解码后按最长边 1080 等比降采样并转码为 JPEG，透明像素铺白底，
 * 最终附件不超过 2 MiB，避免整份原图进入模型请求体。
 *
 * @param context 应用上下文，用于访问 content URI
 * @author Joker.X
 */
internal class AndroidAgentImageAttachmentSource(
    @param:ApplicationContext private val context: Context,
) : AgentImageAttachmentSource {

    /**
     * 读取并编码一张图片。
     *
     * @param reference 文件系统绝对路径或已授权的 content URI
     * @return 读取结果
     * @author Joker.X
     */
    override suspend fun read(reference: String): AgentImageAttachment = withContext(Dispatchers.IO) {
        val bytes = when (val staged = stage(reference)) {
            is AgentImageStage.Bytes -> staged.bytes
            AgentImageStage.TooLarge -> return@withContext AgentImageAttachment.TooLarge
            AgentImageStage.Unavailable -> return@withContext AgentImageAttachment.Unavailable
            AgentImageStage.AccessDenied -> return@withContext AgentImageAttachment.AccessDenied
        }
        encode(bytes)
    }

    /**
     * 暂存图片原始字节。
     *
     * @param reference 图片来源引用
     * @return 暂存结果
     * @author Joker.X
     */
    private fun stage(reference: String): AgentImageStage = when {
        reference.startsWith(CONTENT_SCHEME_PREFIX) -> stageContentUri(reference)
        else -> stageFile(reference.removePrefix(FILE_SCHEME_PREFIX))
    }

    /**
     * 暂存 content URI 来源。
     *
     * @param reference content URI
     * @return 暂存结果
     * @author Joker.X
     */
    private fun stageContentUri(reference: String): AgentImageStage {
        val stream = try {
            context.contentResolver.openInputStream(Uri.parse(reference))
        } catch (_: SecurityException) {
            return AgentImageStage.AccessDenied
        } catch (_: FileNotFoundException) {
            return AgentImageStage.Unavailable
        } catch (_: IOException) {
            return AgentImageStage.Unavailable
        } ?: return AgentImageStage.Unavailable
        return readBounded(stream)
    }

    /**
     * 暂存文件系统来源。
     *
     * @param path 文件路径
     * @return 暂存结果
     * @author Joker.X
     */
    private fun stageFile(path: String): AgentImageStage {
        val file = File(path)
        if (!file.isFile) return AgentImageStage.Unavailable
        if (file.length() > MAX_SOURCE_BYTES) return AgentImageStage.TooLarge
        val stream = try {
            file.inputStream()
        } catch (_: SecurityException) {
            return AgentImageStage.AccessDenied
        } catch (_: IOException) {
            return AgentImageStage.Unavailable
        }
        return readBounded(stream)
    }

    /**
     * 有界读取输入流。
     *
     * @param stream 输入流
     * @return 暂存结果
     * @author Joker.X
     */
    private fun readBounded(stream: InputStream): AgentImageStage = try {
        stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(READ_BUFFER_BYTES)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_SOURCE_BYTES) return AgentImageStage.TooLarge
                output.write(buffer, 0, read)
            }
            if (output.size() == 0) AgentImageStage.Unavailable else AgentImageStage.Bytes(output.toByteArray())
        }
    } catch (_: SecurityException) {
        AgentImageStage.AccessDenied
    } catch (_: IOException) {
        AgentImageStage.Unavailable
    }

    /**
     * 解码、降采样并编码为 JPEG。
     *
     * @param bytes 原始图片字节
     * @return 编码结果
     * @author Joker.X
     */
    private fun encode(bytes: ByteArray): AgentImageAttachment {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) return AgentImageAttachment.Unsupported
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sampleSize(sourceWidth, sourceHeight)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: return AgentImageAttachment.Unsupported
        val scaled = scale(decoded)
        val flattened = if (scaled.hasAlpha()) flatten(scaled) else scaled
        val width = flattened.width
        val height = flattened.height
        val output = ByteArrayOutputStream()
        val compressed = try {
            flattened.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        } finally {
            if (flattened !== scaled) flattened.recycle()
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }
        if (!compressed) return AgentImageAttachment.Unsupported
        val jpeg = output.toByteArray()
        if (jpeg.isEmpty()) return AgentImageAttachment.Unsupported
        if (jpeg.size > MAX_ATTACHMENT_BYTES) return AgentImageAttachment.TooLarge
        val image = ModelImage(
            reference = "data:" + MIME_TYPE + ";base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP),
            mimeType = MIME_TYPE,
            bytes = jpeg.size,
            width = width,
            height = height,
            source = IMAGE_SOURCE,
        )
        return AgentImageAttachment.Attached(image)
    }

    /**
     * 计算解码降采样倍数。
     *
     * @param width 原图宽度
     * @param height 原图高度
     * @return 二的幂降采样倍数
     * @author Joker.X
     */
    private fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample > MAX_LONG_SIDE * 2) sample *= 2
        return sample
    }

    /**
     * 按最长边等比缩放。
     *
     * @param bitmap 解码后的位图
     * @return 缩放后的位图，未超限时返回原图
     * @author Joker.X
     */
    private fun scale(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_LONG_SIDE) return bitmap
        val ratio = MAX_LONG_SIDE.toFloat() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    /**
     * 透明像素铺白底。
     *
     * @param bitmap 含透明通道的位图
     * @return 不透明位图
     * @author Joker.X
     */
    private fun flatten(bitmap: Bitmap): Bitmap {
        val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return flattened
    }

    /** 图片来源暂存结果。 */
    private sealed interface AgentImageStage {

        /**
         * 原始字节。
         *
         * @param bytes 图片字节
         * @author Joker.X
         */
        data class Bytes(val bytes: ByteArray) : AgentImageStage

        /** 体积超限。 */
        object TooLarge : AgentImageStage

        /** 不可读。 */
        object Unavailable : AgentImageStage

        /** 未授权。 */
        object AccessDenied : AgentImageStage
    }

    private companion object {

        /** content URI 前缀。 */
        const val CONTENT_SCHEME_PREFIX = "content://"

        /** file URI 前缀。 */
        const val FILE_SCHEME_PREFIX = "file://"

        /** 附件编码格式。 */
        const val MIME_TYPE = "image/jpeg"

        /** 图片来源标记。 */
        const val IMAGE_SOURCE = "read_image"

        /** 原图体积上限。 */
        const val MAX_SOURCE_BYTES = 12 * 1024 * 1024

        /** 附件体积上限。 */
        const val MAX_ATTACHMENT_BYTES = 2 * 1024 * 1024

        /** 编码后最长边上限，与观察截图一致。 */
        const val MAX_LONG_SIDE = AgentScreenshotGeometry.MAX_LONG_SIDE

        /** JPEG 质量。 */
        const val JPEG_QUALITY = 90

        /** 读取缓冲区大小。 */
        const val READ_BUFFER_BYTES = 16 * 1024
    }
}
