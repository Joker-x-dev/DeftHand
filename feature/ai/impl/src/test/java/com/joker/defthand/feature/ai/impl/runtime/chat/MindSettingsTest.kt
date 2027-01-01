package com.joker.defthand.feature.ai.impl.runtime.chat

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.feature.ai.impl.model.MindDraft
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentNotificationEntry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** 感知范围、时间窗口和排除规则回归。 */
class MindSettingsTest {
    /** 单独编辑排除项不重置授权意愿，原样确认可重试授权。 */
    @Test
    fun permissionIntent() {
        val original = MindSettings(enabled = true, sources = true, excluded = emptySet())
        val draft = MindDraft(original, true, "org.example")
        assertTrue(draft.requiredPermissions(original, true).isEmpty())
        assertEquals(listOf(Capability.LISTENER, Capability.CALENDAR_READ),
            draft.copy(packages = "").requiredPermissions(original, true))
        assertEquals(listOf(Capability.NOTIFY),
            draft.copy(settings = original.copy(notify = true)).requiredPermissions(original, true))
    }

    /** 跨会话乱序输入与同毫秒边界分批后无遗漏。 */
    @Test
    fun batchBoundary() {
        val messages = (1L..45L).map { it to "$it" } + (20L to "并列")
        val first = MindSignals.batch(messages.reversed())
        assertEquals(21, first.size)
        val second = MindSignals.batch(messages.filter { it.first > first.last().first })
        val third = MindSignals.batch(messages.filter { it.first > second.last().first })
        assertEquals(messages.toSet(), (first + second + third).toSet())
    }

    /** 空行与重复包名合并，拒绝通配符和格式错误的包名。 */
    @Test
    fun parseExclusions() {
        assertEquals(6, MindSettings().excluded.size)
        assertEquals(setOf("android", "org.test"), MindSettings.packages(" android\norg.test\norg.test\n"))
        assertNull(MindSettings.packages("org.*"))
        assertNull(MindSettings.packages("com..test"))
        assertEquals(emptySet(), MindSettings.packages(""))
    }

    /** 只允许已授权时间窗口内的非排除来源。 */
    @Test
    fun filterChanges() {
        val active = MindSettings(enabled = true, sources = true, since = 100)
        val event = AgentNotificationEntry("org.calendar", "会议延期", "", 101)
        val incoming = listOf(event)
        assertTrue(MindSignals.changed(incoming, active, "app", 102))
        assertFalse(MindSignals.changed(incoming, active.copy(enabled = false), "app", 102))
        assertFalse(MindSignals.changed(incoming, active.copy(sources = false), "app", 102))
        assertFalse(MindSignals.changed(incoming, active.copy(excluded = setOf(event.packageName)), "app", 102))
        assertFalse(MindSignals.changed(incoming, active, event.packageName, 102))
        assertFalse(MindSignals.changed(incoming, active.copy(since = 101), "app", 102))
        assertFalse(MindSignals.changed(incoming, active, "app", 100))
        assertFalse(MindSignals.changed(listOf(event.copy(title = "普通消息")), active, "app", 102))
    }
}
