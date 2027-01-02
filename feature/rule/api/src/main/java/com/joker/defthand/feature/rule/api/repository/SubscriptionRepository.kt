package com.joker.defthand.feature.rule.api.repository

import android.net.Uri
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import kotlinx.coroutines.NonCancellable
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 规则订阅仓库。
 *
 * 组合订阅文件正文与订阅索引，向 ViewModel 暴露订阅列表、导入与删除等业务动作。
 * 页面层只接触本仓库，不感知订阅文件位置、序列化格式或数据库表结构。
 *
 * @param indexDataSource 订阅索引数据源
 * @param fileDataSource 订阅文件数据源
 * @author Joker.X
 */
@Singleton
class SubscriptionRepository @Inject constructor(
    private val indexDataSource: SubscriptionIndexDataSource,
    private val fileDataSource: SubscriptionFileDataSource,
) {

    /**
     * 订阅写入互斥锁。
     *
     * 编辑器按「读取最新正文 → 变换 → 写回」提交，导入、删除与更新也会改写同一条订阅；
     * 文件写入本身只有原子替换语义，不具备跨协程的先后保证，因此在这里串行化全部写操作，
     * 避免并发提交互相覆盖。
     */
    private val writeMutex = Mutex()

    /**
     * 分配本地订阅 ID。
     *
     * 本地订阅使用负数 ID，与 gkd 的「负数即本地」约定一致；取现有最小 ID 再减一，
     * 全部为远程订阅时从 -1 开始。
     *
     * @return 未被占用的本地订阅 ID
     * @author Joker.X
     */
    suspend fun nextLocalSubscriptionId(): Long = withContext(Dispatchers.IO) {
        val minId = indexDataSource.queryItems().minOfOrNull { it.id } ?: 0L
        minId.coerceAtMost(0L) - 1
    }

    /**
     * 在写锁内分配本地编号并保存草稿，防止并发新增覆盖已有订阅。
     * @param draft 订阅草稿
     * @return 实际保存结果
     */
    suspend fun addLocalSubscription(draft: RawSubscription): SubscriptionImportResult = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            if (nameTaken(draft.name)) return@withLock duplicateName()
            var id = nextLocalSubscriptionId()
            while (fileDataSource.exists(id)) id--
            saveVerified(draft.copy(id = id), null)
        }
    }

    /**
     * 校验编辑所依据的版本，避免旧快照覆盖并发修改。
     * @param original 编辑前的订阅
     * @param updated 变更后的同一条订阅
     * @return 保存结果
     */
    suspend fun replaceVerified(original: RawSubscription, updated: RawSubscription): SubscriptionImportResult =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                if (updated.id != original.id || fileDataSource.read(original.id) != original) {
                    return@withLock SubscriptionImportResult.Failure(SubscriptionImportResult.FailureReason.Save, "订阅已变化")
                }
                if (original.name != updated.name && nameTaken(updated.name, updated.id)) {
                    return@withLock duplicateName()
                }
                saveVerified(updated, original)
            }
        }

    /**
     * 写锁内按工具使用的订阅名称检查冲突。
     * @param name 候选名称
     * @param exceptId 编辑时排除自身
     * @return 是否与其他订阅重名
     */
    private suspend fun nameTaken(name: String, exceptId: Long? = null): Boolean =
        indexDataSource.queryItems().any { item ->
            // 单个损坏的订阅不应阻止其他可读订阅的保存。
            item.id != exceptId && runCatching { fileDataSource.read(item.id)?.name?.trim() }.getOrNull() == name.trim()
        }

    /** @return 订阅重名的写入失败结果 */
    private fun duplicateName() = SubscriptionImportResult.Failure(
        SubscriptionImportResult.FailureReason.Save, "订阅名称重复",
    )

    /**
     * 使用应用原生编解码器预检，索引写入失败时恢复此前的正文。
     * @param updated 新订阅
     * @param original 原订阅，新增时为空
     * @return 文件与索引的保存结果
     */
    private suspend fun saveVerified(updated: RawSubscription, original: RawSubscription?): SubscriptionImportResult {
        val valid = runCatching { SubscriptionJson5.decode(SubscriptionJson5.encode(updated)) == updated }.getOrDefault(false)
        if (!valid) return SubscriptionImportResult.Failure(SubscriptionImportResult.FailureReason.Save, "规则无法无损保存")
        return withContext(NonCancellable) {
            val result = save(updated)
            if (result is SubscriptionImportResult.Failure) {
                if (original == null) fileDataSource.delete(updated.id) else fileDataSource.write(original)
            }
            result
        }
    }

    /**
     * 订阅列表，按索引排序读取对应订阅正文。
     *
     * @return 订阅数据列表 Flow
     * @author Joker.X
     */
    fun observeSubscriptions(): Flow<List<RawSubscription>> {
        return indexDataSource.observeItems()
            .map { items ->
                items.mapNotNull { item ->
                    runCatching { fileDataSource.read(item.id) }.getOrNull()
                }
            }
            .flowOn(Dispatchers.IO)
    }

    /**
     * 观察订阅列表，包含订阅索引与正文。
     *
     * 规则引擎需要订阅索引中的启用状态，页面需要正文内容，因此一并返回。
     *
     * @return 订阅组合项列表 Flow
     * @author Joker.X
     */
    fun observeSubsEntries(): Flow<List<RuleSubsViewEntry>> {
        return indexDataSource.observeItems()
            .map { items ->
                items.map { item ->
                    RuleSubsViewEntry(
                        subsItem = item,
                        subscription = runCatching {
                            fileDataSource.read(item.id)
                        }.getOrNull(),
                    )
                }
            }
            .flowOn(Dispatchers.IO)
    }

    /**
     * 观察单个订阅索引项及其正文。
     *
     * 编辑页只需要当前订阅正文，按索引变化仅读取目标订阅，避免每次索引变化解析全部订阅文件。
     *
     * @param id 订阅 ID
     * @return 订阅组合项 Flow，订阅不存在时发出 null
     * @author Joker.X
     */
    fun observeSubsEntry(id: Long): Flow<RuleSubsViewEntry?> {
        return indexDataSource.observeItems()
            .map { items ->
                val item = items.firstOrNull { it.id == id } ?: return@map null
                RuleSubsViewEntry(
                    subsItem = item,
                    subscription = runCatching { fileDataSource.read(id) }.getOrNull(),
                )
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)
    }

    /**
     * 读取一次当前订阅组合项。
     *
     * 供订阅更新检查这类一次性任务使用，避免为了取一份快照而长期订阅。
     *
     * @return 订阅组合项列表
     * @author Joker.X
     */
    suspend fun getSubsEntries(): List<RuleSubsViewEntry> = observeSubsEntries().first()

    /**
     * 更新订阅启用状态。
     *
     * @param id 订阅 ID
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun updateEnable(id: Long, enable: Boolean) = withContext(Dispatchers.IO) {
        writeMutex.withLock { indexDataSource.updateItemEnable(id, enable) }
    }

    /**
     * 从本地文件导入订阅。
     *
     * 读取所选文件文本、按 JSON5 解析订阅，再以订阅自带 ID 持久化；
     * 相同 ID 的订阅按覆盖处理。
     *
     * @param uri 文件选择器返回的文件地址
     * @return 导入结果
     * @author Joker.X
     */
    suspend fun importFromUri(uri: Uri): SubscriptionImportResult = withContext(Dispatchers.IO) {
        val text = try {
            fileDataSource.readText(uri)
        } catch (e: Exception) {
            return@withContext SubscriptionImportResult.Failure(
                reason = SubscriptionImportResult.FailureReason.ReadFile,
                detail = e.message,
            )
        }
        if (text.isBlank()) {
            return@withContext SubscriptionImportResult.Failure(
                reason = SubscriptionImportResult.FailureReason.EmptyFile,
            )
        }
        val subscription = try {
            RawSubscription.parse(text)
        } catch (e: Exception) {
            return@withContext SubscriptionImportResult.Failure(
                reason = SubscriptionImportResult.FailureReason.Parse,
                detail = e.message,
            )
        }
        return@withContext writeMutex.withLock { save(subscription) }
    }

    /**
     * 以「读取最新正文 → 变换 → 写回」的原子方式更新订阅。
     *
     * 编辑器的每个编辑层级都基于进入时的快照修改，若直接整体写回会覆盖期间的其它改动；
     * 本方法在写锁内重新读取最新正文，交给 [transform] 生成新正文后写回，
     * 并在正文未发生变化时跳过写入，避免无谓地重写数兆大小的订阅文件。
     *
     * @param id 订阅 ID
     * @param transform 正文变换，返回 null 表示保持原样
     * @return 更新结果，订阅不存在或写入失败时返回失败
     * @author Joker.X
     */
    suspend fun mutateSubscription(
        id: Long,
        transform: (RawSubscription) -> RawSubscription?,
    ): SubscriptionImportResult = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val current = fileDataSource.read(id)
                ?: return@withLock SubscriptionImportResult.Failure(
                    reason = SubscriptionImportResult.FailureReason.Save,
                    detail = "订阅 $id 不存在",
                )
            val updated = transform(current) ?: current
            if (updated == current) {
                return@withLock SubscriptionImportResult.Success(
                    subscription = current,
                    kind = SubscriptionImportResult.Kind.Updated,
                )
            }
            save(updated)
        }
    }

    /**
     * 读取单个订阅。
     *
     * @param id 订阅 ID
     * @return 订阅数据，订阅不存在时返回 null
     * @author Joker.X
     */
    suspend fun getSubscription(id: Long): RawSubscription? = withContext(Dispatchers.IO) {
        fileDataSource.read(id)
    }

    /**
     * 删除订阅。
     *
     * @param id 订阅 ID
     * @author Joker.X
     */
    suspend fun delete(id: Long) {
        deleteChecked(id, null)
    }

    /**
     * @param original 工具确认的订阅原文
     * @return 订阅未被替换且删除成功
     */
    suspend fun deleteVerified(original: RawSubscription): Boolean = deleteChecked(original.id, original)

    /**
     * @param id 目标编号
     * @param expected 工具读取的版本，手动清理损坏订阅时为空
     * @return 版本是否一致且删除成功
     */
    private suspend fun deleteChecked(id: Long, expected: RawSubscription?): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val item = indexDataSource.queryItems().singleOrNull { it.id == id }
            if (expected != null && (item == null || fileDataSource.read(id) != expected)) return@withLock false
            // 索引删除失败时保留原文件，文件删除失败时恢复原索引。
            withContext(NonCancellable) {
                indexDataSource.deleteItem(id)
                try {
                    fileDataSource.delete(id)
                    check(!fileDataSource.exists(id)) { "订阅文件删除失败" }
                } catch (error: Exception) {
                    if (item != null) indexDataSource.upsertItem(item)
                    throw error
                }
                true
            }
        }
    }

    /**
     * 更新已有订阅。
     *
     * 以订阅自带的 ID 覆盖订阅正文与索引，用于编辑订阅信息后的持久化。
     *
     * @param subscription 订阅数据
     * @return 更新结果
     * @author Joker.X
     */
    suspend fun updateSubscription(subscription: RawSubscription): SubscriptionImportResult =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                save(subscription)
            }
        }

    /**
     * 持久化订阅正文与索引。
     *
     * @param subscription 订阅数据
     * @return 导入结果，新增或覆盖由是否已存在同 ID 索引决定
     * @author Joker.X
     */
    private suspend fun save(subscription: RawSubscription): SubscriptionImportResult {
        val existing = indexDataSource.queryItems()
        val current = existing.find { it.id == subscription.id }
        return try {
            fileDataSource.write(subscription)
            val item = current ?: RuleSubsItemEntity(
                id = subscription.id,
                order = if (existing.isEmpty()) 1 else existing.maxOf { it.order } + 1,
            )
            indexDataSource.upsertItem(item.copy(mtime = System.currentTimeMillis()))
            val kind = if (current == null) {
                SubscriptionImportResult.Kind.Added
            } else {
                SubscriptionImportResult.Kind.Updated
            }
            SubscriptionImportResult.Success(subscription, kind)
        } catch (e: Exception) {
            SubscriptionImportResult.Failure(
                reason = SubscriptionImportResult.FailureReason.Save,
                detail = e.message,
            )
        }
    }
}

/**
 * 订阅导入结果。
 *
 * @author Joker.X
 */
sealed interface SubscriptionImportResult {

    /**
     * 导入成功。
     *
     * @param subscription 导入后的订阅数据
     * @param kind 新增或覆盖
     * @author Joker.X
     */
    data class Success(
        val subscription: RawSubscription,
        val kind: Kind,
    ) : SubscriptionImportResult

    /**
     * 导入失败。
     *
     * @param reason 失败原因，用于上层映射用户可读文案
     * @param detail 原始错误详情，仅用于日志排查，不直接展示给用户
     * @author Joker.X
     */
    data class Failure(
        val reason: FailureReason,
        val detail: String? = null,
    ) : SubscriptionImportResult

    /**
     * 导入类型。
     *
     * @author Joker.X
     */
    enum class Kind {
        /** 新增订阅。 */
        Added,

        /** 覆盖已有订阅。 */
        Updated,
    }

    /**
     * 导入失败原因。
     *
     * @author Joker.X
     */
    enum class FailureReason {
        /** 所选文件无法读取。 */
        ReadFile,

        /** 所选文件内容为空。 */
        EmptyFile,

        /** 订阅内容解析失败。 */
        Parse,

        /** 订阅写入失败。 */
        Save,
    }
}
