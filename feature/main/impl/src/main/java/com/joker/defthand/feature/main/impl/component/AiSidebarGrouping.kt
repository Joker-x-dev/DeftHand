package com.joker.defthand.feature.main.impl.component

import com.joker.defthand.feature.ai.api.model.AiConversation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * 侧边抽屉时间分组的固定桶。
 *
 * 置顶会话不参与时间分桶，更早的会话按自然月分组。
 *
 * @author Joker.X
 */
enum class AiSidebarTimeBucket {
    /** 今天更新的会话。 */
    TODAY,

    /** 昨天更新的会话。 */
    YESTERDAY,

    /** 2 至 7 天前更新的会话。 */
    LAST_7_DAYS,

    /** 8 至 30 天前更新的会话。 */
    LAST_30_DAYS,
}

/**
 * 侧边抽屉会话分组标识。
 *
 * 分组标识同时作为懒加载条目的稳定键来源，不使用分组标题文本。
 *
 * @author Joker.X
 */
sealed interface AiSidebarGroupKey {
    /** 用于懒加载条目稳定键的标识。 */
    val stableKey: String

    /** 置顶分组。 */
    data object Pinned : AiSidebarGroupKey {
        override val stableKey: String = "pinned"
    }

    /**
     * 固定时间桶分组。
     *
     * @param bucket 时间桶
     * @author Joker.X
     */
    data class Time(val bucket: AiSidebarTimeBucket) : AiSidebarGroupKey {
        override val stableKey: String = "time-" + bucket.name
    }

    /**
     * 更早会话的自然月分组。
     *
     * @param year 年份
     * @param month 月份，取值 1 至 12
     * @author Joker.X
     */
    data class Month(val year: Int, val month: Int) : AiSidebarGroupKey {
        override val stableKey: String = "month-" + year + "-" + month
    }
}

/**
 * 侧边抽屉的一个会话分组。
 *
 * @property key 分组标识
 * @property conversations 组内会话，按展示顺序排列
 * @author Joker.X
 */
data class AiSidebarGroup(
    val key: AiSidebarGroupKey,
    val conversations: List<AiConversation>,
)

/**
 * 将会话列表划分为置顶分组与时间分组。
 *
 * 置顶会话单独成组并按置顶时间倒序、更新时间倒序排列，不重复出现在时间分组；
 * 未置顶会话按更新时间倒序，并按本地时区的自然日差值落入今天、昨天、过去 7 天、
 * 过去 30 天或更早的自然月分组，月份倒序排列。空分组不输出。
 *
 * @param conversations 会话列表
 * @param nowMillis 当前时间戳，用于计算自然日差值
 * @param zone 计算自然日与自然月使用的时区
 * @return 按展示顺序排列的非空分组列表
 * @author Joker.X
 */
fun groupAiConversations(
    conversations: List<AiConversation>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<AiSidebarGroup> {
    if (conversations.isEmpty()) return emptyList()

    val pinned = conversations
        .filter { it.pinnedAt != null }
        .sortedWith(
            compareByDescending<AiConversation> { it.pinnedAt }
                .thenByDescending { it.updatedAt },
        )
    val unpinned = conversations
        .filter { it.pinnedAt == null }
        .sortedByDescending { it.updatedAt }

    val groups = ArrayList<AiSidebarGroup>()
    if (pinned.isNotEmpty()) {
        groups += AiSidebarGroup(AiSidebarGroupKey.Pinned, pinned)
    }

    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val buckets = LinkedHashMap<AiSidebarGroupKey, MutableList<AiConversation>>()
    unpinned.forEach { conversation ->
        val date = Instant.ofEpochMilli(conversation.updatedAt).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(date, today)
        val key: AiSidebarGroupKey = when {
            days <= 0L -> AiSidebarGroupKey.Time(AiSidebarTimeBucket.TODAY)
            days == 1L -> AiSidebarGroupKey.Time(AiSidebarTimeBucket.YESTERDAY)
            days <= 7L -> AiSidebarGroupKey.Time(AiSidebarTimeBucket.LAST_7_DAYS)
            days <= 30L -> AiSidebarGroupKey.Time(AiSidebarTimeBucket.LAST_30_DAYS)
            else -> AiSidebarGroupKey.Month(date.year, date.monthValue)
        }
        buckets.getOrPut(key) { ArrayList() } += conversation
    }

    // 固定时间桶按从近到远输出，自然月分组按年月倒序输出。
    val orderedKeys = buckets.keys.sortedWith(
        compareBy<AiSidebarGroupKey> { key ->
            when (key) {
                AiSidebarGroupKey.Pinned -> 0
                is AiSidebarGroupKey.Time -> when (key.bucket) {
                    AiSidebarTimeBucket.TODAY -> 1
                    AiSidebarTimeBucket.YESTERDAY -> 2
                    AiSidebarTimeBucket.LAST_7_DAYS -> 3
                    AiSidebarTimeBucket.LAST_30_DAYS -> 4
                }
                is AiSidebarGroupKey.Month -> 5
            }
        }.thenByDescending { key ->
            if (key is AiSidebarGroupKey.Month) key.year * 100 + key.month else 0
        },
    )
    orderedKeys.forEach { key ->
        val list = buckets.getValue(key)
        if (list.isNotEmpty()) {
            groups += AiSidebarGroup(key, list)
        }
    }
    return groups
}
