package com.joker.defthand.feature.ai.impl.runtime.browser

import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import com.joker.defthand.feature.ai.api.state.AiConversationState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 浏览器会话键规则测试。
 *
 * 确认对话使用自身标识作为键，没有落库的对话回落到手动浏览会话，并确认手动会话键稳定。
 *
 * @author Joker.X
 */
class AiBrowserSessionKeysTest {

    @Test
    fun conversationUsesItsOwnId() {
        assertEquals("conv-1", AiBrowserSessionKeys.ofConversation("conv-1"))
        assertEquals("conv-1", AiBrowserSessionKeys.ofConversation("  conv-1  "))
    }

    @Test
    fun missingConversationFallsBackToManual() {
        assertEquals(AiBrowserSessionKeys.MANUAL, AiBrowserSessionKeys.ofConversation(null))
        assertEquals(AiBrowserSessionKeys.MANUAL, AiBrowserSessionKeys.ofConversation("   "))
    }

    @Test
    fun manualKeyDiffersFromConversationKeys() {
        assertEquals("browser:manual", AiBrowserSessionKeys.MANUAL)
        assertEquals(AiBrowserSessionKeys.MANUAL, BrowserSessionRegistry.MANUAL_SESSION_KEY)
    }

    @Test
    fun entryAndRunUseSameConversationKey() {
        AiConversationState.selectConversation("conv-42")
        BrowserRunSession.begin("conv-42")

        // 入口读取当前对话标识，运行期发布同一标识：两边解析出的键必须一致。
        val entryKey = AiBrowserSessionKeys.ofConversation(AiConversationState.currentConversationId.value)

        assertEquals("conv-42", entryKey)
        assertEquals(BrowserRunSession.current(), entryKey)
        BrowserRunSession.end()
    }
}
