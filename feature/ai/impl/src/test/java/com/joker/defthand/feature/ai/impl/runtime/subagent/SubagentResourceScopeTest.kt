package com.joker.defthand.feature.ai.impl.runtime.subagent

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext
import org.junit.Test

/**
 * 子智能体资源作用域测试。
 *
 * 覆盖 GUI 工具全局互斥、浏览器会话共享名额、会话键隔离、关闭清理与取消中断等待。
 */
class SubagentResourceScopeTest {

    private suspend fun awaitCondition(message: String, condition: () -> Boolean) {
        withTimeout(3_000) {
            while (!condition()) yield()
        }
    }

    @Test
    fun `GUI 工具跨实例串行而只读查询并行`() = runBlocking {
        val first = SubagentResourceScope("scope", "parent", "a", { false })
        val second = SubagentResourceScope("scope", "parent", "b", { false })
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val firstJob = async {
            first.executeGuarded("tap", isGuiTool = true) {
                entered.complete(Unit)
                release.await()
                "first"
            }
        }
        withTimeout(3_000) { entered.await() }
        val secondEntered = CompletableDeferred<Unit>()
        val secondJob = async {
            second.executeGuarded("tap", isGuiTool = true) {
                secondEntered.complete(Unit)
                "second"
            }
        }
        delay(80)
        assertEquals(false, secondEntered.isCompleted)
        release.complete(Unit)
        assertEquals("first", withTimeout(3_000) { firstJob.await() })
        assertEquals("second", withTimeout(3_000) { secondJob.await() })
        first.close()
        second.close()
    }

    @Test
    fun `取消等待 GUI 互斥的调用迅速返回取消异常`() = runBlocking {
        val holder = SubagentResourceScope("scope", "parent", "holder", { false })
        val waiter = SubagentResourceScope("scope", "parent", "waiter", { false })
        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val holderJob = async {
            holder.executeGuarded("tap", isGuiTool = true) {
                held.complete(Unit)
                release.await()
                "held"
            }
        }
        withTimeout(3_000) { held.await() }
        val waiterJob = async {
            waiter.executeGuarded("tap", isGuiTool = true) { "waiter" }
        }
        delay(80)
        waiterJob.cancel()
        assertFailsWith<CancellationException> { withTimeout(2_000) { waiterJob.await() } }
        release.complete(Unit)
        assertEquals("held", withTimeout(3_000) { holderJob.await() })
        holder.close()
        waiter.close()
    }

    @Test
    fun `浏览器会话默认最多两个并发第三个等待名额释放`() = runBlocking {
        val blockers = (0 until 2).map { index ->
            SubagentResourceScope("scope", "parent", "blocker-$index", { false })
        }
        val entered = (0 until 2).map { CompletableDeferred<Unit>() }
        val release = CompletableDeferred<Unit>()
        val blockerJobs = blockers.mapIndexed { index, scope ->
            async {
                scope.executeGuarded("browser_use", isGuiTool = false) {
                    entered[index].complete(Unit)
                    release.await()
                    "done-$index"
                }
            }
        }
        entered.forEach { signal -> withTimeout(3_000) { signal.await() } }
        val third = SubagentResourceScope("scope", "parent", "third", { false })
        val thirdEntered = CompletableDeferred<Unit>()
        val thirdJob = async {
            third.executeGuarded("browser_use", isGuiTool = false) {
                thirdEntered.complete(Unit)
                "third"
            }
        }
        delay(100)
        assertEquals(false, thirdEntered.isCompleted)
        release.complete(Unit)
        blockerJobs.forEach { job -> withTimeout(3_000) { job.await() } }
        assertEquals("third", withTimeout(3_000) { thirdJob.await() })
        blockers.forEach { scope -> scope.close() }
        third.close()
    }

    @Test
    fun `浏览器会话按子实例隔离并在关闭时清理已使用会话`() = runBlocking {
        val first = SubagentResourceScope("scope", "parent", "a", { false })
        val second = SubagentResourceScope("scope", "parent", "b", { false })
        assertEquals("scope:subagent:a", first.browserKey)
        assertEquals("scope:subagent:b", second.browserKey)
        assertTrue(first.browserRunId != second.browserRunId)
        val closedKeys = mutableListOf<String>()
        val previous = SubagentResourceScope.BrowserCleanup.close
        SubagentResourceScope.BrowserCleanup.close = { key -> closedKeys += key }
        try {
            var attachedClosed = false
            first.attachCloseable { attachedClosed = true }
            first.close()
            assertTrue(attachedClosed)
            assertTrue(closedKeys.isEmpty())
            // 未使用浏览器的作用域关闭时不会触发会话清理。
            second.close()
            assertTrue(closedKeys.isEmpty())
        } finally {
            SubagentResourceScope.BrowserCleanup.close = previous
        }
        first.close()
    }

    @Test
    fun `标记使用浏览器后关闭作用域触发一次清理`() = runBlocking {
        val scope = SubagentResourceScope("scope", "parent", "a", { false })
        val closedKeys = mutableListOf<String>()
        val previous = SubagentResourceScope.BrowserCleanup.close
        SubagentResourceScope.BrowserCleanup.close = { key -> closedKeys += key }
        try {
            scope.markBrowserUsed()
            scope.close()
            scope.close()
            assertEquals(listOf("scope:subagent:a"), closedKeys)
        } finally {
            SubagentResourceScope.BrowserCleanup.close = previous
        }
    }

    @Test
    fun `子工具作用域协程上下文可读取当前实例`() = runBlocking {
        val scope = SubagentResourceScope("scope", "parent", "a", { false })
        var observed: SubagentResourceScope? = null
        withContext(SubagentToolScope(scope)) {
            observed = currentSubagentToolScope()
        }
        assertEquals(scope, observed)
        scope.close()
    }
}
