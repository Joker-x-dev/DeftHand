package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftConverter
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.api.model.GroupDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft

/**
 * 规则组增删改测试。
 *
 * 编辑模式按「读取最新正文 → 变换 → 写回」提交，因此最关键的不变量是：
 * 打开规则组不做修改直接保存时，订阅正文必须逐字段不变；修改与删除也只能影响目标节点。
 *
 * @author Joker.X
 */
class RuleDraftMutationsTest {

    @Test
    fun unchangedGroupDraftKeepsSubscriptionIdentical() {
        val subscription = realSubscription()
        var current = subscription
        var touched = 0

        subscription.globalGroups.forEach { group ->
            val draft = assertNotNull(
                RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, group.key),
            )
            current = RuleDraftMutations.upsertGroup(current, draft, group.key)
            touched++
        }
        subscription.apps.forEach { app ->
            app.groups.forEach { group ->
                val draft = assertNotNull(
                    RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key),
                )
                current = RuleDraftMutations.upsertGroup(current, draft, group.key)
                touched++
            }
        }

        assertTrue(touched > 100, "真实订阅应覆盖足够多的规则组，实际 $touched")
        assertEquals(subscription, current, "不做修改地保存不应改变订阅正文")
    }

    @Test
    fun upsertExistingGroupOnlyReplacesTarget() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.size > 1 }
        val target = app.groups.first()
        val draft = assertNotNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, target.key),
        )

        val updated = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = draft.copy(name = "改名后的规则组"),
            originalKey = target.key,
        )

        val updatedApp = updated.apps.first { it.id == app.id }
        assertEquals(app.groups.size, updatedApp.groups.size, "替换不应改变规则组数量")
        assertEquals("改名后的规则组", updatedApp.groups.first { it.key == target.key }.name)
        assertEquals(
            app.groups.filterNot { it.key == target.key },
            updatedApp.groups.filterNot { it.key == target.key },
            "其它规则组应保持不变",
        )
        assertTrue(
            updated.apps.filterNot { it.id == app.id } == subscription.apps.filterNot { it.id == app.id },
            "其它应用应保持不变",
        )
    }

    @Test
    fun upsertNewGroupAppendsWithAllocatedKey() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.isNotEmpty() }
        val expectedKey = app.groups.maxOf { it.key } + 1

        val updated = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = GroupDraft(scope = RuleGroupScope.App, appId = app.id, name = "新建规则组"),
            originalKey = null,
        )

        val updatedApp = updated.apps.first { it.id == app.id }
        assertEquals(app.groups.size + 1, updatedApp.groups.size, "新建规则组应被追加")
        val added = updatedApp.groups.last()
        assertEquals(expectedKey, added.key, "新建规则组应分配到未被占用的键")
        assertEquals("新建规则组", added.name)
    }

    @Test
    fun upsertNewGlobalGroupAppendsWithAllocatedKey() {
        val subscription = realSubscription()
        val expectedKey = (subscription.globalGroups.maxOfOrNull { it.key } ?: -1) + 1

        val updated = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = GroupDraft(scope = RuleGroupScope.Global, name = "新建全局规则组"),
            originalKey = null,
        )

        assertEquals(subscription.globalGroups.size + 1, updated.globalGroups.size)
        assertEquals(expectedKey, updated.globalGroups.last().key)
        assertEquals(subscription.apps, updated.apps, "新建全局规则组不应影响应用规则组")
    }

    @Test
    fun removeGroupDropsOnlyTarget() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.size > 1 }
        val target = app.groups.first()

        val updated = RuleDraftMutations.removeGroup(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = target.key,
        )

        val updatedApp = updated.apps.first { it.id == app.id }
        assertEquals(app.groups.size - 1, updatedApp.groups.size)
        assertTrue(updatedApp.groups.none { it.key == target.key }, "目标规则组应被移除")
        assertEquals(subscription.globalGroups, updated.globalGroups, "全局规则组不应受影响")
    }

    @Test
    fun siblingKeysRespectAppBoundary() {
        val subscription = realSubscription()
        // 应用规则组的键只在所属应用内唯一：跨应用的同键不应算作兄弟。
        val firstApp = subscription.apps.first { it.groups.isNotEmpty() }
        val target = firstApp.groups.first()

        val siblings = RuleDraftMutations.siblingGroupKeys(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = firstApp.id,
            excludeKey = target.key,
        )
        val expected = firstApp.groups.map { it.key }.filterNot { it == target.key }.toSet()

        assertEquals(expected, siblings, "兄弟键只应来自同一个应用")
    }

    @Test
    fun missingGroupReturnsNullDraft() {
        val subscription = realSubscription()

        assertNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, Int.MIN_VALUE),
            "不存在的规则组应返回空草稿而不是抛异常",
        )
        assertNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, "com.not.installed", 0),
            "不存在的应用应返回空草稿",
        )
    }

    @Test
    fun savingGroupDoesNotClobberRuleEditsMadeInBetween() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.isNotEmpty() } }
        val group = app.groups.first { it.rules.isNotEmpty() }

        // 规则组页进入时拍下的快照：它的规则列表此刻还是旧的。
        val staleGroupDraft = assertNotNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key),
        )

        // 期间在规则页把第一条规则改掉并落盘。
        val editedRule = RuleDraftMutations.ruleDraft(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            ruleIndex = 0,
        )!!.copy(matches = listOf("[text=\"规则页改动\"]"))
        val afterRuleEdit = RuleDraftMutations.upsertRule(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            draft = editedRule,
            ruleIndex = 0,
            originalKey = group.rules[0].key,
        )

        // 回到规则组页保存：只应写入组字段，不能把旧规则快照写回去。
        val afterGroupSave = RuleDraftMutations.upsertGroup(
            subscription = afterRuleEdit,
            draft = staleGroupDraft.copy(name = "改名后的规则组"),
            originalKey = group.key,
        )

        val savedGroup = afterGroupSave.apps.first { it.id == app.id }.groups.first { it.key == group.key }
        assertEquals("改名后的规则组", savedGroup.name, "规则组字段应被写入")
        assertEquals(
            afterRuleEdit.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules,
            savedGroup.rules,
            "保存规则组不应覆盖期间在规则页做的规则改动",
        )
    }

    @Test
    fun duplicateGroupKeepsRulesAndAssignsNewKey() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.isNotEmpty() } }
        val group = app.groups.first { it.rules.isNotEmpty() }
        val expectedKey = app.groups.maxOf { it.key } + 1

        val updated = RuleDraftMutations.duplicateGroup(
            subscription = subscription,
            scope = RuleGroupScope.App,
            appId = app.id,
            groupKey = group.key,
            copiedName = "副本",
        )

        val groups = updated.apps.first { it.id == app.id }.groups
        assertEquals(app.groups.size + 1, groups.size)
        val copied = groups.last()
        assertEquals(expectedKey, copied.key, "复制体应分配到未被占用的规则组键")
        assertEquals("副本", copied.name)
        assertEquals(group.rules, copied.rules, "复制体必须带上组内规则，否则复制出来是空组")
        assertEquals(subscription.globalGroups, updated.globalGroups, "其它作用域不应受影响")
    }

    @Test
    fun duplicateGroupKeepsGlobalGroupsIndependent() {
        val subscription = realSubscription()
        val group = subscription.globalGroups.first { it.rules.isNotEmpty() }

        val updated = RuleDraftMutations.duplicateGroup(
            subscription = subscription,
            scope = RuleGroupScope.Global,
            appId = null,
            groupKey = group.key,
            copiedName = null,
        )

        assertEquals(subscription.globalGroups.size + 1, updated.globalGroups.size)
        assertEquals(group.rules, updated.globalGroups.last().rules)
        assertEquals(group.name, updated.globalGroups.last().name, "未给出新名称时应沿用原名")
        assertEquals(subscription.apps, updated.apps)
    }

    @Test
    fun upsertAppAppendsAndRenames() {
        val subscription = realSubscription()

        val added = RuleDraftMutations.upsertApp(
            subscription = subscription,
            originalAppId = null,
            appId = "com.example.newapp",
            name = "示例应用",
        )
        assertEquals(subscription.apps.size + 1, added.apps.size)
        assertEquals("示例应用", added.apps.last().name)

        val target = subscription.apps.first { it.groups.isNotEmpty() }
        val renamed = RuleDraftMutations.upsertApp(
            subscription = subscription,
            originalAppId = target.id,
            appId = target.id,
            name = "改名后的应用",
        )
        val renamedApp = renamed.apps.first { it.id == target.id }
        assertEquals("改名后的应用", renamedApp.name)
        assertEquals(target.groups, renamedApp.groups, "改名不应影响该应用的规则组")
        assertEquals(subscription.apps.size, renamed.apps.size)
    }

    @Test
    fun upsertAppCanChangePackageIdWithoutLosingGroups() {
        val subscription = realSubscription()
        val target = subscription.apps.first { it.groups.isNotEmpty() }

        val updated = RuleDraftMutations.upsertApp(
            subscription = subscription,
            originalAppId = target.id,
            appId = "com.example.moved",
            name = target.name,
        )

        val moved = updated.apps.first { it.id == "com.example.moved" }
        assertEquals(target.groups, moved.groups, "改包名后规则组应随之迁移")
        assertTrue(updated.apps.none { it.id == target.id }, "旧包名不应残留")
    }

    @Test
    fun removeAppDropsItsGroupsOnly() {
        val subscription = realSubscription()
        val target = subscription.apps.first { it.groups.isNotEmpty() }

        val updated = RuleDraftMutations.removeApp(subscription, target.id)

        assertEquals(subscription.apps.size - 1, updated.apps.size)
        assertTrue(updated.apps.none { it.id == target.id })
        assertEquals(subscription.globalGroups, updated.globalGroups, "删除应用不应影响全局规则组")
    }

    @Test
    fun newGroupKeepsDraftRulesButReplacementKeepsLatestRules() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.isNotEmpty() }

        // 新建（含复制）时没有可保留的既有规则，应按草稿写入。
        val newGroup = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = GroupDraft(
                scope = RuleGroupScope.App,
                appId = app.id,
                name = "带规则的新组",
                rules = listOf(
                    com.joker.defthand.feature.rule.api.model.RuleDraft(
                        scope = RuleGroupScope.App,
                        key = "0",
                        matches = listOf("[text=\"a\"]"),
                    ),
                ),
            ),
            originalKey = null,
        )
        val created = newGroup.apps.first { it.id == app.id }.groups.last()
        assertEquals(1, created.rules.size, "新建规则组应写入草稿里的规则")

        // 替换既有规则组时保留最新正文的规则，不采用草稿快照。
        val target = app.groups.first()
        val staleDraft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, target.key)!!
        val replaced = RuleDraftMutations.upsertGroup(
            subscription = newGroup,
            draft = staleDraft.copy(name = "改名"),
            originalKey = target.key,
        )
        assertEquals(
            newGroup.apps.first { it.id == app.id }.groups.first { it.key == target.key }.rules,
            replaced.apps.first { it.id == app.id }.groups.first { it.key == target.key }.rules,
        )
    }

    @Test
    fun globalGroupAppExceptionsAreWritten() {
        val subscription = realSubscription()
        val group = subscription.globalGroups.first()
        val draft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, group.key)!!

        val updated = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = draft.copy(
                apps = listOf(
                    com.joker.defthand.feature.rule.api.model.GlobalAppDraft(
                        id = "com.example.app",
                        enable = false,
                    ),
                ),
            ),
            originalKey = group.key,
        )

        val apps = updated.globalGroups.first { it.key == group.key }.apps
        assertEquals(1, apps?.size, "规则组级应用例外应被写入")
        assertEquals("com.example.app", apps?.first()?.id)
        assertEquals(false, apps?.first()?.enable)
    }

    /**
     * 读取真实订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun realSubscription(): RawSubscription {
        val stream = checkNotNull(RuleDraftMutationsTest::class.java.getResourceAsStream("/mrlc-v152.json5")) {
            "缺少测试资源 mrlc-v152.json5"
        }
        return SubscriptionJson5.decode(stream.bufferedReader().use { it.readText() })
    }

    @Test
    fun newSubscriptionAcceptsAppBeforeFirstSave() {
        // 新建订阅在第一次写入前不存在：验证「先按草稿落库、再加入应用」这条路走得通，
        // 否则新建流程里的「添加应用」会因为找不到目标而静默失效。
        val created = RuleDraftConverter.newSubscriptionFrom(
            draft = SubscriptionDraft(name = "", version = "1"),
            id = -1L,
        )

        val updated = RuleDraftMutations.upsertApp(
            subscription = created,
            originalAppId = null,
            appId = "com.example.app",
            name = "示例应用",
        )

        assertEquals(1, updated.apps.size, "新建订阅必须能加入应用")
        assertEquals("com.example.app", updated.apps.first().id)
    }

    @Test
    fun upsertGroupWithIncludeRulesWritesDraftRules() {
        val subscription = realSubscription()
        val app = subscription.apps.first { it.groups.any { g -> g.rules.isNotEmpty() } }
        val group = app.groups.first { it.rules.isNotEmpty() }
        val draft = assertNotNull(
            RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key),
        )

        // 规则组页上做了一次规则复制：草稿里多出一条规则（组页的规则增删只体现在会话草稿里）
        val copied = draft.rules.first().copy(key = "9999", name = "复制体")
        val draftWithCopy = draft.copy(rules = draft.rules + copied)

        // 默认行为保持不变：更新已存在的规则组时保留正文原有规则（规则字段由规则页维护）
        val withoutRules = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = draftWithCopy,
            originalKey = group.key,
        )
        assertEquals(
            group.rules.size,
            withoutRules.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules.size,
            "默认不应把草稿里的规则列表写回正文",
        )

        // 打开 includeRules 后：草稿里的规则列表必须落盘，否则复制/删除会被整段丢弃
        val withRules = RuleDraftMutations.upsertGroup(
            subscription = subscription,
            draft = draftWithCopy,
            originalKey = group.key,
            includeRules = true,
        )
        val savedRules = withRules.apps.first { it.id == app.id }.groups.first { it.key == group.key }.rules
        assertEquals(draft.rules.size + 1, savedRules.size, "打开 includeRules 时应写入草稿里的规则列表")
        assertTrue(savedRules.any { it.name == "复制体" }, "复制出来的规则应出现在正文里")
    }
}
