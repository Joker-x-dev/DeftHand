package com.joker.defthand.feature.ai.impl.runtime.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 浏览器会话键到页面的复用与回收测试。
 *
 * 覆盖同一对话内多次操作复用同一页面、不同对话与手动浏览互不共享、容量与空闲回收，
 * 以及挂载中的页面不被淘汰。
 *
 * @author Joker.X
 */
class BrowserSessionStoreTest {

    @Test
    fun sameConversationReusesSamePage() {
        val store = store()

        val first = store.acquire("conv-1")
        val second = store.acquire("conv-1")

        assertSame(first, second)
        assertEquals(1, store.size)
    }

    @Test
    fun sameConversationKeepsSamePageUrl() {
        val store = store()

        // Agent 在同一对话内打开网页后，用户从该对话入口读取到的是同一页面与同一地址。
        val openedByAgent = store.acquire("conv-1")
        openedByAgent.url = "https://example.com/article"
        val entry = store.acquire("conv-1")

        assertSame(openedByAgent, entry)
        assertEquals("https://example.com/article", entry.url)
    }

    @Test
    fun differentConversationUsesSeparatePage() {
        val store = store()

        val conversation = store.acquire("conv-1")
        val manual = store.acquire(BrowserSessionRegistry.MANUAL_SESSION_KEY)

        assertNotSame(conversation, manual)
        assertEquals(2, store.size)
    }

    @Test
    fun blankKeyFallsBackToManualSession() {
        val store = store()

        val blank = store.acquire("  ")
        val manual = store.acquire(BrowserSessionRegistry.MANUAL_SESSION_KEY)

        assertSame(manual, blank)
        assertEquals(1, store.size)
    }

    @Test
    fun idlePageIsReleasedOnlyAfterTimeout() {
        val store = store(idleTimeoutMillis = 1_000L, now = 10_000L)
        store.acquire("conv-1")

        assertEquals(0, store.releaseIdle(now = 10_500L))
        assertEquals(1, store.size)

        assertEquals(1, store.releaseIdle(now = 12_000L))
        assertEquals(0, store.size)
    }

    @Test
    fun attachedPageIsNeverReleased() {
        val store = store(idleTimeoutMillis = 1_000L, now = 10_000L)
        val page = store.acquire("conv-1")
        page.attached = true

        assertEquals(0, store.releaseIdle(now = 60_000L))
        assertSame(page, store.peek("conv-1"))
    }

    @Test
    fun capacityEvictsLeastRecentlyUsedUnattachedPage() {
        val store = store(maxSessions = 2, now = 10_000L)
        val first = store.acquire("conv-1")
        // 第一个会话最后使用时间更早，应被优先淘汰。
        first.activeAt = 1_000L
        val second = store.acquire("conv-2")
        second.activeAt = 2_000L

        store.acquire("conv-3")

        assertEquals(2, store.size)
        assertNull(store.peek("conv-1"))
        assertSame(second, store.peek("conv-2"))
    }

    @Test
    fun closeRemovesAndDisposesPage() {
        val store = store()
        val page = store.acquire("conv-1")

        val removed = store.remove("conv-1")

        assertSame(page, removed)
        assertEquals(true, page.closed)
        assertEquals(0, store.size)
    }

    /**
     * 构造会话表。
     *
     * @param maxSessions 会话上限
     * @param idleTimeoutMillis 空闲阈值
     * @param now 当前时间
     * @return 以假页面为条目的会话表
     * @author Joker.X
     */
    private fun store(
        maxSessions: Int = BrowserSessionRegistry.MAX_SESSIONS,
        idleTimeoutMillis: Long = BrowserSessionRegistry.IDLE_TIMEOUT_MILLIS,
        now: Long = 10_000L,
    ): BrowserSessionStore<FakePage> = BrowserSessionStore(
        maxSessions = maxSessions,
        idleTimeoutMillis = idleTimeoutMillis,
        create = { key -> FakePage(key, activeAt = now) },
        dispose = { page -> page.closed = true },
        lastActiveAt = { page -> page.activeAt },
        attached = { page -> page.attached },
        touch = { page -> page.activeAt = now },
    )

    /**
     * 假页面。
     *
     * @param key 归属会话键
     * @param activeAt 最后使用时间
     * @author Joker.X
     */
    private class FakePage(val key: String, var activeAt: Long) {

        var attached: Boolean = false

        var closed: Boolean = false

        /** 页面地址，用于验证同一会话读取到同一 URL。 */
        var url: String = ""
    }
}
