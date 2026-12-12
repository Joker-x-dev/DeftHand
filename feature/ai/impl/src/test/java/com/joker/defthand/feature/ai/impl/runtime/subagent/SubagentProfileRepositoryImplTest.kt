package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.datastore.SubagentProfileStoreDataSource
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 子代理档案仓库测试。
 *
 * 核对内置档案合并、自定义档案增删改、内置档案不可编辑与启停记录：写操作失败时不改变列表，
 * 停用内置档案只影响启用状态而不影响定义。
 *
 * @author Joker.X
 */
class SubagentProfileRepositoryImplTest {

    /** 内存数据源。 */
    private class FakeStore : SubagentProfileStoreDataSource {

        /** 已保存集合。 */
        var saved: SubagentProfileEntries? = null

        override suspend fun readEntries(): SubagentProfileEntries? = saved

        override suspend fun writeEntries(entries: SubagentProfileEntries): Result<Unit> {
            saved = entries
            return Result.success(Unit)
        }

        override suspend fun clearEntries(): Result<Unit> {
            saved = null
            return Result.success(Unit)
        }
    }

    /** 构造待测仓库。 */
    private fun repository(store: FakeStore = FakeStore()): SubagentProfileRepositoryImpl =
        SubagentProfileRepositoryImpl(store, CoroutineScope(Dispatchers.Unconfined))

    /** 空存储时只包含内置档案。 */
    @Test
    fun `空存储回落内置档案`() = runBlocking {
        val repository = repository()
        assertEquals(
            SubagentBuiltinProfiles.ALL.map { profile -> profile.name },
            repository.profiles.value.map { profile -> profile.name },
        )
        assertTrue(repository.profiles.value.all { profile -> profile.builtin })
    }

    /** 新增自定义档案后出现在列表末尾。 */
    @Test
    fun `新增自定义档案`() = runBlocking {
        val repository = repository()
        val result = repository.addProfile(
            SubagentProfile(
                name = "log-auditor",
                summary = "日志审计",
                roleInstruction = "定位异常",
            ),
        )
        assertTrue(result.isSuccess)
        val names = repository.profiles.value.map { profile -> profile.name }
        assertEquals("log-auditor", names.last())
        val saved = repository.profiles.value.last()
        assertFalse(saved.builtin)
        assertTrue(saved.enabled)
    }

    /** 名称与内置档案冲突时拒绝新增。 */
    @Test
    fun `内置档案名不可复用`() = runBlocking {
        val repository = repository()
        val result = repository.addProfile(
            SubagentProfile(name = "explore", summary = "覆盖", roleInstruction = "覆盖"),
        )
        assertTrue(result.isFailure)
    }

    /** 停用内置档案只改变启用状态。 */
    @Test
    fun `停用内置档案`() = runBlocking {
        val repository = repository()
        assertTrue(repository.setProfileEnabled("coder", false).isSuccess)
        val coder = repository.profiles.value.first { profile -> profile.name == "coder" }
        assertFalse(coder.enabled)
        // 定义仍取自代码，角色指令不因停用而丢失。
        assertTrue(coder.roleInstruction.isNotBlank())
    }

    /** 内置档案不可删除。 */
    @Test
    fun `内置档案不可删除`() = runBlocking {
        val repository = repository()
        assertTrue(repository.deleteProfile("plan").isFailure)
        assertTrue(repository.profiles.value.any { profile -> profile.name == "plan" })
    }

    /** 自定义档案可更新与删除。 */
    @Test
    fun `自定义档案可更新与删除`() = runBlocking {
        val repository = repository()
        repository.addProfile(
            SubagentProfile(name = "log-auditor", summary = "日志审计", roleInstruction = "定位异常"),
        )
        val updated = SubagentProfile(
            name = "log-auditor",
            summary = "日志审计与根因",
            roleInstruction = "定位异常并给出根因",
        )
        assertTrue(repository.updateProfile(updated).isSuccess)
        assertEquals(
            "日志审计与根因",
            repository.profiles.value.first { profile -> profile.name == "log-auditor" }.summary,
        )
        assertTrue(repository.deleteProfile("log-auditor").isSuccess)
        assertFalse(repository.profiles.value.any { profile -> profile.name == "log-auditor" })
    }

    /** 不存在的档案更新与删除返回失败。 */
    @Test
    fun `不存在的档案操作失败`() = runBlocking {
        val repository = repository()
        assertTrue(
            repository.updateProfile(
                SubagentProfile(name = "missing", summary = "x", roleInstruction = "y"),
            ).isFailure,
        )
        assertTrue(repository.deleteProfile("missing").isFailure)
        assertTrue(repository.setProfileEnabled("missing", true).isFailure)
    }

    /** 重新读取后恢复已保存档案。 */
    @Test
    fun `重新读取恢复已保存档案`() = runBlocking {
        val store = FakeStore()
        val first = repository(store)
        first.addProfile(
            SubagentProfile(name = "log-auditor", summary = "日志审计", roleInstruction = "定位异常"),
        )
        val second = repository(store)
        assertTrue(second.profiles.value.any { profile -> profile.name == "log-auditor" })
    }
}
