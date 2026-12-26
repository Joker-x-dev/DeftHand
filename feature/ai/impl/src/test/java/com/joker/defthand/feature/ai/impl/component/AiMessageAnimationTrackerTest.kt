package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiAssistantBody
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiAssistantStatus
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** 实时追加、屏外回收与历史回填的入场动画边界。 */
class AiMessageAnimationTrackerTest {
    /** 实时用户消息。 */
    private val question = AiChatEntry.User("run-1-turn-0-user", "问题")

    /** 实时助手气泡。 */
    private val reply = AiChatEntry.Assistant(
        key = "run-1-turn-0-assistant",
        body = AiAssistantBody("回复", streaming = true, failed = false),
        thinking = null,
        tools = emptyList(),
        toolSummary = null,
        status = AiAssistantStatus(AiAssistantPhase.THINKING),
    )

    /** 返回页面时，仍在生成的消息也属于首次快照。 */
    @Test
    fun restoredSnapshotIsStatic() {
        val tracker = AiMessageAnimationTracker(listOf(question, reply))
        assertFalse(tracker.shouldAnimate(question.key))
        assertFalse(tracker.shouldAnimate(reply.key))
    }

    /** 切换会话只播放定位后可见的首屏，预取项和回滚项不能补播。 */
    @Test
    fun switchAnimatesOnlyFirstViewport() = runBlocking {
        val history = List(500) { question.copy(key = "history-b-$it-user", fromHistory = true) }
        val tracker = AiMessageAnimationTracker(history, switching = true)
        val visible = history[270].key
        val prefetch = history[269].key
        assertTrue(tracker.shouldAnimate(visible))
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            tracker.awaitEntrance(visible) { true }
        }
        assertFalse(pending.isCompleted)
        tracker.captureViewport(setOf(visible))
        Snapshot.sendApplyNotifications()
        assertTrue(pending.await())
        tracker.captureViewport(setOf(prefetch))
        assertFalse(tracker.awaitEntrance(prefetch) { true })
        assertFalse(tracker.awaitEntrance(visible) { false })
        assertFalse(tracker.shouldAnimate(visible))
        assertFalse(tracker.shouldAnimate(history.first().key))
    }

    /** 超过三百条的历史回填与首次上翻均不触发入场。 */
    @Test
    fun historyDoesNotAnimate() {
        val entries = List(500) { question.copy(key = "history-a-$it-user", fromHistory = true) }
        val tracker = AiMessageAnimationTracker(entries, previousSize = 0)
        assertFalse(tracker.sentQuestion)
        entries.asReversed().forEach { assertFalse(tracker.shouldAnimate(it.key)) }
    }

    /** 同批新增的问题与回复分别只播放一次。 */
    @Test
    fun appendedMessagesPlayOnce() {
        val tracker = AiMessageAnimationTracker(listOf(question, reply), previousSize = 0)
        assertTrue(tracker.sentQuestion)
        assertTrue(tracker.shouldAnimate(question.key))
        assertTrue(tracker.shouldAnimate(reply.key))
        assertFalse(tracker.shouldAnimate(reply.key))
    }

    /** 首帧预取后才进入视口的消息仍能播放入场动画。 */
    @Test
    fun delayedPlacementStillAnimates() = runBlocking {
        val tracker = AiMessageAnimationTracker(listOf(question), previousSize = 0)
        val visible = mutableStateOf(false)
        assertTrue(tracker.shouldAnimate(question.key))
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            tracker.awaitVisible { visible.value }
        }
        assertFalse(result.isCompleted)
        visible.value = true
        Snapshot.sendApplyNotifications()
        tracker.awaitPlacement { visible.value }
        assertTrue(result.await())
    }

    /** 自动定位完成时仍处于屏外的预取条目不补播。 */
    @Test
    fun prefetchedOffscreenItemRemainsStatic() = runBlocking {
        val tracker = AiMessageAnimationTracker(listOf(question, reply), previousSize = 0)
        assertTrue(tracker.shouldAnimate(question.key))
        tracker.awaitPlacement { true }
        assertFalse(tracker.awaitVisible { false })
        assertFalse(tracker.shouldAnimate(reply.key))
    }

    /** 新增回复在定位结束后未进入视口时不保留动画资格。 */
    @Test
    fun offscreenReplyExpires() {
        val tracker = AiMessageAnimationTracker(listOf(question, reply), previousSize = 1)
        assertFalse(tracker.sentQuestion)
        tracker.expire()
        assertFalse(tracker.shouldAnimate(reply.key))
    }

    /** 同一条回复的流式更新与删除轮次都不产生新增消息。 */
    @Test
    fun updatesAndRemovalAreStatic() {
        assertFalse(AiMessageAnimationTracker(listOf(question, reply), 2).shouldAnimate(reply.key))
        assertFalse(AiMessageAnimationTracker(listOf(question), 2).shouldAnimate(question.key))
    }
}
