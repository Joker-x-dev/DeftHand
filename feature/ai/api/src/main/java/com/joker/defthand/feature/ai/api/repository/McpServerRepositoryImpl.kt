package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.McpServerConfigStoreDataSource
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * MCP 服务器配置仓库实现。
 *
 * 唯一持久化来源是 [McpServerConfigStoreDataSource]；内存状态承载服务器列表，对外以只读状态流
 * 下发，读取完成前保持空集合。
 *
 * 写入串行化：并发保存通过互斥锁排队，写入失败时不更新内存状态，避免界面展示未持久化的配置。
 * 日志只记录操作与异常类型，不记录地址、Token 与配置内容。
 *
 * @param storeDataSource 配置本地数据源
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class McpServerRepositoryImpl @Inject constructor(
    private val storeDataSource: McpServerConfigStoreDataSource,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : McpServerRepository {

    /** 写入互斥锁，串行化新增、更新、删除与启停。 */
    private val mutex = Mutex()

    /** 内存中的服务器集合。 */
    private val _entries = MutableStateFlow(McpServerConfigEntries())

    /** 对外暴露的只读服务器列表。 */
    override val servers: StateFlow<List<McpServerConfig>> = _entries
        .map { entries -> entries.servers }
        .stateIn(
            scope = applicationScope,
            started = kotlinx.coroutines.flow.SharingStarted.Eagerly,
            initialValue = _entries.value.servers,
        )

    init {
        applicationScope.launch { reload() }
    }

    override suspend fun addServer(config: McpServerConfig): Result<McpServerConfig> = mutex.withLock {
        val normalized = config.normalized()
        // 缺少标识的新条目由仓库分配稳定标识，保证连接与工具名可被引用。
        val target = normalized.copy(
            id = normalized.id.ifEmpty { UUID.randomUUID().toString() },
        )
        mutate { entries ->
            McpServerConfigEntries(
                servers = entries.servers.filterNot { item -> item.id == target.id } + target,
            )
        }.map { target }
    }

    override suspend fun updateServer(config: McpServerConfig): Result<Unit> = mutex.withLock {
        val normalized = config.normalized()
        mutate { entries ->
            if (normalized.id.isEmpty()) return@mutate entries
            val exists = entries.servers.any { item -> item.id == normalized.id }
            // 标识已存在时原位替换，标识缺失时按新增处理。
            val updated = if (exists) {
                entries.servers.map { item -> if (item.id == normalized.id) normalized else item }
            } else {
                entries.servers + normalized
            }
            McpServerConfigEntries(servers = updated)
        }.map { }
    }

    override suspend fun deleteServer(serverId: String): Result<Unit> = mutex.withLock {
        mutate { entries ->
            McpServerConfigEntries(
                servers = entries.servers.filterNot { item -> item.id == serverId },
            )
        }.map { }
    }

    override suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit> = mutex.withLock {
        val exists = _entries.value.servers.any { item -> item.id == serverId }
        if (!exists) return@withLock Result.failure(NoSuchElementException("服务器不存在"))
        mutate { entries ->
            McpServerConfigEntries(
                servers = entries.servers.map { item ->
                    if (item.id == serverId) item.copy(enabled = enabled) else item
                },
            )
        }.map { }
    }

    override suspend fun reload(): Result<List<McpServerConfig>> = mutex.withLock {
        runCatching { storeDataSource.readEntries() }
            .map { stored -> stored ?: McpServerConfigEntries() }
            .onSuccess { resolved -> _entries.value = resolved.normalized() }
            .onFailure { logFailure("读取", it) }
            .map { entries -> entries.servers }
    }

    /**
     * 持久化变换后的集合，成功后同步内存状态。
     *
     * 变换结果与当前状态一致时不产生写入，避免无改动的重复落库。
     *
     * @param transform 由当前集合生成新集合的变换
     * @return 保存结果，成功时携带收敛后的集合
     * @author Joker.X
     */
    private suspend fun mutate(
        transform: (McpServerConfigEntries) -> McpServerConfigEntries,
    ): Result<McpServerConfigEntries> {
        val current = _entries.value
        val target = transform(current).normalized()
        if (target == current) return Result.success(target)
        val result = storeDataSource.writeEntries(target)
        result.onSuccess { _entries.value = target }
        result.onFailure { logFailure("保存", it) }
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
        // 只记录操作与异常，服务器地址与 Bearer Token 不进入日志。
        AppLogger.e("MCP 服务器配置", operation, "失败", throwable)
    }
}
