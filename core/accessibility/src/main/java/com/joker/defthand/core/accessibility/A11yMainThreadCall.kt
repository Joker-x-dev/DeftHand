package com.joker.defthand.core.accessibility

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 主线程调用结果。
 *
 * 超时返回时动作可能已开始，也可能尚未开始；两种情况的处理方式不同，
 * 因此结果保留「未开始」与「结果未知」两个独立状态。
 *
 * @param T 动作结果类型
 * @author Joker.X
 */
sealed interface A11yMainThreadCallResult<out T> {

    /**
     * 动作已在主线程执行完成。
     *
     * @param value 动作返回值
     * @author Joker.X
     */
    data class Completed<T>(val value: T) : A11yMainThreadCallResult<T>

    /** 动作尚未开始，调用方可以安全重试。 */
    data object NotStarted : A11yMainThreadCallResult<Nothing>

    /** 动作可能产生副作用，调用方不得重放，需要重新观察界面。 */
    data object OutcomeUnknown : A11yMainThreadCallResult<Nothing>
}

/**
 * 无障碍主线程调用入口。
 *
 * 无障碍动作要求在主线程执行，而调用方通常位于后台；本入口集中处理线程切换、超时与迟到执行，
 * 调用方只面向 [A11yMainThreadCallResult] 决定是否重试。
 *
 * @author Joker.X
 */
object A11yMainThreadCall {

    /**
     * 在主线程执行一次无障碍动作。
     *
     * 主线程调用直接执行，避免同步等待自身造成死锁；后台调用通过主线程队列执行，
     * 超时后由 [MainThreadCallGate] 阻止迟到动作开始。
     *
     * @param T 动作结果类型
     * @param timeoutMillis 等待毫秒数，超出 [MIN_TIMEOUT_MILLIS]..[MAX_TIMEOUT_MILLIS] 时按边界取值
     * @param block 主线程执行的动作
     * @return 调用结果
     * @author Joker.X
     */
    suspend fun <T> call(
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        block: () -> T,
    ): A11yMainThreadCallResult<T> {
        if (A11yMainThread.isMainThread) {
            return try {
                A11yMainThreadCallResult.Completed(block())
            } catch (_: Throwable) {
                // 主线程直接执行时框架抛错无法证明副作用未发生
                A11yMainThreadCallResult.OutcomeUnknown
            }
        }
        val gate = MainThreadCallGate()
        val deferred = CompletableDeferred<A11yMainThreadCallResult<T>>()
        val posted = Handler(Looper.getMainLooper()).post {
            if (!gate.tryStart()) {
                deferred.complete(A11yMainThreadCallResult.NotStarted)
                return@post
            }
            try {
                deferred.complete(A11yMainThreadCallResult.Completed(block()))
            } catch (_: Throwable) {
                deferred.complete(A11yMainThreadCallResult.OutcomeUnknown)
            } finally {
                gate.finish()
            }
        }
        if (!posted) {
            gate.cancelIfPending()
            return A11yMainThreadCallResult.NotStarted
        }
        val outcome = withTimeoutOrNull(timeoutMillis.coerceIn(MIN_TIMEOUT_MILLIS, MAX_TIMEOUT_MILLIS)) {
            deferred.await()
        }
        if (outcome != null) return outcome
        // 超时与完成同时发生时优先采用已产生的结果
        if (deferred.isCompleted) return deferred.getCompleted()
        return if (gate.cancelIfPending()) {
            A11yMainThreadCallResult.NotStarted
        } else {
            A11yMainThreadCallResult.OutcomeUnknown
        }
    }

    /** 默认等待毫秒数。 */
    const val DEFAULT_TIMEOUT_MILLIS: Long = 2_000L

    /** 允许的最小等待毫秒数。 */
    const val MIN_TIMEOUT_MILLIS: Long = 1L

    /** 允许的最大等待毫秒数。 */
    const val MAX_TIMEOUT_MILLIS: Long = 5_000L
}

/**
 * 主线程判定。
 *
 * Looper 不可用时按非主线程处理，避免无障碍查询入口在缺少主线程环境时直接失败。
 *
 * @author Joker.X
 */
internal object A11yMainThread {

    /** 当前线程是否为主线程。 */
    val isMainThread: Boolean
        get() {
            val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull() ?: return false
            return runCatching { Looper.myLooper() == mainLooper }.getOrDefault(false)
        }
}
