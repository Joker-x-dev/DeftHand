package com.joker.defthand.feature.ai.impl.runtime.imagegen

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 受管生成图片仓库契约。
 *
 * 页面、工具与试画统一通过本契约读写生成图片、导出相册与分享，测试可注入内存或临时目录实现。
 *
 * @author Joker.X
 */
internal interface GeneratedImageRepository {
    /**
     * 列出全部生成图片。
     *
     * @return 按创建时间倒序排列的记录
     * @author Joker.X
     */
    fun listRecords(): List<GeneratedImageRecord>

    /**
     * 整批原子保存生成结果。
     *
     * @param inputs 待保存结果
     * @param sessionKey 无对话标识入口使用的会话键
     * @param beforeCommit 提交前的取消检查
     * @return 新发布的记录
     * @author Joker.X
     */
    fun saveGeneratedImagesBatch(
        inputs: List<GeneratedImageBatchInput>,
        sessionKey: String? = null,
        beforeCommit: () -> Unit = {},
    ): List<GeneratedImageRecord>

    /**
     * 保存单张生成图片。
     *
     * @param bytes 图片字节
     * @param mimeType 图片 MIME 类型
     * @param prompt 提示词
     * @param model 生图模型标识
     * @param backend 生图渠道
     * @return 保存后的记录
     * @author Joker.X
     */
    fun saveGeneratedImage(
        bytes: ByteArray,
        mimeType: String,
        prompt: String,
        model: String,
        backend: String,
    ): GeneratedImageRecord

    /**
     * 按标识查找受管图片。
     *
     * @param id 受管图片标识
     * @return 命中的记录，不存在时为 null
     * @author Joker.X
     */
    fun findById(id: String): GeneratedImageRecord?

    /**
     * 删除单张生成图片。
     *
     * @param filePath 图片文件路径
     * @return 删除成功时为 true
     * @author Joker.X
     */
    fun deleteRecord(filePath: String): Boolean

    /**
     * 清空全部受管生成图片。
     *
     * @return 清理的图片数量
     * @author Joker.X
     */
    fun clearAll(): Int

    /**
     * 读取受管图片占用总字节数。
     *
     * @return 字节数
     * @author Joker.X
     */
    fun totalStorageBytes(): Long

    /**
     * 判断文件是否为受管生成图片。
     *
     * @param file 待判定文件
     * @return 受管目录内的图片文件时为 true
     * @author Joker.X
     */
    fun isManagedFile(file: File): Boolean

    /**
     * 查询无对话标识入口的最近生成图片标识。
     *
     * @param sessionKey 会话键
     * @return 最近生成图片标识，未知时为 null
     * @author Joker.X
     */
    fun latestGeneratedId(sessionKey: String?): String?

    /**
     * 保存到系统相册。
     *
     * @param source 受管图片路径
     * @return 写入后的相册 URI
     * @author Joker.X
     */
    fun saveToSystemGallery(source: String): Result<Uri>

    /**
     * 调用系统分享。
     *
     * @param source 受管图片路径
     * @return 分享结果
     * @author Joker.X
     */
    fun shareImage(source: String): Result<Unit>

    /**
     * 把生成图片转换为输入栏图片附件，用于继续改图。
     *
     * @param record 生成图片记录
     * @return 图片附件，文件缺失或内容非法时为 null
     * @author Joker.X
     */
    fun toComposerAttachment(record: GeneratedImageRecord): AiComposerAttachment.Image?
}


/**
 * 基于应用上下文的受管生成图片仓库实现。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class AndroidGeneratedImageRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : GeneratedImageRepository {

    /** 底层受管文件存储。 */
    private val store: GeneratedImageFileStore get() = GeneratedImageStore.fileStore(context)

    override fun listRecords(): List<GeneratedImageRecord> = store.listRecords()

    override fun saveGeneratedImagesBatch(
        inputs: List<GeneratedImageBatchInput>,
        sessionKey: String?,
        beforeCommit: () -> Unit,
    ): List<GeneratedImageRecord> = store.saveGeneratedImagesBatch(inputs, sessionKey, beforeCommit)

    override fun saveGeneratedImage(
        bytes: ByteArray,
        mimeType: String,
        prompt: String,
        model: String,
        backend: String,
    ): GeneratedImageRecord = store.saveGeneratedImage(bytes, mimeType, prompt, model, backend)

    override fun findById(id: String): GeneratedImageRecord? = store.findById(id)

    override fun deleteRecord(filePath: String): Boolean = store.deleteRecord(filePath)

    override fun clearAll(): Int = store.clearAll()

    override fun totalStorageBytes(): Long = store.totalStorageBytes()

    override fun isManagedFile(file: File): Boolean = store.isManagedFile(file)

    override fun latestGeneratedId(sessionKey: String?): String? = store.latestGeneratedId(sessionKey)

    override fun saveToSystemGallery(source: String): Result<Uri> = GeneratedImageStore.saveToSystemGallery(context, source)

    override fun shareImage(source: String): Result<Unit> = GeneratedImageStore.shareImage(context, source)

    override fun toComposerAttachment(record: GeneratedImageRecord): AiComposerAttachment.Image? {
        val bytes = runCatching { File(record.filePath).readBytes() }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val dataUrl = "data:" + record.mimeType + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        return AiComposerAttachment.Image(
            id = record.id,
            displayName = record.prompt.take(40).ifBlank { "AI 生成图片" },
            dataUrl = dataUrl,
            mimeType = record.mimeType,
            bytes = bytes.size,
            width = record.width.takeIf { it > 0 },
            height = record.height.takeIf { it > 0 },
        )
    }
}

/**
 * AI 生图依赖绑定。
 *
 * @author Joker.X
 */
@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
internal abstract class ImageGenModule {
    /**
     * 绑定受管生成图片仓库实现。
     *
     * @param impl 基于应用上下文的实现
     * @return 仓库契约
     * @author Joker.X
     */
    @javax.inject.Singleton
    @dagger.Binds
    abstract fun bindGeneratedImageRepository(impl: AndroidGeneratedImageRepository): GeneratedImageRepository

    /**
     * 绑定生图工具的会话历史入口。
     *
     * @param impl 基于对话消息仓库的实现
     * @return 会话历史入口契约
     * @author Joker.X
     */
    @dagger.Binds
    abstract fun bindImageGenConversationHistory(impl: RepositoryImageGenConversationHistory): ImageGenConversationHistory
}