package com.joker.defthand.feature.ai.impl.runtime.imagegen

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 一张已落盘生成图片的元数据。
 *
 * @param id 受管图片标识
 * @param filePath 图片文件绝对路径
 * @param mimeType 图片 MIME 类型
 * @param width 图片宽度
 * @param height 图片高度
 * @param bytes 图片字节数
 * @param prompt 生成提示词
 * @param model 生图模型标识
 * @param backend 生图渠道
 * @param createdAt 创建时间戳
 * @author Joker.X
 */
@Serializable
internal data class GeneratedImageRecord(
    val id: String,
    val filePath: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val bytes: Long = 0L,
    val prompt: String = "",
    val model: String = "",
    val backend: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * 待保存的生成结果。
 *
 * @param bytes 图片字节
 * @param mimeType 图片 MIME 类型
 * @param prompt 提示词
 * @param model 生图模型标识
 * @param backend 生图渠道
 * @author Joker.X
 */
internal data class GeneratedImageBatchInput(
    val bytes: ByteArray,
    val mimeType: String,
    val prompt: String,
    val model: String,
    val backend: String,
)

/**
 * 生成图片文件存储与索引。
 *
 * 多张结果先写入临时文件，再在锁内整批发布并原子提交索引；任一步骤失败或取消时回滚已发布的文件，
 * 避免出现半截入库或悬空记录。索引保留最近的 [MAX_INDEX_RECORDS] 条，孤立图片文件按修改时间补充进列表。
 *
 * @param rootDir 受管图片目录
 * @param boundsReader 读取图片宽高的解码入口，默认使用平台位图解码器
 * @author Joker.X
 */
internal class GeneratedImageFileStore(
    private val rootDir: File,
    private val boundsReader: (ByteArray) -> Pair<Int, Int> = { bytes ->
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }
        bounds.outWidth.coerceAtLeast(0) to bounds.outHeight.coerceAtLeast(0)
    },
) {

    /** 索引读写锁。 */
    private val indexLock = Any()

    /** 无会话标识入口的最近生成图映射。 */
    private val latestBySession = ConcurrentHashMap<String, String>()

    /** 索引编解码器。 */
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * 构造存储并创建根目录。
     *
     * @author Joker.X
     */
    init {
        runCatching { rootDir.mkdirs() }
    }

    /** 对外暴露的存储根目录。 */
    val directory: File get() = rootDir

    /**
     * 判断文件是否为受管生成图片。
     *
     * @param file 待判定文件
     * @return 位于受管目录内且非索引与临时文件时为 true
     * @author Joker.X
     */
    fun isManagedFile(file: File): Boolean = runCatching {
        val root = rootDir.canonicalFile
        val target = file.canonicalFile
        target.isFile &&
            target.path.startsWith(root.path + File.separator) &&
            target.name != INDEX_FILE &&
            !target.name.endsWith(".tmp") &&
            !target.name.endsWith(".bak") &&
            !target.name.endsWith(".new")
    }.getOrDefault(false)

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
    ): GeneratedImageRecord = saveGeneratedImagesBatch(
        inputs = listOf(GeneratedImageBatchInput(bytes, mimeType, prompt, model, backend)),
    ).single()

    /**
     * 整批原子提交生成图片。
     *
     * @param inputs 待保存结果
     * @param sessionKey 无会话标识入口使用的会话键
     * @param beforeCommit 提交前的取消检查
     * @return 新发布的图片记录
     * @author Joker.X
     */
    fun saveGeneratedImagesBatch(
        inputs: List<GeneratedImageBatchInput>,
        sessionKey: String? = null,
        beforeCommit: () -> Unit = {},
    ): List<GeneratedImageRecord> {
        if (inputs.isEmpty()) return emptyList()
        val dir = rootDir.apply { mkdirs() }
        val staged = mutableListOf<Triple<File, File, GeneratedImageRecord>>()
        val committedFiles = mutableListOf<File>()
        try {
            inputs.forEach { input ->
                beforeCommit()
                val normalizedMime = ImageGenClient.normalizeMimeType(input.mimeType, input.bytes)
                val ext = extensionForMime(normalizedMime)
                val id = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
                val tempFile = File(dir, ".$id.tmp")
                val targetFile = File(dir, "$id.$ext")
                tempFile.writeBytes(input.bytes)
                val (width, height) = boundsReader(input.bytes)
                val record = GeneratedImageRecord(
                    id = id,
                    filePath = targetFile.absolutePath,
                    mimeType = normalizedMime,
                    width = width.coerceAtLeast(0),
                    height = height.coerceAtLeast(0),
                    bytes = input.bytes.size.toLong(),
                    prompt = input.prompt.trim().take(1200),
                    model = input.model.trim(),
                    backend = input.backend.trim(),
                    createdAt = System.currentTimeMillis(),
                )
                staged += Triple(tempFile, targetFile, record)
            }
            synchronized(indexLock) {
                beforeCommit()
                if (!dir.exists()) dir.mkdirs()
                staged.forEach { (tempFile, targetFile, _) ->
                    if (!tempFile.renameTo(targetFile)) {
                        throw IOException("无法原子发布生成图片：${targetFile.name}")
                    }
                    committedFiles += targetFile
                }
                val newRecords = staged.map { it.third }
                val newIds = newRecords.mapTo(HashSet()) { it.id }
                val updated = (newRecords.asReversed() + readIndexLocked(dir).filterNot { it.id in newIds })
                    .take(MAX_INDEX_RECORDS)
                writeIndexAtomicLocked(dir, updated)
                if (!sessionKey.isNullOrBlank()) latestBySession[sessionKey] = newRecords.last().id
                return newRecords
            }
        } catch (throwable: Throwable) {
            staged.forEach { (tempFile, _, _) -> runCatching { if (tempFile.exists()) tempFile.delete() } }
            committedFiles.forEach { file -> runCatching { if (file.exists()) file.delete() } }
            if (throwable is RuntimeException) throw throwable
            throw IOException("保存生成图片到本地失败", throwable)
        }
    }

    /**
     * 查询无会话标识入口的最近生成图标识。
     *
     * @param sessionKey 会话键
     * @return 最近生成图标识，未知时为 null
     * @author Joker.X
     */
    fun latestGeneratedId(sessionKey: String?): String? {
        if (sessionKey.isNullOrBlank()) return null
        return latestBySession[sessionKey]
    }

    /**
     * 列出全部有效记录与孤立图片，按创建时间倒序排列。
     *
     * @return 生成图片记录列表
     * @author Joker.X
     */
    fun listRecords(): List<GeneratedImageRecord> {
        val dir = rootDir
        return synchronized(indexLock) {
            val indexed = readIndexLocked(dir).filter { File(it.filePath).isFile }
            val knownPaths = indexed.mapTo(HashSet()) { it.filePath }
            val orphanFiles = dir.listFiles()
                ?.filter { it.isFile && !isIndexSideFile(it.name) && it.absolutePath !in knownPaths }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
                .map { file ->
                    val bytes = runCatching { file.readBytes() }.getOrNull()
                    val (width, height) = bytes?.let(boundsReader) ?: (0 to 0)
                    GeneratedImageRecord(
                        id = file.nameWithoutExtension,
                        filePath = file.absolutePath,
                        mimeType = mimeForExtension(file.extension),
                        width = width,
                        height = height,
                        bytes = file.length(),
                        createdAt = file.lastModified(),
                    )
                }
            (indexed + orphanFiles).sortedByDescending { it.createdAt }
        }
    }

    /**
     * 按标识查找受管生成图片。
     *
     * @param id 受管图片标识
     * @return 命中的记录，不存在或不在受管目录时为 null
     * @author Joker.X
     */
    fun findById(id: String): GeneratedImageRecord? {
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return null
        val record = listRecords().firstOrNull { it.id == trimmed } ?: return null
        return record.takeIf { isManagedFile(File(it.filePath)) }
    }

    /**
     * 删除单张生成图片及其索引记录。
     *
     * @param filePath 图片文件路径
     * @return 删除并写回索引成功时为 true
     * @author Joker.X
     */
    fun deleteRecord(filePath: String): Boolean {
        val dir = rootDir
        return synchronized(indexLock) {
            val file = File(filePath)
            if (!isManagedFile(file) && file.exists()) return@synchronized false
            val deleted = if (file.exists()) file.delete() else true
            if (!deleted) return@synchronized false
            val removedIds = readIndexLocked(dir).filter { it.filePath == filePath }.mapTo(HashSet()) { it.id }
            val remaining = readIndexLocked(dir).filterNot { it.filePath == filePath }
            runCatching { writeIndexAtomicLocked(dir, remaining) }.isSuccess.also { ok ->
                if (ok) latestBySession.entries.removeIf { it.value in removedIds }
            }
        }
    }

    /**
     * 清空全部受管生成图片并修复索引。
     *
     * @return 清理的图片文件数量
     * @author Joker.X
     */
    fun clearAll(): Int {
        val dir = rootDir
        return synchronized(indexLock) {
            var removed = 0
            dir.listFiles()?.forEach { file ->
                if (file.isFile && !isIndexSideFile(file.name) && file.delete()) removed += 1
            }
            val survivors = dir.listFiles()
                ?.filter { it.isFile && !isIndexSideFile(it.name) }
                ?.mapTo(HashSet()) { it.absolutePath }
                .orEmpty()
            val remaining = readIndexLocked(dir).filter { it.filePath in survivors }
            val survivorIds = remaining.mapTo(HashSet()) { it.id }
            runCatching { writeIndexAtomicLocked(dir, remaining) }
            latestBySession.entries.removeIf { it.value !in survivorIds }
            removed
        }
    }

    /**
     * 统计受管图片占用的总字节数。
     *
     * @return 字节数
     * @author Joker.X
     */
    fun totalStorageBytes(): Long = synchronized(indexLock) {
        rootDir.listFiles()
            ?.filter { it.isFile && !isIndexSideFile(it.name) }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun isIndexSideFile(name: String): Boolean =
        name == INDEX_FILE || name.endsWith(".tmp") || name.endsWith(".bak") || name.endsWith(".new")

    private fun readIndexLocked(dir: File): List<GeneratedImageRecord> {
        val index = File(dir, INDEX_FILE)
        val backup = File(dir, "$INDEX_FILE.bak")
        val source = if (index.isFile) index else if (backup.isFile) backup else return emptyList()
        return runCatching {
            val text = source.readText(Charsets.UTF_8)
            json.decodeFromString(ListSerializer, text)
        }.getOrDefault(emptyList())
    }

    private fun writeIndexAtomicLocked(dir: File, records: List<GeneratedImageRecord>) {
        if (!dir.exists()) dir.mkdirs()
        val temp = File(dir, "$INDEX_FILE.tmp")
        temp.writeText(json.encodeToString(ListSerializer, records), Charsets.UTF_8)
        val index = File(dir, INDEX_FILE)
        if (index.exists()) runCatching { index.copyTo(File(dir, "$INDEX_FILE.bak"), overwrite = true) }
        if (!temp.renameTo(index)) {
            // 目标文件已存在时先删除再重命名，保证索引文件内容完整。
            if (index.exists() && !index.delete()) throw IOException("无法更新生成图片索引")
            if (!temp.renameTo(index)) throw IOException("无法更新生成图片索引")
        }
    }

    companion object {
        /** 受管图片目录名。 */
        const val DIR_NAME = "generated_images/ai"

        /** 索引文件名。 */
        const val INDEX_FILE = "index.json"

        /** 索引保留的最大记录数。 */
        const val MAX_INDEX_RECORDS = 500

        private val ListSerializer = kotlinx.serialization.builtins.ListSerializer(GeneratedImageRecord.serializer())

        /** 扩展名到 MIME 的映射。 */
        fun extensionForMime(mimeType: String): String = when (mimeType.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }

        /** 扩展名到 MIME 的映射。 */
        fun mimeForExtension(ext: String): String = when (ext.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "image/png"
        }
    }
}

/**
 * 生成图片的相册导出、系统分享与上下文定位入口。
 *
 * @author Joker.X
 */
internal object GeneratedImageStore {
    private const val SHARED_CACHE_DIR = "shared_images"
    private val stores = ConcurrentHashMap<String, GeneratedImageFileStore>()

    /**
     * 获取指定上下文的受管图片存储。
     *
     * @param context 应用上下文
     * @return 受管图片存储
     * @author Joker.X
     */
    fun fileStore(context: Context): GeneratedImageFileStore {
        val root = context.applicationContext.filesDir.absolutePath
        return stores.getOrPut(root) {
            GeneratedImageFileStore(File(context.applicationContext.filesDir, GeneratedImageFileStore.DIR_NAME))
        }
    }

    /**
     * 把图片保存到系统相册的专属目录。
     *
     * @param context 上下文
     * @param source 受管图片路径
     * @return 写入后的相册 URI
     * @author Joker.X
     */
    fun saveToSystemGallery(context: Context, source: String): Result<Uri> = runCatching {
        val (bytes, mimeType) = decodeSourceBytes(source) ?: error("无法读取图片数据")
        val ext = GeneratedImageFileStore.extensionForMime(mimeType)
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "DeftHand_${timestamp}_${UUID.randomUUID().toString().take(4)}.$ext"
        val resolver = context.applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DeftHand")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入系统相册")
        try {
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: error("无法打开相册输出流")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            val updatedRows = resolver.update(uri, values, null, null)
            if (updatedRows <= 0) error("相册发布状态更新失败")
            uri
        } catch (throwable: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw throwable
        }
    }

    /**
     * 通过系统分享面板分享受管图片。
     *
     * @param context 上下文
     * @param source 受管图片路径
     * @return 分享结果
     * @author Joker.X
     */
    fun shareImage(context: Context, source: String): Result<Unit> = runCatching {
        val appContext = context.applicationContext
        val authority = "${appContext.packageName}.fileprovider"
        val (shareFile, mimeType) = prepareShareableFile(appContext, source) ?: error("无法准备待分享图片")
        val contentUri = FileProvider.getUriForFile(appContext, authority, shareFile)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "分享图片").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun prepareShareableFile(context: Context, source: String): Pair<File, String>? {
        val rawPath = source.removePrefix("file://")
        if (!source.startsWith("data:", ignoreCase = true)) {
            val file = File(rawPath)
            if (fileStore(context).isManagedFile(file)) {
                return file.canonicalFile to GeneratedImageFileStore.mimeForExtension(file.extension)
            }
        }
        val (bytes, mimeType) = decodeSourceBytes(source) ?: return null
        val cacheDir = File(context.cacheDir, SHARED_CACHE_DIR).apply { mkdirs() }
        cacheDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { runCatching { it.delete() } }
        val ext = GeneratedImageFileStore.extensionForMime(mimeType)
        val tempFile = File(cacheDir, "share_${System.currentTimeMillis()}.$ext")
        tempFile.writeBytes(bytes)
        return tempFile to mimeType
    }

    /**
     * 读取图片源字节与其 MIME 类型。
     *
     * @param source 本地路径、文件 URI 或 data URL
     * @return 字节与 MIME 类型，读取失败时为 null
     * @author Joker.X
     */
    fun decodeSourceBytes(source: String): Pair<ByteArray, String>? {
        val trimmed = source.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            val mime = trimmed.substringAfter("data:").substringBefore(';').trim()
                .takeIf { it.startsWith("image/") } ?: "image/png"
            val base64 = trimmed.substringAfter("base64,", "")
            if (base64.isBlank()) return null
            // data URL 可能包含换行，使用 MIME 解码器兼容空白字符与标准字母表。
            val bytes = runCatching { java.util.Base64.getMimeDecoder().decode(base64) }.getOrNull() ?: return null
            return bytes to ImageGenClient.normalizeMimeType(mime, bytes)
        }
        val file = File(trimmed.removePrefix("file://"))
        if (!file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return bytes to ImageGenClient.normalizeMimeType(GeneratedImageFileStore.mimeForExtension(file.extension), bytes)
    }
}