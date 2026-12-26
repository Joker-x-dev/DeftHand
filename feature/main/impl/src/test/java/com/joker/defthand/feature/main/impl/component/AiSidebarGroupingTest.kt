package com.joker.defthand.feature.main.impl.component

import com.joker.defthand.feature.ai.api.model.AiConversation
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧边抽屉会话分组逻辑测试。
 *
 * 覆盖置顶排序、时间桶边界、自然月倒序、未来时间归入今天与空列表场景。
 *
 * @author Joker.X
 */
class AiSidebarGroupingTest {

    /** 固定时区，避免测试结果依赖运行环境时区。 */
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    /**
     * 构造指定本地日期与小时的时间戳。
     *
     * @param year 年份
     * @param month 月份
     * @param day 日期
     * @param hour 小时，默认中午
     * @return 对应本地时间戳
     */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    /**
     * 构造会话样本。
     *
     * @param id 会话标识
     * @param updatedAt 更新时间
     * @param pinnedAt 置顶时间
     * @return 会话模型
     */
    private fun conversation(id: String, updatedAt: Long, pinnedAt: Long? = null): AiConversation =
        AiConversation(
            id = id,
            title = id,
            createdAt = updatedAt,
            updatedAt = updatedAt,
            pinnedAt = pinnedAt,
        )

    /**
     * 空列表不产生任何分组。
     */
    @Test
    fun emptyListReturnsNoGroups() {
        assertTrue(groupAiConversations(emptyList(), at(2025, 11, 15), zone).isEmpty())
    }

    /**
     * 置顶会话按置顶时间倒序、更新时间倒序排列，且不重复出现在时间分组。
     */
    @Test
    fun pinnedGroupSortedAndExcludedFromTimeGroups() {
        val pinnedOld = conversation("p-old", at(2025, 11, 15, 9), pinnedAt = at(2025, 11, 10))
        val pinnedEarly = conversation("p-early", at(2025, 11, 12), pinnedAt = at(2025, 11, 12))
        val pinnedLate = conversation("p-late", at(2025, 11, 14), pinnedAt = at(2025, 11, 12))
        val today = conversation("today", at(2025, 11, 15, 9))
        val groups = groupAiConversations(
            listOf(pinnedOld, pinnedEarly, pinnedLate, today),
            at(2025, 11, 15, 10),
            zone,
        )

        assertEquals(AiSidebarGroupKey.Pinned, groups[0].key)
        assertEquals(listOf("p-late", "p-early", "p-old"), groups[0].conversations.map { it.id })
        assertEquals(listOf(AiSidebarGroupKey.Time(AiSidebarTimeBucket.TODAY)), groups.drop(1).map { it.key })
        assertEquals(listOf("today"), groups[1].conversations.map { it.id })
    }

    /**
     * 未置顶会话按自然日差值落入对应时间桶，超过 30 天按自然月分组。
     */
    @Test
    fun unpinnedConversationsSplitIntoTimeBucketsAndMonths() {
        val future = conversation("future", at(2025, 11, 20))
        val today = conversation("today", at(2025, 11, 15, 9))
        val yesterday = conversation("yesterday", at(2025, 11, 14, 23))
        val last7 = conversation("last7", at(2025, 11, 8, 12))
        val day8 = conversation("day8", at(2025, 11, 7, 12))
        val day30 = conversation("day30", at(2025, 10, 16, 12))
        val day31 = conversation("day31", at(2025, 10, 15, 12))
        val september = conversation("sep", at(2025, 9, 20))

        val groups = groupAiConversations(
            listOf(september, day31, day30, day8, last7, yesterday, today, future),
            at(2025, 11, 15, 10),
            zone,
        )

        assertEquals(
            listOf(
                AiSidebarGroupKey.Time(AiSidebarTimeBucket.TODAY),
                AiSidebarGroupKey.Time(AiSidebarTimeBucket.YESTERDAY),
                AiSidebarGroupKey.Time(AiSidebarTimeBucket.LAST_7_DAYS),
                AiSidebarGroupKey.Time(AiSidebarTimeBucket.LAST_30_DAYS),
                AiSidebarGroupKey.Month(2025, 10),
                AiSidebarGroupKey.Month(2025, 9),
            ),
            groups.map { it.key },
        )
        assertEquals(listOf("future", "today"), groups[0].conversations.map { it.id })
        assertEquals(listOf("yesterday"), groups[1].conversations.map { it.id })
        assertEquals(listOf("last7"), groups[2].conversations.map { it.id })
        assertEquals(listOf("day8", "day30"), groups[3].conversations.map { it.id })
        assertEquals(listOf("day31"), groups[4].conversations.map { it.id })
        assertEquals(listOf("sep"), groups[5].conversations.map { it.id })
    }

    /**
     * 跨月边界按本地时区自然日计算，不因 UTC 日期偏移落入错误分组。
     */
    @Test
    fun groupingUsesLocalTimeZoneDayBoundary() {
        // 本地时间 11 月 15 日 00:30，UTC 仍为 11 月 14 日。
        val earlyMorning = at(2025, 11, 15, 0).plus(30 * 60_000L)
        val justBeforeMidnight = conversation("late-yesterday", at(2025, 11, 14, 23) + 50 * 60_000L)
        val groups = groupAiConversations(
            listOf(justBeforeMidnight),
            earlyMorning,
            zone,
        )
        assertEquals(
            listOf(AiSidebarGroupKey.Time(AiSidebarTimeBucket.YESTERDAY)),
            groups.map { it.key },
        )
    }
}
