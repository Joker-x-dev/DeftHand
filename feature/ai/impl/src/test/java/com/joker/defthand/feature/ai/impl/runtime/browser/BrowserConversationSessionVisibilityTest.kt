package com.joker.defthand.feature.ai.impl.runtime.browser

import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 对话内网页与用户入口的会话可见性测试。
 *
 * Agent 在某个对话里打开网页后，用户从同一对话的入口进入浏览器必须读到同一个会话与同一个地址；
 * 其他对话与手动浏览会话互不可见。会话键与入口键都经 [AiBrowserSessionKeys.ofConversation] 解析，
 * 因此本测试同时覆盖「工具侧写入」与「界面侧读取」两侧的键一致性。
 *
 * @author Joker.X
 */
class BrowserConversationSessionVisibilityTest {

    @Test
    fun sameConversationEntrySeesAgentPage() {
        val store = store()
        val conversationId = "conv-1"
        // Agent 工具侧：按对话键写入页面地址。
        val agentPage = store.acquire(AiBrowserSessionKeys.ofConversation(conversationId))
        agentPage.url = AgentUrl
        // 界面侧（侧边栏 / 设置页）：同对话解析出同一个键。
        val entryKey = AiBrowserSessionKeys.ofConversation(conversationId)

        val entryPage = store.acquire(entryKey)

        assertSame(agentPage, entryPage)
        assertEquals(AgentUrl, store.peek(entryKey)?.url)
    }

    @Test
    fun otherConversationDoesNotSeeThePage() {
        val store = store()
        store.acquire(AiBrowserSessionKeys.ofConversation("conv-1")).url = AgentUrl

        val other = store.peek(AiBrowserSessionKeys.ofConversation("conv-2"))

        assertNull(other)
    }

    @Test
    fun manualEntryIsIsolatedFromConversationPage() {
        val store = store()
        store.acquire(AiBrowserSessionKeys.ofConversation("conv-1")).url = AgentUrl

        val manual = store.acquire(AiBrowserSessionKeys.ofConversation(null))

        assertEquals(AiBrowserSessionKeys.MANUAL, AiBrowserSessionKeys.ofConversation(null))
        assertNull(manual.url)
    }

    /**
     * 构造以假页面为条目的会话表。
     *
     * @return 会话表
     * @author Joker.X
     */
    private fun store(): BrowserSessionStore<FakeBrowserPage> = BrowserSessionStore(
        maxSessions = BrowserSessionRegistry.MAX_SESSIONS,
        idleTimeoutMillis = BrowserSessionRegistry.IDLE_TIMEOUT_MILLIS,
        create = { key -> FakeBrowserPage(key) },
        dispose = { page -> page.closed = true },
        lastActiveAt = { page -> page.activeAt },
        attached = { page -> page.attached },
    )

    /**
     * 假浏览器页面。
     *
     * @param key 归属会话键
     * @author Joker.X
     */
    private class FakeBrowserPage(val key: String) {

        var url: String? = null

        var activeAt: Long = System.currentTimeMillis()

        var attached: Boolean = false

        var closed: Boolean = false
    }

    private companion object {

        /** 测试用网页地址。 */
        const val AgentUrl = "https://example.com/agent"
    }
}
