package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.foundation.util.log.AppLogger
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore

/**
 * 单个子智能体激活周期的资源作用域。
 *
 * 离屏浏览器按需绑定独立的会话键，子任务结束时请求销毁回收；屏幕 GUI 工具与浏览器并发由
 * 全局闸门串行化或限流，避免多个并发子任务同时抢占前台控制权与主线程、Chromium 内存。
 *
 * @param parentBrowserKey 父会话的浏览器作用域键
 * @param parentRunId 父运行标识
 * @param subagentId 子智能体标识
 * @param isCancelled 当前子任务是否已取消
 */
internal class SubagentResourceScope(
    parentBrowserKey: String,
    parentRunId: String,
    private val subagentId: String,
    private val isCancelled: () -> Boolean,
) : AutoCloseable {

    /** 子智能体专属浏览器会话键。 */
    val browserKey: String = parentBrowserKey + ":subagent:" + subagentId

    /** 子智能体专属浏览器运行标识。 */
    val browserRunId: String = parentRunId + ":" + subagentId

    /** 作用域是否已关闭。 */
    private val closed = AtomicBoolean(false)

    /** 是否已实际创建过离屏浏览器会话。 */
    private val browserUsed = AtomicBoolean(false)

    /** 绑定在作用域上的可关闭资源。 */
    private val closeables = mutableListOf<AutoCloseable>()

    /**
     * 绑定一个随子智能体结束而关闭的资源。
     *
     * @param resource 可关闭资源
     */
    fun attachCloseable(resource: AutoCloseable) {
        if (closed.get()) {
            closeQuietly(resource)
            return
        }
        synchronized(closeables) {
            if (closed.get()) {
                closeQuietly(resource)
            } else {
                closeables += resource
            }
        }
    }

    /**
     * 记录子智能体已请求专属浏览器会话。
     *
     * @return 专属浏览器会话键
     */
    fun markBrowserUsed(): String {
        browserUsed.set(true)
        return browserKey
    }

    /**
     * 在资源闸门内执行一次子智能体工具调用。
     *
     * GUI 工具在全局互斥下执行；浏览器调用受并发信号量约束并在等待期间响应取消。
     *
     * @param toolName 工具名
     * @param isGuiTool 是否占用屏幕 GUI 控制权
     * @param delegate 实际工具执行入口
     * @return 工具执行结果
     */
    suspend fun <T> executeGuarded(
        toolName: String,
        isGuiTool: Boolean,
        delegate: suspend () -> T,
    ): T {
        throwIfInactive()
        if (isGuiTool) {
            return acquireMutex(GUI_MUTEX) { delegate() }
        }
        if (toolName == BROWSER_TOOL) {
            return acquireBrowserPermit(BROWSER_SEMAPHORE) { delegate() }
        }
        return delegate()
    }

    /**
     * 等待资源闸门时轮询取消状态。
     *
     * @param mutex GUI 互斥锁
     * @param block 获得资源后的执行块
     */
    private suspend fun <T> acquireMutex(
        mutex: Mutex,
        block: suspend () -> T,
    ): T {
        while (true) {
            throwIfInactive()
            val locked = mutex.tryLock()
            if (locked) {
                try {
                    return block()
                } finally {
                    mutex.unlock()
                }
            }
            // 短暂等待后重新检查取消状态与所有权，保证停止请求及时生效。
            delay(ACQUIRE_POLL_MILLIS)
        }
    }

    /**
     * 等待浏览器信号量时轮询取消状态。
     *
     * @param semaphore 浏览器并发信号量
     * @param block 获得许可后的执行块
     */
    private suspend fun <T> acquireBrowserPermit(
        semaphore: Semaphore,
        block: suspend () -> T,
    ): T {
        var acquired = false
        try {
            while (!acquired) {
                throwIfInactive()
                acquired = semaphore.tryAcquire()
                if (!acquired) {
                    delay(ACQUIRE_POLL_MILLIS)
                }
            }
            return block()
        } finally {
            if (acquired) semaphore.release()
        }
    }

    /** 检查作用域与子任务是否仍可执行。 */
    private fun throwIfInactive() {
        if (closed.get() || isCancelled()) throw CancellationException("子智能体已取消")
    }

    /** 关闭作用域并释放全部绑定资源与专属浏览器会话。 */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val toClose = synchronized(closeables) {
            closeables.toList().also { closeables.clear() }
        }
        toClose.forEach(::closeQuietly)
        if (browserUsed.get()) {
            runCatching { BrowserCleanup.close(browserKey) }
                .onFailure { error -> AppLogger.d("子智能体浏览器会话回收失败", error.javaClass.simpleName) }
        }
    }

    /**
     * 安静关闭单个资源。
     *
     * @param resource 可关闭资源
     */
    private fun closeQuietly(resource: AutoCloseable) {
        runCatching { resource.close() }
            .onFailure { error -> AppLogger.d("子智能体资源关闭失败", error.javaClass.simpleName) }
    }

    /**
     * 资源回收回调，由浏览器运行层注入实际关闭动作。
     */
    internal object BrowserCleanup {
        /** 关闭指定浏览器会话键的当前动作。 */
        @Volatile
        var close: (String) -> Unit = {}
    }

    private companion object {
        /** 子智能体调用浏览器工具的名称。 */
        const val BROWSER_TOOL = "browser_use"

        /** 等待 GUI 互斥的轮询间隔毫秒数。 */
        const val ACQUIRE_POLL_MILLIS = 150L

        /** 子智能体之间串行共享屏幕 GUI 的互斥锁。 */
        val GUI_MUTEX = Mutex()

        /** 限制并发子智能体浏览器上限的信号量。 */
        val BROWSER_SEMAPHORE = Semaphore(permits = MAX_CONCURRENT_SUBAGENT_BROWSERS, acquiredPermits = 0)

        /** 并发离屏浏览器上限。 */
        const val MAX_CONCURRENT_SUBAGENT_BROWSERS = 2
    }
}
