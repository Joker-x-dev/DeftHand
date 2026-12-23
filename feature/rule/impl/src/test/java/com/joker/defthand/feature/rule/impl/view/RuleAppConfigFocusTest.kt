package com.joker.defthand.feature.rule.impl.view

import com.joker.defthand.feature.rule.api.model.RuleGroupRow
import com.joker.defthand.feature.rule.api.model.RuleGroupSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 应用规则组配置页定位下标测试。
 *
 * 覆盖受限提示、空分节、分组标题与首条规则组合并后的条目下标。
 *
 * @author Joker.X
 */
class RuleAppConfigFocusTest {

    /** 验证分组标题与首条规则组合并后，目标规则组仍指向正确的列表下标。 */
    @Test
    fun focusIndexAccountsForMergedHeadingAndEmptySection() {
        val firstSection = RuleGroupSection(
            subscriptionId = 1L,
            appId = "com.example.app",
            title = "订阅一",
            rows = listOf(
                groupRow(subscriptionId = 1L, groupKey = 10),
                groupRow(subscriptionId = 1L, groupKey = 11),
            ),
        )
        val emptySection = RuleGroupSection(
            subscriptionId = 2L,
            appId = "com.example.app",
            title = "空订阅",
            rows = emptyList(),
        )
        val lastSection = RuleGroupSection(
            subscriptionId = 3L,
            appId = "com.example.app",
            title = "订阅三",
            rows = listOf(groupRow(subscriptionId = 3L, groupKey = 30, global = true)),
        )
        val sections = listOf(firstSection, emptySection, lastSection)

        // 无受限提示：订阅一首条为 0，订阅一第二条为 1；空订阅标题占 2；订阅三首条为 3
        assertEquals(1, resolveAppConfigFocusIndex(sections, Triple(1L, 11, false), hasRestriction = false))
        assertEquals(3, resolveAppConfigFocusIndex(sections, Triple(3L, 30, true), hasRestriction = false))
        // 受限提示占首条，所有下标后移一位
        assertEquals(4, resolveAppConfigFocusIndex(sections, Triple(3L, 30, true), hasRestriction = true))
        assertNull(resolveAppConfigFocusIndex(sections, Triple(9L, 99, false), hasRestriction = false))
        assertNull(resolveAppConfigFocusIndex(sections, focus = null, hasRestriction = false))
    }

    /** 构造测试用规则组行。 */
    private fun groupRow(subscriptionId: Long, groupKey: Int, global: Boolean = false) = RuleGroupRow(
        subscriptionId = subscriptionId,
        appId = "com.example.app",
        groupKey = groupKey,
        name = "规则组 $groupKey",
        desc = null,
        ruleCount = 1,
        checked = true,
        global = global,
    )
}
