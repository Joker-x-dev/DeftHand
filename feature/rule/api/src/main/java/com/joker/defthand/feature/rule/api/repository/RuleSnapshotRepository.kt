package com.joker.defthand.feature.rule.api.repository

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.set
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.database.RuleSnapshotDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.state.TopActivityProvider
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.toNodeTreeText
import com.joker.defthand.core.accessibility.A11ySnapshotSourceRegistry
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotJson
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.snapshot.flatten
import com.joker.defthand.feature.rule.api.R as RuleRes


/**
 * 页面节点快照仓库
 *
 * 采集当前页面的节点树与截图并落库，向页面提供快照列表与详情。
 * 采集依赖无障碍服务，服务未连接或页面不可读时返回失败；采集前会临时隐藏悬浮窗，
 * 可选裁剪状态栏、展示保存提示并按开关导出压缩包到系统下载目录。
 *
 * @param ruleSnapshotDataSource 快照数据源
 * @param context 应用上下文，用于读写快照截图与导出文件
 * @author Joker.X
 */
@Singleton
class RuleSnapshotRepository @Inject internal constructor(
    private val ruleSnapshotDataSource: RuleSnapshotDataSource,
    @ApplicationContext private val context: Context,
) {

    /**
     * 观察全部快照。
     *
     * @return 快照 Flow，按时间倒序
     * @author Joker.X
     */
    fun observeSnapshots(): Flow<List<RuleSnapshotRow>> = combine(
        ruleSnapshotDataSource.observeSnapshots(),
        AppInfoRepository.appInfoMapFlow,
    ) { records, appInfoMap ->
        records.map { it.toRow(appInfoMap) }
    }

    /**
     * 观察指定快照。
     *
     * @param id 快照主键
     * @return 快照 Flow，已删除时为空
     * @author Joker.X
     */
    fun observeSnapshot(id: Long): Flow<RuleSnapshotRow?> = combine(
        ruleSnapshotDataSource.observeSnapshot(id),
        AppInfoRepository.appInfoMapFlow,
    ) { record, appInfoMap ->
        record?.toRow(appInfoMap)
    }

    /**
     * 采集当前页面快照。
     *
     * 节点树为空时不写入，避免留下无意义的空快照；截图失败只影响图片，不影响快照本身。
     *
     * @return 是否采集成功
     * @author Joker.X
     */
    /**
     * 取最近一次采集的快照根节点。
     *
     * AI 写选择器必须落在真实节点上，因此这里直接给出可验证的节点树；
     * 旧格式快照没有节点数据，或一张快照都没有时返回空。
     *
     * @return 最近一次快照的节点树根，取不到时为空
     * @author Joker.X
     */
    suspend fun latestSnapshot(): NodeSnapshot? = withContext(Dispatchers.IO) {
        // 取"最近一条**带节点树**的快照"：最新一行可能是旧格式（没有节点 JSON）或刚写入未就绪，
        // 直接取第一行会让 AI 明明采到了却说"没有可用于验证的快照"。
        observeSnapshots().firstOrNull().orEmpty().firstNotNullOfOrNull { row -> row.nodeSnapshot() }
    }

    suspend fun capture(): Boolean = withContext(Dispatchers.IO) {
        val snapshotSource = A11ySnapshotSourceRegistry.current
        if (snapshotSource == null) {
            AppLogger.d("快照采集失败：无障碍服务未连接")
            return@withContext false
        }
        val entries = snapshotSource.snapshotNodeTree()
        // 全保真节点快照与文本同时采集：文本供快照审查页直接展示，JSON 供离线试匹配
        val nodeJson = runCatching { snapshotSource.snapshotNodeSnapshotJson() }
            .onFailure { AppLogger.d("快照节点 JSON 采集失败，仅记录文本", it) }
            .getOrNull()
        if (entries.isEmpty()) {
            AppLogger.d("快照采集失败：当前页面没有可读取的节点")
            return@withContext false
        }
        val settings = RuleSettingsState.storeFlow.value
        val top = TopActivityProvider.current
        // 顶层应用信息缺失时回落到本应用包名，避免快照标题为空
        val appId = top.appId.ifBlank { context.packageName }
        val content = entries.toNodeTreeText()
        // 采集期间隐藏悬浮窗，避免把悬浮窗本身拍进快照
        val bitmap = WindowRuntime.withContentHidden {
            // 截图走通道无关入口：无障碍与自动化通道都能提供，失败时只跳过图片。
            runCatching { A11yRuntime.screenshot() }
                .onFailure { AppLogger.d("快照截图失败，仅记录节点树", it) }
                .getOrNull()
        }
        val processed = bitmap?.let { if (settings.hideSnapshotStatusBar) cropStatusBar(it) else it }
        val imagePath = processed?.let { saveImage(it) }
        val id = runCatching {
            val rowId = ruleSnapshotDataSource.insertSnapshot(
                RuleSnapshotEntity(
                    ctime = System.currentTimeMillis(),
                    appId = appId,
                    activityId = top.activityId,
                    nodeCount = entries.size,
                    content = content,
                    nodeJson = nodeJson,
                    imagePath = imagePath,
                ),
            )

            pruneImages()
            rowId
        }.onFailure {
            AppLogger.d("快照写入失败", it)
            return@withContext false
        }.getOrNull() ?: return@withContext false

        if (settings.snapshotToast) {
            RuleToast.show(context.getString(RuleRes.string.rule_snapshot_toast_text))
        }
        if (settings.autoExportSnapshot) {
            exportArchive(id, appId, top.activityId, entries.size, content, imagePath)
        }
        true
    }

    /**
     * 删除指定快照及其截图。
     *
     * @param id 快照主键
     * @author Joker.X
     */
    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        ruleSnapshotDataSource.deleteSnapshot(id)
        pruneImages()
    }

    /**
     * 清空全部快照。
     *
     * @author Joker.X
     */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        ruleSnapshotDataSource.clearSnapshots()
        imageDir().listFiles()?.forEach { it.delete() }
    }

    /**
     * 裁剪截图的顶部状态栏。
     *
     * @param bitmap 原始截图
     * @return 裁剪后的截图，无法处理时返回原图
     * @author Joker.X
     */
    private fun cropStatusBar(bitmap: Bitmap): Bitmap {
        val mutable = runCatching {
            if (!bitmap.isMutable || bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, true)
            } else {
                bitmap
            }
        }.getOrNull() ?: return bitmap
        val barHeight = statusBarHeight().coerceAtMost(mutable.height)
        for (y in 0 until barHeight) {
            for (x in 0 until mutable.width) {
                mutable[x, y] = 0
            }
        }
        return mutable
    }

    /**
     * 读取状态栏高度。
     *
     * @return 状态栏高度像素值，读取失败时返回 0
     * @author Joker.X
     */
    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBarHeight(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }

    /**
     * 保存截图为 PNG 文件。
     *
     * @param bitmap 截图画布
     * @return 文件绝对路径，写入失败时为空
     * @author Joker.X
     */
    private fun saveImage(bitmap: Bitmap): String? = runCatching {
        val dir = imageDir().apply { mkdirs() }
        val file = File(dir, "snap_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file.absolutePath
    }.onFailure { AppLogger.d("保存快照截图失败", it) }.getOrNull()

    /**
     * 导出快照压缩包到系统下载目录。
     *
     * 压缩包包含元数据、节点树与截图；导出失败只记录日志，不影响已保存的快照。
     *
     * @param id 快照主键
     * @param appId 应用包名
     * @param activityId 界面名
     * @param nodeCount 节点数量
     * @param content 节点树文本
     * @param imagePath 截图路径
     * @author Joker.X
     */
    private fun exportArchive(
        id: Long,
        appId: String,
        activityId: String?,
        nodeCount: Int,
        content: String,
        imagePath: String?,
    ) {
        runCatching {
            val fileName = "snapshot_$id.zip"
            val zipFile = File(context.cacheDir, fileName)
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zip ->
                val meta = buildString {
                    appendLine("{")
                    appendLine("  \"id\": $id,")
                    appendLine("  \"appId\": \"$appId\",")
                    appendLine("  \"activityId\": \"${activityId.orEmpty()}\",")
                    appendLine("  \"nodeCount\": $nodeCount")
                    appendLine("}")
                }
                zip.writeEntry("snapshot.json", meta.toByteArray())
                zip.writeEntry("nodes.txt", content.toByteArray())
                imagePath?.let { path ->
                    val imageFile = File(path)
                    if (imageFile.exists()) {
                        zip.putNextEntry(ZipEntry("screenshot.png"))
                        imageFile.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            saveToDownloads(zipFile, fileName)
            zipFile.delete()
        }.onFailure { AppLogger.d("导出快照压缩包失败", it) }
    }

    /**
     * 把文件写入系统下载目录。
     *
     * Android 10 及以上通过 MediaStore 写入，无需存储权限；更低版本写入公共下载目录。
     *
     * @param file 源文件
     * @param fileName 目标文件名
     * @return 写入成功时为 true
     * @author Joker.X
     */
    private fun saveToDownloads(file: File, fileName: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            ) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: return false
            true
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists() && !dir.mkdirs()) return false
            file.copyTo(File(dir, fileName), overwrite = true)
            true
        }
    }.onFailure { AppLogger.d("写入下载目录失败", it) }.getOrDefault(false)

    /**
     * 向压缩包写入一个文本条目。
     *
     * @param name 条目名
     * @param bytes 内容字节
     * @author Joker.X
     */
    private fun ZipOutputStream.writeEntry(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    /**
     * 清理不再被任何快照引用的截图文件。
     *
     * 快照按数量上限淘汰后，对应截图需要同步删除，避免磁盘无上限增长。
     *
     * @author Joker.X
     */
    private suspend fun pruneImages() {
        val referenced = ruleSnapshotDataSource.queryImagePaths().toSet()
        imageDir().listFiles()?.forEach { file ->
            if (file.absolutePath !in referenced) file.delete()
        }
    }

    /**
     * 快照截图目录。
     *
     * @return 截图目录
     * @author Joker.X
     */
    private fun imageDir(): File = File(context.filesDir, "rule_snapshot")

    /**
     * 转换为展示行。
     *
     * @param appInfoMap 应用信息
     * @return 展示行
     * @author Joker.X
     */
    private fun RuleSnapshotEntity.toRow(appInfoMap: Map<String, AppInfo>) = RuleSnapshotRow(
        id = id,
        ctime = ctime,
        appId = appId,
        appName = appInfoMap[appId]?.name ?: appId,
        activityId = activityId,
        nodeCount = nodeCount,
        content = content,
        imagePath = imagePath,
    )
}
