package com.joker.defthand.core.accessibility

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 无障碍查询执行器测试。
 *
 * 覆盖查询结果状态、并发拒绝、超时作废与关闭行为；执行器只依赖 JDK 线程设施，
 * 不依赖 Android 框架即可验证。
 *
 * @author Joker.X
 */
class A11yQueryExecutorTest {

    /** 查询完成时返回结果。 */
    @Test
    fun `查询完成时返回结果`() {
        val executor = A11yQueryExecutor()
        try {
            assertEquals(A11yQueryResult.Completed(7), executor.query { 7 })
        } finally {
            executor.close()
        }
    }

    /** 查询体抛出异常时返回失败。 */
    @Test
    fun `查询体异常时返回失败`() {
        val executor = A11yQueryExecutor()
        val error = IllegalStateException("查询失败")
        try {
            val result = executor.query<Int> { throw error }
            assertIs<A11yQueryResult.Failed>(result)
            assertEquals(error, result.error)
        } finally {
            executor.close()
        }
    }

    /** 已有查询执行时拒绝并发查询，且首个查询结束后恢复可用。 */
    @Test
    fun `已有查询执行时拒绝并发查询`() {
        val executor = A11yQueryExecutor()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val first = AtomicReference<A11yQueryResult<Int>>()
        val worker = Thread {
            first.set(
                executor.query(timeoutMillis = 2_000L) {
                    started.countDown()
                    release.await()
                    1
                },
            )
        }
        worker.start()
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS))
            assertEquals(A11yQueryResult.Busy, executor.query(timeoutMillis = 200L) { 2 })
        } finally {
            release.countDown()
        }
        worker.join(2_000L)
        try {
            assertEquals(A11yQueryResult.Completed(1), first.get())
            assertEquals(A11yQueryResult.Completed(3), executor.query { 3 })
        } finally {
            executor.close()
        }
    }

    /** 查询超时后返回超时，查询体在检查点退出并释放占用。 */
    @Test
    fun `查询超时后返回超时并释放占用`() {
        val executor = A11yQueryExecutor()
        val exited = CountDownLatch(1)
        try {
            val result = executor.query(timeoutMillis = 50L) {
                try {
                    var index = 0
                    while (index < 1_000) {
                        executor.ensureActive()
                        Thread.sleep(2L)
                        index++
                    }
                } finally {
                    exited.countDown()
                }
            }
            assertEquals(A11yQueryResult.TimedOut, result)
            assertTrue(exited.await(2, TimeUnit.SECONDS))
            assertTrue(waitUntilIdle(executor))
        } finally {
            executor.close()
        }
    }

    /** 有效性判定失败时查询体不执行，结果按超时上报。 */
    @Test
    fun `查询有效性失效时返回超时`() {
        val executor = A11yQueryExecutor()
        val executed = AtomicBoolean(false)
        try {
            val result = executor.query(isActive = { false }) {
                executed.set(true)
                1
            }
            assertEquals(A11yQueryResult.TimedOut, result)
            assertFalse(executed.get())
        } finally {
            executor.close()
        }
    }

    /** 关闭后拒绝查询。 */
    @Test
    fun `关闭后拒绝查询`() {
        val executor = A11yQueryExecutor()
        executor.close()
        assertTrue(executor.isClosed)
        assertEquals(A11yQueryResult.Closed, executor.query { 1 })
    }

    /**
     * 等待执行器空闲。
     *
     * @param executor 查询执行器
     * @param timeoutMillis 等待上限毫秒数
     * @return 执行器空闲时为 true
     * @author Joker.X
     */
    private fun waitUntilIdle(executor: A11yQueryExecutor, timeoutMillis: Long = 2_000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (!executor.isBusy) return true
            Thread.sleep(5L)
        }
        return !executor.isBusy
    }
}
