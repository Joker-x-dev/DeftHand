package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.registration.McpToolRegistrar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.joker.defthand.feature.ai.impl.component.message

/**
 * MCP 服务器连接与工具登记编排。
 *
 * 负责把配置变化转换为连接动作：启用服务器时握手并拉取 `tools/list`，把远端工具登记进动态
 * 注册表；停用或删除时注销对应工具并断开连接。工具的存活周期由本类维护，注册表只保存登记结果。
 *
 * 触发时机：
 * - [start] 在进入 MCP 服务器页或发起 Agent 运行前调用，按已保存配置刷新全部启用服务器；
 * - 服务器页在启用、编辑保存后调用 [refresh]；
 * - 停用、删除后调用 [release]。
 *
 * 连接动作由 [Mutex] 串行化，保证同一服务器的注销与登记不会交错；单台服务器失败只记录自身状态，
 * 不影响其他服务器。工具名由 [McpToolRegistrar] 从配置与远端声明推导，注销使用同一份推导结果，
 * 因此刷新前后不会残留旧名称。
 *
 * @param repository 服务器配置仓库
 * @param registrar 远端工具登记器
 * @param transport 传输层实现
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class McpServerManager @Inject constructor(
    private val repository: McpServerRepository,
    private val registrar: McpToolRegistrar,
    private val transport: McpHttpTransport,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 连接动作互斥锁。 */
    private val mutex = Mutex()

    /** 服务器标识到运行期状态的映射。 */
    private val _states = MutableStateFlow<Map<String, McpServerRuntimeState>>(emptyMap())

    /** 对外暴露的只读运行期状态。 */
    val states: StateFlow<Map<String, McpServerRuntimeState>> = _states.asStateFlow()

    /** 服务器标识到客户端的映射。 */
    private val clients = mutableMapOf<String, McpHttpClient>()

    /** 服务器标识到已登记工具名的映射，用于按名称注销。 */
    private val registeredNames = mutableMapOf<String, List<String>>()

    /** 是否已启动首次刷新。 */
    private var started: Boolean = false

    /**
     * 启动首次刷新。
     *
     * 幂等入口：重复调用不会重复连接。首次刷新在应用级作用域内执行，调用方无需等待握手完成，
     * 使页面进入与运行受理都不被网络阻塞。
     *
     * @author Joker.X
     */
    fun start() {
        if (started) return
        started = true
        applicationScope.launch {
            // 配置可能尚未读取完成，先确保仓库已水合再按启用状态刷新。
            repository.reload()
            refreshEnabled()
        }
    }

    /**
     * 在应用级作用域内刷新单台服务器。
     *
     * 界面作用域在离开页面时会被取消，连接与登记动作必须与应用进程同生命周期，
     * 否则取消会中断刷新并把服务器状态停留在连接中。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    fun scheduleRefresh(serverId: String) {
        applicationScope.launch { refresh(serverId) }
    }

    /**
     * 在应用级作用域内释放单台服务器。
     *
     * 与 [scheduleRefresh] 对称：注销工具与释放会话不能因为页面作用域取消而中断。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    fun scheduleRelease(serverId: String) {
        applicationScope.launch { release(serverId) }
    }

    /**
     * 刷新全部启用服务器。
     *
     * @author Joker.X
     */
    suspend fun refreshEnabled() {
        repository.servers.value
            .filter { server -> server.enabled }
            .forEach { server -> refresh(server.id) }
    }

    /**
     * 重新连接并刷新单台服务器的工具。
     *
     * 已启用且配置完整的服务器会先断开旧连接并注销旧工具，再握手登记新工具；配置被停用、
     * 删除或不完整时退化为释放连接，保证停用的服务器不会继续向模型提供工具。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    suspend fun refresh(serverId: String) {
        mutex.withLock {
            val config = repository.servers.value.firstOrNull { server -> server.id == serverId }
            if (config == null || !config.enabled || !config.ready) {
                releaseLocked(serverId)
                return@withLock
            }
            // 旧连接与旧工具先释放，避免刷新后残留上一份工具声明。
            releaseLocked(serverId)
            updateState(
                McpServerRuntimeState(serverId = serverId, status = McpConnectionStatus.CONNECTING),
            )
            val client = McpHttpClient(config, transport)
            val result = catchingFailure {
                val handshake = client.initialize()
                val toolList = client.listTools()
                handshake to toolList
            }
            result.onSuccess { (handshake, toolList) ->
                clients[serverId] = client
                val registration = registrar.register(config, toolList.tools, client)
                registeredNames[serverId] = registration.registeredNames
                updateState(
                    McpServerRuntimeState(
                        serverId = serverId,
                        status = McpConnectionStatus.CONNECTED,
                        protocolVersion = handshake.protocolVersion,
                        remoteServerName = handshake.serverName,
                        toolCount = toolList.tools.size,
                        registeredCount = registration.registeredNames.size,
                        conflictCount = registration.conflicts.size,
                        truncated = toolList.truncation != null,
                        truncationReason = toolList.truncation?.wireValue,
                    ),
                )
            }.onFailure { failure ->
                val classified = classify(failure)
                // 只记录服务器标识与失败类别，配置内容与凭据不进入日志。
                AppLogger.e("MCP 服务器连接失败：server=" + serverId + ", code=" + classified.first)
                catchingFailure { client.close() }
                updateState(
                    McpServerRuntimeState(
                        serverId = serverId,
                        status = McpConnectionStatus.FAILED,
                        failureCode = classified.first,
                        failureDetail = classified.second,
                    ),
                )
            }
        }
    }

    /**
     * 释放一台服务器的连接与工具。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    suspend fun release(serverId: String) {
        mutex.withLock { releaseLocked(serverId) }
    }

    /**
     * 测试连接可用性。
     *
     * 只做握手与工具清单读取，不登记工具、不改动运行期状态，用于保存前验证配置。
     *
     * @param config 待测试的服务器配置
     * @return 连接测试结果
     * @author Joker.X
     */
    suspend fun testConnection(config: McpServerConfig): McpConnectionTest {
        if (!config.ready) {
            return McpConnectionTest.Failure(
                code = McpFailureCode.INVALID_ENDPOINT,
                detail = "服务器名称或地址为空",
            )
        }
        val client = catchingFailure { McpHttpClient(config, transport) }.getOrElse { failure ->
            val classified = classify(failure)
            return McpConnectionTest.Failure(classified.first, classified.second)
        }
        return catchingFailure {
            val handshake = client.initialize()
            val toolList = client.listTools()
            McpConnectionTest.Success(
                protocolVersion = handshake.protocolVersion,
                serverName = handshake.serverName,
                toolCount = toolList.tools.size,
                truncated = toolList.truncation != null,
            )
        }.getOrElse { failure ->
            val classified = classify(failure)
            McpConnectionTest.Failure(classified.first, classified.second)
        }.also {
            catchingFailure { client.close() }
        }
    }

    /**
     * 在已持有互斥锁的情况下释放连接与工具。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    private suspend fun releaseLocked(serverId: String) {
        registeredNames.remove(serverId)?.let { names -> registrar.unregister(names) }
        clients.remove(serverId)?.let { client -> catchingFailure { client.close() } }
        if (_states.value.containsKey(serverId)) {
            _states.value = _states.value - serverId
        }
    }

    /**
     * 更新单台服务器的运行期状态。
     *
     * @param state 最新状态
     * @author Joker.X
     */
    private fun updateState(state: McpServerRuntimeState) {
        _states.value = _states.value + (state.serverId to state)
    }

    /**
     * 把任意异常归类为失败类别与说明。
     *
     * @param failure 原始异常
     * @return 失败类别与说明
     * @author Joker.X
     */
    private fun classify(failure: Throwable): Pair<McpFailureCode, String> {
        if (failure is McpFailure) return failure.code to (failure.message.orEmpty())
        return McpFailureCode.UNKNOWN to
            (failure.message ?: failure.javaClass.simpleName).take(MAX_DETAIL_CHARS)
    }

    /**
     * 捕获可恢复异常并保留协程取消语义。
     *
     * 协程取消必须继续向上传播，否则页面或运行结束后连接动作仍在后台占用互斥锁；
     * 其余异常收敛为 [Result]，由调用方转换为运行期状态。
     *
     * @param block 待执行动作
     * @return 动作结果
     * @author Joker.X
     */
    private inline fun <T> catchingFailure(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    private companion object {

        /** 未归类异常的说明最大字符数。 */
        const val MAX_DETAIL_CHARS = 200
    }
}