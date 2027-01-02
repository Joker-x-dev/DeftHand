package com.joker.defthand.feature.rule.api.repository

import android.net.Uri
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.model.RawSubscription
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模拟正文写入成功而索引写入失败，验证原始规则可恢复。 */
class SubscriptionWriteTest {
    /** 索引故障时新增不留孤立文件，编辑不丢失原文。 */
    @Test
    fun restoreAfterIndexFailure() = runBlocking {
        val original = RawSubscription(id = -1, name = "原规则", version = 1)
        val files = mutableMapOf(original.id to original)
        val repository = SubscriptionRepository(
            object : SubscriptionIndexDataSource {
                /** 订阅索引流。 */
                override fun observeItems() = flowOf(emptyList<RuleSubsItemEntity>())
                /** 模拟原文件尚未被索引。 */
                override suspend fun queryItems() = emptyList<RuleSubsItemEntity>()
                /** 模拟写入失败。 */
                override suspend fun upsertItem(item: RuleSubsItemEntity): Unit = error("索引不可写")
                /** 禁止修改开关。 */
                override suspend fun updateItemEnable(id: Long, enable: Boolean): Unit = error("不应修改开关")
                /** 禁止删除索引。 */
                override suspend fun deleteItem(id: Long): Unit = error("不应删除索引")
            },
            object : SubscriptionFileDataSource {
                /** 读取内存正文。 */
                override fun read(id: Long) = files[id]
                /** 写入内存正文。 */
                override fun write(subscription: RawSubscription) { files[subscription.id] = subscription }
                /** 移除失败的新文件。 */
                override fun delete(id: Long) { files.remove(id) }
                /** 查询正文是否存在。 */
                override fun exists(id: Long) = id in files
                /** 不使用外部导入。 */
                override fun readText(uri: Uri): String = error("不应导入")
            },
        )
        val changed = original.copy(name = "新规则")
        assertTrue(repository.addLocalSubscription(changed) is SubscriptionImportResult.Failure)
        assertEquals(mapOf(original.id to original), files)
        assertTrue(repository.replaceVerified(original, changed) is SubscriptionImportResult.Failure)
        assertEquals(original, files[original.id])
        assertTrue(repository.replaceVerified(changed, original) is SubscriptionImportResult.Failure)
    }

    /** 删除失败不丢失原始文件与开关，旧版本和重名写入均被拒绝。 */
    @Test
    fun protectDeletionAndNames() = runBlocking {
        val first = RawSubscription(id = -1, name = "签到", version = 1)
        val second = first.copy(id = -2, name = "提醒")
        val files = mutableMapOf(first.id to first, second.id to second)
        val entries = files.keys.associateWith { RuleSubsItemEntity(id = it, enable = true) }.toMutableMap()
        val initial = entries.toMap()
        var failIndex = true
        var failFile = true
        val repository = SubscriptionRepository(
            object : SubscriptionIndexDataSource {
                /** 返回当前订阅索引。 */
                override fun observeItems() = flowOf(entries.values.toList())
                /** 返回写锁内可见的索引。 */
                override suspend fun queryItems() = entries.values.toList()
                /** 恢复索引及原始开关。 */
                override suspend fun upsertItem(item: RuleSubsItemEntity) { entries[item.id] = item }
                /** 测试期间禁止改变开关。 */
                override suspend fun updateItemEnable(id: Long, enable: Boolean): Unit = error("不应修改开关")
                /** 模拟索引删除故障。 */
                override suspend fun deleteItem(id: Long) {
                    check(!failIndex)
                    entries.remove(id)
                }
            },
            object : SubscriptionFileDataSource {
                /** 读取订阅原文。 */
                override fun read(id: Long) = files[id]
                /** 保存订阅原文。 */
                override fun write(subscription: RawSubscription) { files[subscription.id] = subscription }
                /** 模拟文件删除静默失败。 */
                override fun delete(id: Long) { if (!failFile) files.remove(id) }
                /** 核验文件删除结果。 */
                override fun exists(id: Long) = id in files
                /** 禁止外部导入。 */
                override fun readText(uri: Uri): String = error("不应导入")
            },
        )
        assertTrue(repository.addLocalSubscription(first) is SubscriptionImportResult.Failure)
        assertTrue(repository.replaceVerified(first, first.copy(name = second.name)) is SubscriptionImportResult.Failure)
        assertTrue(!repository.deleteVerified(first.copy(version = 2)))
        assertTrue(runCatching { repository.deleteVerified(first) }.isFailure)
        assertEquals(initial, entries)
        assertEquals(first, files[first.id])
        failIndex = false
        assertTrue(runCatching { repository.deleteVerified(first) }.isFailure)
        assertEquals(initial, entries)
        assertEquals(first, files[first.id])
        failFile = false
        assertTrue(repository.deleteVerified(first))
        assertEquals(setOf(second.id), entries.keys)
        assertEquals(mapOf(second.id to second), files)
    }
}
