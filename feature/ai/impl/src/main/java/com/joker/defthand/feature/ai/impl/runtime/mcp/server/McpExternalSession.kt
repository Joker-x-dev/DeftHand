package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentExecutionPolicy
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentSuspendingToolExecutor
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/**
 * 本地 MCP 服务停止或访问令牌更新时用于中断尚未完成的工具调用。
 *
 * @author Joker.X
 */
internal class McpServerStoppedException : RuntimeException("Local MCP call cancelled")

/**
 * 外部 MCP 客户端共享的工具执行会话。
 *
 * 外部调用之间逐个串行执行；每次调用作为独立协程运行，并交给共享工具执行入口。该入口与内置 Agent
 * 使用同一份独占闸门，因此屏幕与设备修改操作不会与内置 Agent 并发进入，参数校验、无障碍复核与
 * 异常收敛也与内置 Agent 一致。
 *
 * 会话关闭或访问令牌更新时取消全部在途调用协程；取消后的调用抛出 [McpServerStoppedException]，
 * 等待共享闸门的调用在取消后不再进入工具执行逻辑。
 *
 * @param executor 可在协程中取消的工具执行入口
 * @author Joker.X
 */
internal class McpExternalSession(
    private val executor: AgentSuspendingToolExecutor,
) : AutoCloseable {

    /** 串行执行外部调用的互斥量。 */
    private val serial = Mutex()

    /** 保护关闭标记与活动调用集合的锁。 */
    private val stateLock = Any()

    /** 会话是否已关闭。 */
    private var closed = false

    /** 尚在等待或执行的调用协程。 */
    private val activeJobs = LinkedHashSet<Job>()

    /**
     * 执行一次工具调用，并阻塞当前线程直到调用完成或被取消。
     *
     * @param name 工具名
     * @param arguments 工具参数对象
     * @param allows 身份授权复检，默认禁止外部请求使用高级服务
     * @return 工具执行结果
     * @throws McpServerStoppedException 会话已停止或调用被取消时
     * @author Joker.X
     */
    fun execute(
        name: String,
        arguments: JsonObject,
        allows: (PrivilegeSource) -> Boolean = { false },
    ): ToolResult {
        val call = ToolCall(id = "mcp-" + UUID.randomUUID(), name = name, argumentsJson = arguments.toString())
        val job = Job()
        synchronized(stateLock) {
            if (closed) throw McpServerStoppedException()
            activeJobs += job
        }
        try {
            val task = CoroutineScope(job + Dispatchers.IO + AgentExecutionPolicy(allows)).async {
                serial.withLock {
                    // 获取互斥量期间可能已被取消，进入工具执行前再次检查
                    ensureActive()
                    val result = executor.runTool(call)
                    // 工具忽略取消并返回时仍按取消结束，避免把已取消调用的结果回传客户端
                    ensureActive()
                    result
                }
            }
            return try {
                runBlocking { task.await() }
            } catch (_: CancellationException) {
                throw McpServerStoppedException()
            } catch (failure: Exception) {
                if (job.isCancelled) throw McpServerStoppedException()
                throw failure
            }
        } finally {
            synchronized(stateLock) { activeJobs -= job }
            job.cancel()
        }
    }

    /**
     * 取消当前全部在途调用，但会话仍保持打开以接受新调用。
     *
     * 用于访问令牌重新生成：旧令牌下已开始的调用按取消结束，新令牌下的调用重新进入会话。
     *
     * @author Joker.X
     */
    fun cancelInFlight() {
        val snapshot = synchronized(stateLock) { activeJobs.toList() }
        snapshot.forEach { job -> job.cancel() }
    }

    /** 标记会话关闭并取消全部在途调用，后续调用直接按已停止处理。 */
    override fun close() {
        val snapshot = synchronized(stateLock) {
            if (closed) return
            closed = true
            activeJobs.toList()
        }
        snapshot.forEach { job -> job.cancel() }
    }
}
