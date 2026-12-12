package com.joker.defthand.feature.main.impl.component

import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 侧边栏浏览器入口的会话键测试。
 *
 * 侧边栏入口必须与 Agent 工具用同一套键规则：有活动对话时使用该对话标识，
 * 没有活动对话时回落到手动浏览会话，因此「同一个对话里 Agent 打开的网页」可以由侧边栏看到，
 * 而不会串到其他对话。
 *
 * @author Joker.X
 */
class AiSidebarBrowserEntryTest {

    @Test
    fun activeConversationUsesConversationKey() {
        assertEquals("conv-1", sidebarBrowserSessionKey("conv-1"))
        assertEquals("conv-1", sidebarBrowserSessionKey("  conv-1 "))
    }

    @Test
    fun missingConversationFallsBackToManualSession() {
        assertEquals(AiBrowserSessionKeys.MANUAL, sidebarBrowserSessionKey(null))
        assertEquals(AiBrowserSessionKeys.MANUAL, sidebarBrowserSessionKey(""))
        assertEquals(AiBrowserSessionKeys.MANUAL, sidebarBrowserSessionKey("   "))
    }

    @Test
    fun differentConversationsDoNotShareKey() {
        val first = sidebarBrowserSessionKey("conv-1")
        val second = sidebarBrowserSessionKey("conv-2")

        assertNotEquals(first, second)
        assertNotEquals(first, AiBrowserSessionKeys.MANUAL)
    }
}
