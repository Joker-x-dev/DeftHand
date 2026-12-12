package com.joker.defthand.feature.ai.impl.component

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 消息进场动画记录测试。
 *
 * 动画只在消息首次出现时播放；滚动回收后重新组合不应再播，
 * 否则上下滑动会反复触发，观感很跳。
 *
 * @author Joker.X
 */
class AiMessageAnimationTrackerTest {

    /** 同一条消息首次播放、之后不再播放。 */
    @Test
    fun `同一条消息只播放一次`() {
        val tracker = AiMessageAnimationTracker()
        assertTrue(tracker.shouldAnimate("msg-1"))
        assertFalse(tracker.shouldAnimate("msg-1"))
        assertFalse(tracker.shouldAnimate("msg-1"))
    }

    /** 不同消息各自播放，互不影响。 */
    @Test
    fun `不同消息各自播放`() {
        val tracker = AiMessageAnimationTracker()
        assertTrue(tracker.shouldAnimate("msg-1"))
        assertTrue(tracker.shouldAnimate("msg-2"))
        assertFalse(tracker.shouldAnimate("msg-1"))
    }

    /** 超出记忆上限后淘汰最早的记录，旧消息滚动回来会重新播放。 */
    @Test
    fun `超出上限淘汰最早记录`() {
        val tracker = AiMessageAnimationTracker(limit = 2)
        assertTrue(tracker.shouldAnimate("msg-1"))
        assertTrue(tracker.shouldAnimate("msg-2"))
        assertTrue(tracker.shouldAnimate("msg-3"))
        // msg-1 已被淘汰，重新出现视为新消息。
        assertTrue(tracker.shouldAnimate("msg-1"))
        assertFalse(tracker.shouldAnimate("msg-3"))
    }
}
