package com.joker.defthand.feature.ai.impl.viewmodel

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** 会话阅读位置的隔离和失效规则。 */
class AiChatReadingPositionsTest {
    /** 返回同一页面保留展示记录，重启后由新的 ViewModel 提供首次入场机会。 */
    @Test
    fun firstPresentationResetsOnlyForNewOwner() {
        val positions = AiChatReadingPositions()
        assertFalse(positions.hasPresentedMessages)
        positions.markPresented()
        positions.save("a", null)
        assertTrue(positions.hasPresentedMessages)
        assertFalse(AiChatReadingPositions().hasPresentedMessages)
    }

    /** 切换会话保留像素偏移，贴底后取消旧锚点。 */
    @Test
    fun restorePerConversation() {
        val positions = AiChatReadingPositions()
        val anchor = AiChatReadingPositions.Position(5, 87)
        positions.save("a", anchor)
        assertNull(positions.restore("b", 10))
        assertEquals(anchor, positions.restore("a", 10))
        positions.save("a", null)
        assertNull(positions.restore("a", 10))
    }

    /** 删除历史导致的越界位置与无会话状态不参与恢复。 */
    @Test
    fun ignoreInvalidPositions() {
        val positions = AiChatReadingPositions()
        val anchor = AiChatReadingPositions.Position(8, 12)
        positions.save("a", anchor)
        positions.save(null, anchor)
        assertNull(positions.restore("a", 8))
        assertNull(positions.restore(null, 10))
    }
}
