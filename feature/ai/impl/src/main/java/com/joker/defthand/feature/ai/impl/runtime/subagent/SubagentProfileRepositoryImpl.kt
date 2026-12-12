package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.SubagentProfileStoreDataSource
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 子代理档案仓库实现。
 *
 * 唯一持久化来源是 [SubagentProfileStoreDataSource]；内置档案来自 [SubagentBuiltinProfiles]，
 * 与已保存自定义档案合并后对外下发。内置档案的定义永远以代码为准，持久化内容只决定其启用状态。
 *
 * 写入串行化：并发保存通过互斥锁排队，写入失败时不更新内存状态。日志只记录操作与异常类型，
 * 不记录档案正文。
 *
 * @param storeDataSource 档案本地数据源
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class SubagentProfileRepositoryImpl @Inject constructor(
    private val storeDataSource: SubagentProfileStoreDataSource,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : SubagentProfileRepository {

    /** 写入互斥锁。 */
    private val mutex = Mutex()

    /** 已保存的档案集合。 */
    private val entries = MutableStateFlow(SubagentProfileEntries())

    /** 合并后的档案列表。 */
    private val _profiles = MutableStateFlow(merged(entries.value))

    /** 对外暴露的合并档案列表。 */
    override val profiles: StateFlow<List<SubagentProfile>> = _profiles.asStateFlow()

    init {
        applicationScope.launch { reload() }
    }

    override suspend fun addProfile(profile: SubagentProfile): Result<SubagentProfile> = mutex.withLock {
        val normalized = profile.normalized().copy(builtin = false)
        if (!normalized.ready) return@withLock Result.failure(
            IllegalArgumentException("档案字段不完整：" + normalized.name),
        )
        if (normalized.name in SubagentBuiltinProfiles.NAMES) {
            return@withLock Result.failure(IllegalArgumentException("内置档案不可覆盖"))
        }
        if (entries.value.customProfiles.any { item -> item.name == normalized.name }) {
            return@withLock Result.failure(IllegalArgumentException("同名档案已存在"))
        }
        mutate { current ->
            current.copy(customProfiles = current.customProfiles + normalized)
        }.map { normalized }
    }

    override suspend fun updateProfile(profile: SubagentProfile): Result<Unit> = mutex.withLock {
        val normalized = profile.normalized().copy(builtin = false)
        if (!normalized.ready) return@withLock Result.failure(
            IllegalArgumentException("档案字段不完整：" + normalized.name),
        )
        if (entries.value.customProfiles.none { item -> item.name == normalized.name }) {
            return@withLock Result.failure(NoSuchElementException("档案不存在：" + normalized.name))
        }
        mutate { current ->
            current.copy(
                customProfiles = current.customProfiles.map { item ->
                    if (item.name == normalized.name) normalized else item
                },
            )
        }.map { }
    }

    override suspend fun deleteProfile(name: String): Result<Unit> = mutex.withLock {
        val normalized = SubagentProfile.normalizeName(name)
        if (normalized in SubagentBuiltinProfiles.NAMES) {
            return@withLock Result.failure(IllegalArgumentException("内置档案不可删除"))
        }
        if (entries.value.customProfiles.none { item -> item.name == normalized }) {
            return@withLock Result.failure(NoSuchElementException("档案不存在：" + normalized))
        }
        mutate { current ->
            current.copy(
                customProfiles = current.customProfiles.filterNot { item -> item.name == normalized },
            )
        }.map { }
    }

    override suspend fun setProfileEnabled(name: String, enabled: Boolean): Result<Unit> = mutex.withLock {
        val normalized = SubagentProfile.normalizeName(name)
        val isBuiltin = normalized in SubagentBuiltinProfiles.NAMES
        val isCustom = entries.value.customProfiles.any { item -> item.name == normalized }
        if (!isBuiltin && !isCustom) {
            return@withLock Result.failure(NoSuchElementException("档案不存在：" + normalized))
        }
        mutate { current ->
            if (isBuiltin) {
                val disabled = current.disabledBuiltinNames.toMutableSet()
                if (enabled) disabled.remove(normalized) else disabled.add(normalized)
                current.copy(disabledBuiltinNames = disabled.toList())
            } else {
                current.copy(
                    customProfiles = current.customProfiles.map { item ->
                        if (item.name == normalized) item.copy(enabled = enabled) else item
                    },
                )
            }
        }.map { }
    }

    override suspend fun reload(): Result<List<SubagentProfile>> = mutex.withLock {
        runCatching { storeDataSource.readEntries() }
            .map { stored -> stored ?: SubagentProfileEntries() }
            .onSuccess { resolved ->
                entries.value = resolved.normalized()
                _profiles.value = merged(entries.value)
            }
            .onFailure { failure -> logFailure("读取", failure) }
            .map { _profiles.value }
    }

    /**
     * 持久化变换后的集合，成功后同步内存状态。
     *
     * @param transform 由当前集合生成新集合的变换
     * @return 保存结果
     * @author Joker.X
     */
    private suspend fun mutate(
        transform: (SubagentProfileEntries) -> SubagentProfileEntries,
    ): Result<SubagentProfileEntries> {
        val current = entries.value
        val target = transform(current).normalized()
        if (target == current) return Result.success(target)
        val result = storeDataSource.writeEntries(target)
        result.onSuccess {
            entries.value = target
            _profiles.value = merged(target)
        }
        result.onFailure { failure -> logFailure("保存", failure) }
        return result.map { target }
    }

    /**
     * 记录存储操作失败。
     *
     * @param operation 操作名称
     * @param throwable 异常
     * @author Joker.X
     */
    private fun logFailure(operation: String, throwable: Throwable) {
        AppLogger.e("子代理档案", operation, "失败", throwable)
    }

    /** 档案合并与日志的固定文案。 */
    private companion object {

        /**
         * 合并内置档案与自定义档案。
         *
         * 内置档案保持代码定义顺序并被停用名单裁剪启用状态；自定义档案按名称排序，名称与内置档案
         * 冲突时以内置档案为准。
         *
         * @param entries 已保存的档案集合
         * @return 合并后的档案列表
         * @author Joker.X
         */
        fun merged(entries: SubagentProfileEntries): List<SubagentProfile> {
            val disabled = entries.disabledBuiltinNames.toSet()
            val builtins = SubagentBuiltinProfiles.ALL.map { profile ->
                profile.copy(enabled = profile.name !in disabled)
            }
            val customs = entries.customProfiles
                .filterNot { profile -> profile.name in SubagentBuiltinProfiles.NAMES }
                .sortedBy { profile -> profile.name }
            return builtins + customs
        }
    }
}
