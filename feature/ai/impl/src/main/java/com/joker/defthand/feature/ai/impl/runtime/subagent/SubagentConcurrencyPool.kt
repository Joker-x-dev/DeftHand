package com.joker.defthand.feature.ai.impl.runtime.subagent

import java.util.ArrayDeque
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 子智能体公平排队并发池。
 *
 * 许可上限由调用方按当前设置提供并动态伸缩，超额调用进入先进先出队列而非直接失败；
 * 等待期间轮询取消状态，释放许可时唤醒队首等待者。
 */
internal class SubagentConcurrencyPool {

    /** 等待者队列。 */
    private val waiters = ArrayDeque<Waiter>()

    /** 当前已占用许可数。 */
    private var activeCount = 0

    /** 状态互斥锁。 */
    private val mutex = Mutex()

    /**
     * 获取一个并发许可。
     *
     * @param limitProvider 读取当前并发上限
     * @param isCancelled 是否已取消
     * @param onQueued 进入等待队列时回调
     * @return 许可句柄，关闭时归还名额
     * @throws CancellationException 等待或获准前已取消时
     */
    suspend fun acquire(
        limitProvider: () -> Int,
        isCancelled: () -> Boolean,
        onQueued: () -> Unit = {},
    ): Permit {
        var queued = false
        var waiter: Waiter? = null
        try {
            while (true) {
                // 消费者协程取消时立即退出等待，即使调用方未通过 isCancelled 上报。
                currentCoroutineContext().ensureActive()
                var acquired = false
                mutex.withLock {
                    if (isCancelled()) {
                        waiter?.let { target ->
                            waiters.remove(target)
                            wakeFirstLocked()
                        }
                        throw CancellationException("子智能体已取消")
                    }
                    val limit = limitProvider().coerceAtLeast(1)
                    // 已有等待者时新调用不能插队；只有队首等待者或空队列的新调用可占用名额。
                    val atFront = if (waiter == null) waiters.isEmpty() else waiters.peekFirst() === waiter
                    if (atFront && activeCount < limit) {
                        waiter?.let { target -> waiters.remove(target) }
                        activeCount += 1
                        acquired = true
                    } else if (waiter == null) {
                        waiter = Waiter().also { target -> waiters.addLast(target) }
                    } else if (waiter?.signal?.isCompleted == true) {
                        // 被唤醒后仍未获准时重置信号，避免持有已完成信号空转并阻塞同线程其它协程。
                        waiter?.signal = CompletableDeferred()
                    }
                }
                if (acquired) return Permit()
                if (!queued) {
                    queued = true
                    onQueued()
                }
                val current = waiter ?: continue
                if (current.signal.isCompleted) continue
                withTimeoutOrNull(POLL_MILLIS) { current.signal.await() }
            }
        } catch (cancel: CancellationException) {
            val current = waiter
            if (current != null) {
                mutex.withLock {
                    if (waiters.remove(current)) wakeFirstLocked()
                }
            }
            throw cancel
        }
    }

    /**
     * 读取当前已占用的许可数。
     *
     * @return 占用数
     */
    suspend fun activeCount(): Int = mutex.withLock { activeCount }

    /**
     * 在锁内唤醒队首等待者。
     */
    private fun wakeFirstLocked() {
        waiters.peekFirst()?.signal?.complete(Unit)
    }

    /**
     * 并发许可句柄。
     *
     * 重复关闭无副作用，关闭时归还名额并唤醒队首等待者。
     */
    inner class Permit : AutoCloseable {

        /** 是否已释放。 */
        private var released = false

        /** 释放并发名额。 */
        override fun close() {
            synchronized(this) {
                if (released) return
                released = true
            }
            runBlocking {
                mutex.withLock {
                    activeCount = (activeCount - 1).coerceAtLeast(0)
                    wakeFirstLocked()
                }
            }
        }
    }

    /** 等待者信号。 */
    private class Waiter {
        /** 释放通知，被唤醒复核仍未获准时可替换为新的等待信号。 */
        var signal: CompletableDeferred<Unit> = CompletableDeferred()
    }

    private companion object {

        /** 等待取消轮询间隔毫秒数。 */
        const val POLL_MILLIS = 150L
    }
}
