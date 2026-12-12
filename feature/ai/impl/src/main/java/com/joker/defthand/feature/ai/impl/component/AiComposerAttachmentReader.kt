package com.joker.defthand.feature.ai.impl.component

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment

/**
 * 输入栏附件读取器。
 *
 * 把系统文件选择结果转换为附件模型：图片编码为 data URL 供多模态请求使用，
 * 文件与文件夹保留 URI 供模型按引用读取。
 *
 * @author Joker.X
 */
internal object AiComposerAttachmentReader {

    /**
     * 读取图片附件。
     *
     * @param context 上下文
     * @param uri 图片 URI
     * @return 图片附件，读取失败时为 null
     * @author Joker.X
     */
    fun readImage(context: Context, uri: Uri): AiComposerAttachment.Image? = runCatching {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: DEFAULT_MIME_TYPE
        val bytes = resolver.openInputStream(uri)?.use { stream -> stream.readBytes() } ?: return null
        if (bytes.isEmpty()) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val dataUrl = "data:" + mimeType + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        AiComposerAttachment.Image(
            id = uri.toString(),
            displayName = displayName(context, uri, DEFAULT_IMAGE_NAME),
            dataUrl = dataUrl,
            mimeType = mimeType,
            bytes = bytes.size,
            width = options.outWidth.takeIf { it > 0 },
            height = options.outHeight.takeIf { it > 0 },
        )
    }.getOrNull()

    /**
     * 读取文件附件。
     *
     * @param context 上下文
     * @param uri 文件 URI
     * @return 文件附件
     * @author Joker.X
     */
    fun readFile(context: Context, uri: Uri): AiComposerAttachment.File =
        AiComposerAttachment.File(
            id = uri.toString(),
            displayName = displayName(context, uri, DEFAULT_FILE_NAME),
            reference = uri.toString(),
        )

    /**
     * 读取文件夹附件。
     *
     * @param context 上下文
     * @param uri 文件夹 URI
     * @return 文件夹附件
     * @author Joker.X
     */
    fun readFolder(context: Context, uri: Uri): AiComposerAttachment.Folder =
        AiComposerAttachment.Folder(
            id = uri.toString(),
            displayName = displayName(context, uri, DEFAULT_FOLDER_NAME),
            reference = uri.toString(),
        )

    /**
     * 构造手动路径附件。
     *
     * @param path 绝对路径
     * @return 路径附件
     * @author Joker.X
     */
    fun readPath(path: String): AiComposerAttachment.Path {
        val name = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
        return AiComposerAttachment.Path(
            id = path,
            displayName = name,
            path = path,
        )
    }

    /**
     * 查询附件展示名。
     *
     * @param context 上下文
     * @param uri 附件 URI
     * @param fallback 兜底展示名
     * @return 展示名
     * @author Joker.X
     */
    private fun displayName(context: Context, uri: Uri, fallback: String): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
            ?: uri.lastPathSegment
            ?: fallback
    }.getOrNull().orEmpty().ifBlank { fallback }

    /** 未声明 MIME 时的图片类型。 */
    private const val DEFAULT_MIME_TYPE = "image/*"

    /** 图片附件兜底展示名。 */
    private const val DEFAULT_IMAGE_NAME = "image"

    /** 文件附件兜底展示名。 */
    private const val DEFAULT_FILE_NAME = "file"

    /** 文件夹附件兜底展示名。 */
    private const val DEFAULT_FOLDER_NAME = "folder"
}
