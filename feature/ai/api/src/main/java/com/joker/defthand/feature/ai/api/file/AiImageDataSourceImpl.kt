/**
 * AI 会话截图存储。
 *
 * 截图只落文件、数据库里存相对路径：单会话超过上限时删最早的文件，
 * 会话删除时整目录递归删除。路径相对应用私有目录，换机或重装后自然失效。
 *
 * @author Joker.X
 */
package com.joker.defthand.feature.ai.api.file

import android.content.Context
import android.graphics.Bitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 会话截图仓库。
 *
 * @param context 应用上下文，用于定位私有目录
 * @author Joker.X
 */
@Singleton
class AiImageDataSourceImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AiImageDataSource {

    /**
     * 保存一张截图。
     *
     * 文件名为消息标识，同一消息重复保存会覆盖；写入失败返回 null，调用方按无图处理。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param bitmap 截图
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    override suspend fun save(conversationId: String, messageId: String, bitmap: Bitmap): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = conversationDir(conversationId).apply { mkdirs() }
                val target = File(dir, messageId + ".png")
                // 无障碍截图返回硬件位图，无法直接压缩；复制为 ARGB_8888 后再编码。
                val encodable = if (bitmap.config == Bitmap.Config.HARDWARE) {
                    bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@runCatching null
                } else {
                    bitmap
                }
                target.outputStream().use { out ->
                    encodable.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (encodable !== bitmap) encodable.recycle()
                trim(conversationId)
                ROOT + "/" + conversationId + "/" + target.name
            }.onFailure {
                // 截图写入失败不能让步骤丢失，但必须留线索：硬件位图与磁盘都可能失败。
            }.getOrNull()
        }

    /**
     * 保存一张已编码的 JPEG 截图。
     *
     * 文件名仍按消息标识，同一工具重复截图会覆盖；写入失败返回 null，调用方按无图处理。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param jpeg 已编码的 JPEG 字节
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    override suspend fun saveJpeg(conversationId: String, messageId: String, jpeg: ByteArray): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (jpeg.isEmpty()) return@runCatching null
                val dir = conversationDir(conversationId).apply { mkdirs() }
                val target = File(dir, messageId + ".jpg")
                target.outputStream().use { out -> out.write(jpeg) }
                trim(conversationId)
                ROOT + "/" + conversationId + "/" + target.name
            }.onFailure {
                // 截图落盘失败不能影响工具结果，由调用方按无图展示。
            }.getOrNull()
        }

    /**
     * 按相对路径读取截图。
     *
     * @param path 相对路径
     * @return 文件，不存在时为 null
     * @author Joker.X
     */
    override fun resolve(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(context.filesDir, path)
        return file.takeIf { it.isFile }
    }

    /**
     * 删除会话的全部截图。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    override suspend fun deleteConversation(conversationId: String) {
        withContext(Dispatchers.IO) {
            runCatching { conversationDir(conversationId).deleteRecursively() }
        }
    }

    /**
     * 删除单条消息的截图。
     *
     * @param path 相对路径
     * @author Joker.X
     */
    override suspend fun delete(path: String?) {
        withContext(Dispatchers.IO) {
            if (path.isNullOrBlank()) return@withContext
            runCatching { File(context.filesDir, path).delete() }
        }
    }

    /**
     * 清理超出上限的旧截图，保留最新的若干张。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    private fun trim(conversationId: String) {
        val files = conversationDir(conversationId).listFiles()?.sortedBy { it.lastModified() } ?: return
        if (files.size <= MAX_IMAGES) return
        files.take(files.size - MAX_IMAGES).forEach { runCatching { it.delete() } }
    }

    /**
     * 会话截图目录。
     *
     * @param conversationId 会话标识
     * @return 目录
     * @author Joker.X
     */
    private fun conversationDir(conversationId: String): File =
        File(File(context.filesDir, ROOT), conversationId)

    /**
     * 生成会话标识。
     *
     * @return UUID 字符串
     * @author Joker.X
     */
    override fun newId(): String = UUID.randomUUID().toString()

    private companion object {
        /** 私有目录下的根目录名。 */
        const val ROOT = "ai"

        /** 单会话保留的截图上限，超出删除最早的。 */
        const val MAX_IMAGES = 50
    }
}
