package com.joker.defthand.feature.rule.editor

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 规则级增删改测试。
 *
 * 规则允许没有 `key`（真实订阅中大量如此），因此定位必须依靠组内下标；
 * 最关键的不变量是：遍历真实订阅的每一条规则「读取草稿 → 原样保存」后，订阅正文逐字段不变。
 *
 * @author Joker.X
 */
class RuleDraftRuleMutationsTest {

    @Test
    fun unchangedRuleDraftKeepsSubscriptionIdentical() {
        val subscription = realSubscription()
        var current = subscription
        var touched = 0

        subscription.globalGroups.forEach { group ->
            val groupDraft = assertNotNull(
                RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, group.key),
            )
            groupDraft.rules.forEachIndexed { index, rule ->
                current = RuleDraftMutations.upsertRule(
                    subscription = current,
                    scope = RuleGroupScope.Global,
                    appId = null,
                    groupKey = group.key,
                    draft = rule,
                    ruleIndex = index,
                    originalKey = rule.key?.trim()?.toIntOrNull(),
                )
                touched++
            }
        }
        subscription.apps.forEach { app ->
            app.groups.forEach { group ->
                val groupDraft = assertNotNull(
                    RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key),
                )
                groupDraft.rules.forEachIndexed { index, rule ->
                    current = RuleDraftMutations.upsertRule(
                        subscription = current,
                        scope = RuleGroupScope.App,
                        appId = app.id,
                        groupKey = group.key,
                        draft = rule,
                        ruleIndex = index,
                        originalKey = rule.key?.trim()?.toIntOrNull(),
                    )
                    touched++
                }
            }
        }

        assertTrue(touched > 500, "真实订阅应覆盖足够多的规则，实际 $touched")
        assertEquals(subscription, current, "不做修改地保存规则不应改变订阅正文")
    }

    @Test
    fun keylessRulesAreIdentifiedByIndex() {
        // gkd 允许规则没有 key，此时只能靠下标区分；两条都无键的规则必须各自独立。
        val group = GroupDraftWithRules(
            listOf(
                RuleDraftInput(key = null, matches = "[text=\"a\"]"),
                RuleDraftInput(key = null, matches = "[text=\"b\"]"),
            ),
        )
        val subscription = SubscriptionJson5.decode(group.source)
        val groupDraft = assertNotNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, "com.example.app", 0),
        )
        val edited = groupDraft.rules[1].copy(matches = listOf("[text=\"c\"]"))

        val updated = RuleDraftMutations.upsertRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = "com.example.app",
            groupKey = 0,
            draft = edited,
            ruleIndex = 1,
            originalKey = null,
        )

        val rules = updated.apps.single().groups.single().rules
        assertEquals(2, rules.size, "替换不应改变规则数量")
        assertEquals(listOf("[text=\"a\"]"), rules[0].matches, "下标 0 的规则不应被改动")
        assertEquals(listOf("[text=\"c\"]"), rules[1].matches)
    }

    @Test
    fun upsertAppendsWhenIndexAndKeyMismatch() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.isNotEmpty() }
        val group = app.groups.first()
        val before = group.rules.size

        // 下标与编辑前键不吻合时只追加，绝不改错其它规则。
        val updated = RuleDraftMutations.upsertRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            draft = com.joker.defthand.feature.rule.api.model.RuleDraft(
                scope = RuleGroupScope.App,
                matches = listOf("[text=\"new\"]"),
            ),
            ruleIndex = 0,
            originalKey = Int.MIN_VALUE,
        )

        val updatedGroup = updated.apps.first { it.id == app.id }.groups.first { it.key == group.key }
        assertEquals(before + 1, updatedGroup.rules.size, "键不吻合时应追加而不是替换")
        assertEquals(group.rules, updatedGroup.rules.take(before), "原有规则应保持不变")
    }

    @Test
    fun newRuleGetsAllocatedKey() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.any { it.key != null } } }
        val group = app.groups.first { g -> g.rules.any { it.key != null } }
        val expectedKey = group.rules.mapNotNull { it.key }.max() + 1

        val updated = RuleDraftMutations.upsertRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            draft = com.joker.defthand.feature.rule.api.model.RuleDraft(
                scope = RuleGroupScope.App,
                matches = listOf("[text=\"new\"]"),
            ),
            ruleIndex = null,
            originalKey = null,
        )

        val added = updated.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules.last()
        assertEquals(expectedKey, added.key, "新建规则应分配到未被占用的键")
    }

    @Test
    fun removeRuleDropsOnlyTarget() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.size > 1 } }
        val group = app.groups.first { it.rules.size > 1 }
        val removed = group.rules[1]

        val updated = RuleDraftMutations.removeRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            ruleIndex = 1,
        )

        val updatedRules = updated.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules
        assertEquals(group.rules.size - 1, updatedRules.size)
        assertEquals(group.rules.filterIndexed { index, _ -> index != 1 }, updatedRules)
        assertTrue(updatedRules.none { it === removed })
        assertEquals(subscription.globalGroups, updated.globalGroups)
    }

    @Test
    fun duplicateRuleAssignsNewKeyAndDropsPreKeys() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.any { it.key != null } } }
        val group = app.groups.first { g -> g.rules.any { it.key != null } }
        val sourceIndex = group.rules.indexOfFirst { it.key != null }
        val source = group.rules[sourceIndex]

        val updated = RuleDraftMutations.duplicateRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            ruleIndex = sourceIndex,
            copiedName = "副本",
        )

        val rules = updated.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules
        assertEquals(group.rules.size + 1, rules.size)
        val copied = rules.last()
        assertEquals("副本", copied.name)
        assertTrue(copied.key != null && copied.key != source.key, "复制体必须拿到新的规则键")
        assertNull(copied.preKeys, "复制体不应继承前置键引用")
    }

    @Test
    fun duplicatedRuleIsVisibleInGroupDraftAfterWrite() {
        // 规则组的列表以会话草稿为准，复制规则直接改正文；这里验证「正文写入 → 重新取草稿」
        // 这条页面依赖的链路确实能看到复制体，否则列表不会刷新。
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.any { it.key != null } } }
        val group = app.groups.first { g -> g.rules.any { it.key != null } }
        val sourceIndex = group.rules.indexOfFirst { it.key != null }

        val written = RuleDraftMutations.duplicateRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            ruleIndex = sourceIndex,
            copiedName = "副本",
        )
        val reloaded = RuleDraftMutations.groupDraft(
            subscription = written,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
        )

        assertNotNull(reloaded)
        assertEquals(group.rules.size + 1, reloaded!!.rules.size, "重新取草稿必须能看到复制体")
    }

    @Test
    fun deletedRuleIsGoneInGroupDraftAfterWrite() {
        // 与复制对称：删除写回正文后，重新取草稿必须看不到被删的规则，否则它会被下一次自动保存写回来
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.size > 1 } }
        val group = app.groups.first { it.rules.size > 1 }

        val written = RuleDraftMutations.removeRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            ruleIndex = 1,
        )
        val reloaded = RuleDraftMutations.groupDraft(
            subscription = written,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
        )

        assertNotNull(reloaded)
        assertEquals(group.rules.size - 1, reloaded!!.rules.size, "重新取草稿必须看不到被删的规则")
    }

    @Test
    fun ruleDraftReturnsNullForOutOfRangeIndex() {
        val subscription = realSubscription()

        assertNull(
            RuleDraftMutations.ruleDraft(
                subscription = subscription,
                scope = RuleGroupScope.Global,
                appId = null,
                groupKey = subscription.globalGroups.first().key,
                ruleIndex = Int.MAX_VALUE,
            ),
            "下标越界应返回空草稿而不是抛异常",
        )
    }

    /**
     * 构造只包含单个应用规则组的订阅文本。
     *
     * @param rules 规则定义
     * @author Joker.X
     */
    private data class GroupDraftWithRules(val rules: List<RuleDraftInput>) {
        /** 生成的订阅文本。 */
        val source: String = """
            {
              id: -99,
              name: '无键规则',
              version: 1,
              apps: [{
                id: 'com.example.app',
                groups: [{
                  key: 0,
                  name: '组',
                  rules: [
                    ${rules.joinToString(separator = ",") { it.toJson5() }}
                  ]
                }]
              }]
            }
        """.trimIndent()
    }

    /**
     * 测试用规则定义。
     *
     * @param key 规则键
     * @param matches 选择器
     * @author Joker.X
     */
    private data class RuleDraftInput(val key: Int?, val matches: String) {
        /**
         * 生成 JSON5 片段。
         *
         * @return JSON5 文本
         * @author Joker.X
         */
        fun toJson5(): String = buildString {
            append("{")
            key?.let { append("key:$it,") }
            append("matches:'$matches'")
            append("}")
        }
    }

    /**
     * 读取真实订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun realSubscription(): RawSubscription {
        val stream = checkNotNull(
            RuleDraftRuleMutationsTest::class.java.getResourceAsStream("/mrlc-v152.json5"),
        ) { "缺少测试资源 mrlc-v152.json5" }
        return SubscriptionJson5.decode(stream.bufferedReader().use { it.readText() })
    }
}
