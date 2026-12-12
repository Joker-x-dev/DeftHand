package com.joker.defthand.feature.market.api.repository

import android.content.ContentValues
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import android.os.Environment
import android.provider.MediaStore
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 方案文件导出器。
 *
 * 把方案正文写入系统下载目录：Android 10 及以上经 MediaStore 写入，无需存储权限；
 * 更低版本直接写入公共下载目录。
 *
 * @param context 应用上下文，用于访问内容解析器与下载目录
 * @author Joker.X
 */
@Singleton
class MarketFileExporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * 导出方案正文到下载目录。
     *
     * 文件名自带扩展名，MIME 统一使用二进制类型：MediaStore 会按 MIME 追加扩展名，
     * 使用 JSON 类型会把「方案.json5」写成「方案.json5.json」。
     *
     * @param fileName 目标文件名，非法字符会被替换
     * @param content 方案正文
     * @return 写入成功时为 true
     * @author Joker.X
     */
    suspend fun export(fileName: String, content: String): Boolean =
        withContext(Dispatchers.IO) {
            val safeName = fileName.replace(ILLEGAL_FILE_CHARS, "_")
            val bytes = content.toByteArray()
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    writeByMediaStore(safeName, bytes)
                } else {
                    writeToPublicDownloads(safeName, bytes)
                }
            }.onFailure { AppLogger.d("导出方案文件失败", it) }.getOrDefault(false)
        }

    /**
     * 经 MediaStore 写入系统下载目录。
     *
     * @param fileName 目标文件名
     * @param bytes 文件内容
     * @return 写入成功时为 true
     * @author Joker.X
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeByMediaStore(fileName: String, bytes: ByteArray): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, MIME_BINARY)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            values,
        ) ?: return false
        resolver.openOutputStream(uri)?.use { output -> output.write(bytes) } ?: return false
        return true
    }

    /**
     * 直接写入公共下载目录，适用于 Android 9 及更低版本。
     *
     * @param fileName 目标文件名
     * @param bytes 文件内容
     * @return 写入成功时为 true
     * @author Joker.X
     */
    @Suppress("DEPRECATION")
    private fun writeToPublicDownloads(fileName: String, bytes: ByteArray): Boolean {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists() && !dir.mkdirs()) return false
        File(dir, fileName).writeBytes(bytes)
        return true
    }

    /** 文件名中需要替换的非法字符与写入使用的 MIME 类型。 */
    private companion object {
        val ILLEGAL_FILE_CHARS = Regex("""[\\/:*?"<>|]""")

        /** 写入 MediaStore 时使用的 MIME 类型，避免系统再追加一次扩展名。 */
        const val MIME_BINARY = "application/octet-stream"
    }
}
