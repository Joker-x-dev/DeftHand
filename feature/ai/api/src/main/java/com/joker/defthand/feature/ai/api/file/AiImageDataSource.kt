package com.joker.defthand.feature.ai.api.file

import android.graphics.Bitmap
import java.io.File

/**
 * AI 会话截图文件数据源契约。
 *
 * 只负责截图的落盘、读取与清理，其他模块统一通过仓库取用。
 *
 * @author Joker.X
 */
interface AiImageDataSource {

    /**
     * 保存一张截图。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param bitmap 截图
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    suspend fun save(conversationId: String, messageId: String, bitmap: Bitmap): String?

    /**
     * 保存一张已编码的 JPEG 截图。
     *
     * 执行期拿到的是编码后的画面，直接落盘可避免再次解码与重编码。
     *
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param jpeg 已编码的 JPEG 字节
     * @return 相对路径，失败时为 null
     * @author Joker.X
     */
    suspend fun saveJpeg(conversationId: String, messageId: String, jpeg: ByteArray): String?

    /**
     * 按相对路径读取截图。
     *
     * @param path 相对路径
     * @return 文件，不存在时为 null
     * @author Joker.X
     */
    fun resolve(path: String?): File?

    /**
     * 删除会话的全部截图。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    suspend fun deleteConversation(conversationId: String)

    /**
     * 删除单条消息的截图。
     *
     * @param path 相对路径
     * @author Joker.X
     */
    suspend fun delete(path: String?)

    /**
     * 生成会话标识。
     *
     * @return UUID 字符串
     * @author Joker.X
     */
    fun newId(): String
}
