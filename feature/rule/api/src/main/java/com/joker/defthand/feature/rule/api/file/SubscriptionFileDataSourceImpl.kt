package com.joker.defthand.feature.rule.api.file

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.model.RawSubscription
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * 订阅文件数据源。
 *
 * 每个订阅以独立文件保存到应用私有目录 `files/subscription/{id}.json5`，
 * 与 gkd 的订阅存储结构保持一致，写入使用原子替换避免文件损坏。
 * 本数据源只负责订阅文件的读写，不处理排序、UI 状态或业务校验。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
class SubscriptionFileDataSourceImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : SubscriptionFileDataSource {

    /** 订阅文件目录。 */
    private val subsFolder: File
        get() = File(context.filesDir, "subscription").apply { if (!exists()) mkdirs() }

    /**
     * 订阅正文解析缓存。
     *
     * 单份订阅正文可达数兆、上千条规则组，解析成本远高于读取；
     * 以「文件最后修改时间 + 长度」为版本键缓存解析结果，仅文件真正被改写时才重新解析。
     */
    private class CachedSubscription(
        val lastModified: Long,
        val length: Long,
        val value: RawSubscription,
    )

    /** 订阅缓存容量上限，超出时清空重来，防止订阅增多后缓存无界增长耗尽内存。 */
    private val maxCacheSize = 16

    /** 订阅 ID 到已解析正文的缓存，读取可能来自多个 IO 线程。 */
    private val subscriptionCache = ConcurrentHashMap<Long, CachedSubscription>()

    override fun read(id: Long): RawSubscription? {
        val file = fileOf(id)
        if (!file.exists()) {
            subscriptionCache.remove(id)
            return null
        }
        val lastModified = file.lastModified()
        val length = file.length()
        subscriptionCache[id]?.let { cached ->
            if (cached.lastModified == lastModified && cached.length == length) {
                return cached.value
            }
        }
        val parsed = RawSubscription.parse(file.readText())
        if (subscriptionCache.size >= maxCacheSize) subscriptionCache.clear()
        subscriptionCache[id] = CachedSubscription(lastModified, length, parsed)
        return parsed
    }

    override fun write(subscription: RawSubscription) {
        writeBytes(subscription.id, SubscriptionJson5.encode(subscription).encodeToByteArray())
        // 同一毫秒内改写且长度不变时文件版本键无法区分，写入后主动失效缓存
        subscriptionCache.remove(subscription.id)
    }

    override fun delete(id: Long) {
        AtomicFile(fileOf(id)).delete()
        subscriptionCache.remove(id)
    }

    override fun exists(id: Long): Boolean = fileOf(id).exists()

    override fun readText(uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader().readText()
        } ?: error("无法读取所选文件")
    }

    /**
     * 获取订阅文件。
     *
     * @param id 订阅 ID
     * @return 订阅文件
     * @author Joker.X
     */
    private fun fileOf(id: Long): File = File(subsFolder, "$id.json5")

    /**
     * 以原子替换方式写入文件内容。
     *
     * @param id 订阅 ID
     * @param bytes 文件内容
     * @author Joker.X
     */
    private fun writeBytes(id: Long, bytes: ByteArray) {
        val atomicFile = AtomicFile(fileOf(id))
        var output: FileOutputStream? = null
        try {
            output = atomicFile.startWrite()
            output.write(bytes)
            atomicFile.finishWrite(output)
        } catch (e: Exception) {
            atomicFile.failWrite(output)
            throw e
        }
    }
}
