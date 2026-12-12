package com.joker.defthand.core.accessibility

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.atomicfu.atomic

/**
 * 无障碍查询执行器。
 *
 * 无障碍节点与窗口读取走系统 Binder，调用可能长时间不返回；执行器把查询放在独占线程上执行，
 * 用忙状态拒绝并发查询，并在超时后把本次查询标记为作废。
 *
 * 超时无法中断已发出的 Binder 事务，查询体需要在每次远端读取之间调用 [ensureActive] 主动退出；
 * 超时后执行器仍认为通道被占用，直到查询体自行结束，避免请求在线程池中积压。
 *
 * @author Joker.X
 */
class A11yQueryExecutor : AutoCloseable {

    /** 查询占用标记，同一时刻只允许一个查询进入执行器。 */
    private val busy = atomic(false)

    /** 关闭标记。 */
    private val closed = atomic(false)

    /** 当前线程正在执行的查询上下文，用于 [ensureActive] 判断开销。 */
    private val currentQuery = ThreadLocal<QueryContext>()

    /** 单线程查询执行器，队列容量为 1，拒绝时由忙状态兜底。 */
    private val executor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(1),
        { runnable -> Thread(runnable, QUERY_THREAD_NAME).apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy(),
    )

    /** 是否已有查询占用执行器。 */
    val isBusy: Boolean
        get() = busy.value

    /** 执行器是否已关闭。 */
    val isClosed: Boolean
        get() = closed.value

    /**
     * 执行一次无障碍查询。
     *
     * 忙、已关闭、超时与查询体异常分别对应 [A11yQueryResult] 的不同状态；
     * 查询超时后查询体在下一次 [ensureActive] 检查点退出。
     *
     * @param T 查询结果类型
     * @param timeoutMillis 超时毫秒数，超出 [MIN_TIMEOUT_MILLIS]..[MAX_TIMEOUT_MILLIS] 时按边界取值
     * @param isActive 查询有效性的判定，返回 false 表示通道已失效
     * @param block 查询体，只允许无副作用的读取
     * @return 查询结果
     * @author Joker.X
     */
    fun <T> query(
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        isActive: () -> Boolean = { true },
        block: () -> T,
    ): A11yQueryResult<T> {
        if (closed.value) return A11yQueryResult.Closed
        if (Thread.currentThread().isInterrupted) return A11yQueryResult.TimedOut
        if (!busy.compareAndSet(expect = false, update = true)) return A11yQueryResult.Busy
        val context = QueryContext(isActive)
        val task = FutureTask {
            currentQuery.set(context)
            try {
                ensureActive()
                block().also { ensureActive() }
            } finally {
                currentQuery.remove()
                busy.value = false
            }
        }
        try {
            executor.execute(task)
        } catch (_: RejectedExecutionException) {
            busy.value = false
            return if (closed.value) A11yQueryResult.Closed else A11yQueryResult.Busy
        }
        return try {
            val value = task.get(timeoutMillis.coerceIn(MIN_TIMEOUT_MILLIS, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
            if (closed.value) A11yQueryResult.Closed else A11yQueryResult.Completed(value)
        } catch (_: TimeoutException) {
            context.cancelled.value = true
            A11yQueryResult.TimedOut
        } catch (_: InterruptedException) {
            context.cancelled.value = true
            Thread.currentThread().interrupt()
            A11yQueryResult.TimedOut
        } catch (error: ExecutionException) {
            if (error.cause is CancellationException) {
                A11yQueryResult.TimedOut
            } else {
                A11yQueryResult.Failed(error.cause ?: error)
            }
        }
    }

    /**
     * 检查当前查询是否仍然有效。
     *
     * 只对正在执行查询的线程生效；查询已超时、已关闭或有效性判定失败时抛出
     * [CancellationException]，由执行器转换为 [A11yQueryResult.TimedOut]。
     *
     * @author Joker.X
     */
    fun ensureActive() {
        val context = currentQuery.get() ?: return
        if (closed.value || context.cancelled.value || Thread.currentThread().isInterrupted || !context.isActive()) {
            throw CancellationException(QUERY_EXPIRED_MESSAGE)
        }
    }

    /**
     * 关闭执行器并中断正在执行的查询。
     *
     * 关闭后所有查询返回 [A11yQueryResult.Closed]。
     *
     * @author Joker.X
     */
    override fun close() {
        if (closed.compareAndSet(expect = false, update = true)) {
            executor.shutdownNow()
        }
    }

    /**
     * 查询上下文。
     *
     * @param isActive 通道有效性判定
     * @author Joker.X
     */
    private class QueryContext(val isActive: () -> Boolean) {

        /** 本次查询是否已被调用方作废。 */
        val cancelled = atomic(false)
    }

    companion object {

        /** 默认超时毫秒数。 */
        const val DEFAULT_TIMEOUT_MILLIS: Long = 1_000L

        /** 允许的最小超时毫秒数。 */
        const val MIN_TIMEOUT_MILLIS: Long = 1L

        /** 允许的最大超时毫秒数。 */
        const val MAX_TIMEOUT_MILLIS: Long = 3_000L

        /** 查询线程名称。 */
        private const val QUERY_THREAD_NAME = "defthand-a11y-query"

        /** 查询作废原因。 */
        private const val QUERY_EXPIRED_MESSAGE = "无障碍查询已作废"
    }
}
