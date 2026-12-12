package com.joker.defthand.feature.ai.api.repository

import android.graphics.Bitmap
import com.joker.defthand.feature.ai.api.file.AiImageDataSource
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 会话截图仓库。
 *
 * 截图的落盘与读取统一经本仓库提供，其他模块不直接依赖文件数据源。
 *
 * @param aiImageDataSource 截图文件数据源
 * @author Joker.X
 */
@Singleton
class AiImageRepository @Inject constructor(
    private val aiImageDataSource: AiImageDataSource,
) {

    /**
     * 保存一张截图。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param bitmap 截图
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    suspend fun save(conversationId: String, messageId: String, bitmap: Bitmap): String? =
        aiImageDataSource.save(conversationId, messageId, bitmap)

    /**
     * 保存一张已编码的 JPEG 截图。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param jpeg 已编码的 JPEG 字节
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    suspend fun saveJpeg(conversationId: String, messageId: String, jpeg: ByteArray): String? =
        aiImageDataSource.saveJpeg(conversationId, messageId, jpeg)

    /**
     * 按相对路径读取截图。
     *
     * @param path 相对路径
     * @return 文件，不存在时为 null
     * @author Joker.X
     */
    fun resolve(path: String?): File? = aiImageDataSource.resolve(path)

    /**
     * 删除会话的全部截图。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    suspend fun deleteConversation(conversationId: String) =
        aiImageDataSource.deleteConversation(conversationId)

    /**
     * 删除单条消息的截图。
     *
     * @param path 相对路径
     * @author Joker.X
     */
    suspend fun delete(path: String?) = aiImageDataSource.delete(path)

    /**
     * 生成会话标识。
     *
     * @return UUID 字符串
     * @author Joker.X
     */
    fun newId(): String = aiImageDataSource.newId()
}
