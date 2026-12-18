package com.joker.defthand.feature.ai.impl.runtime.subagent

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Test

/**
 * 子智能体并发池测试。
 *
 * 覆盖沿用许可的并发上限、先进先出排队、取消等待者、重复释放安全与动态上限调整。
 */
class SubagentConcurrencyPoolTest {

    private suspend fun awaitCondition(message: String, condition: () -> Boolean) {
        withTimeout(3_000) {
            while (!condition()) yield()
        }
    }

    @Test
    fun `超过上限的请求按到达顺序排队并在释放后获准`() = runBlocking {
        val pool = SubagentConcurrencyPool()
        var limit = 1
        val events = mutableListOf<String>()
        val first = pool.acquire({ limit }, { false }) { error("不应排队") }
        val second = async { pool.acquire({ limit }, { false }) { events += "queued-second" } }
        val third = async { pool.acquire({ limit }, { false }) { events += "queued-third" } }
        awaitCondition("两个等待者都已入队") { events.size == 2 }
        assertEquals(listOf("queued-second", "queued-third"), events.toList())
        first.close()
        val secondPermit = withTimeout(3_000) { second.await() }
        assertEquals(1, pool.activeCount())
        // 首个释放后排在第二位的请求先获得许可，第三个仍等待。
        delay(50)
        assertFalse(third.isCompleted)
        secondPermit.close()
        val thirdPermit = withTimeout(3_000) { third.await() }
        thirdPermit.close()
        assertEquals(0, pool.activeCount())
    }

    @Test
    fun `重复释放同一许可不会多唤醒等待者或减少已用名额`() = runBlocking {
        val pool = SubagentConcurrencyPool()
        val first = pool.acquire({ 1 }, { false }) {}
        val second = async { pool.acquire({ 1 }, { false }) {} }
        delay(50)
        assertEquals(1, pool.activeCount())
        first.close()
        first.close()
        first.close()
        val permit = withTimeout(3_000) { second.await() }
        assertEquals(1, pool.activeCount())
        permit.close()
        assertEquals(0, pool.activeCount())
    }

    @Test
    fun `等待者取消时不会占用名额且剩余等待者继续获准`() = runBlocking {
        val pool = SubagentConcurrencyPool()
        val first = pool.acquire({ 1 }, { false }) {}
        val cancelled = async {
            pool.acquire({ 1 }, { false }) {}
        }
        val queued = CompletableDeferred<Unit>()
        val next = async {
            pool.acquire({ 1 }, { false }) { queued.complete(Unit) }
        }
        delay(80)
        assertEquals(1, pool.activeCount())
        cancelled.cancel()
        assertFailsWith<CancellationException> { cancelled.await() }
        first.close()
        val nextPermit = withTimeout(3_000) { next.await() }
        assertTrue(queued.isCompleted)
        nextPermit.close()
        assertEquals(0, pool.activeCount())
    }

    @Test
    fun `上限在等待期间变化时立即重新评估`() = runBlocking {
        val pool = SubagentConcurrencyPool()
        var limit = 1
        val first = pool.acquire({ limit }, { false }) {}
        val second = async { pool.acquire({ limit }, { false }) {} }
        delay(50)
        assertFalse(second.isCompleted)
        limit = 2
        val secondPermit = withTimeout(3_000) { second.await() }
        assertEquals(2, pool.activeCount())
        first.close()
        secondPermit.close()
        assertEquals(0, pool.activeCount())
    }

    @Test
    fun `已取消消费者不会获得许可`() = runBlocking {
        val pool = SubagentConcurrencyPool()
        val outcome = async {
            try {
                pool.acquire({ 4 }, { true }) {}
                "acquired"
            } catch (cancel: CancellationException) {
                "cancelled"
            }
        }
        assertEquals("cancelled", withTimeout(3_000) { outcome.await() })
        assertEquals(0, pool.activeCount())
    }
}
