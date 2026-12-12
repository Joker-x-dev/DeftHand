package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑校验测试。
 *
 * 校验策略是「阻断保存的问题只覆盖保存后再读会静默变化的输入」，因此需要同时验证两件事：
 * 真实订阅打开后不应出现任何阻断类问题，而会丢数据的输入必须被拦住。
 *
 * 文案以资源 ID 表达，断言直接比对资源 ID，不依赖任何一种语言。
 *
 * @author Joker.X
 */
class RuleDraftValidatorTest {

    @Test
    fun realSubscriptionDraftsHaveNoBlockingIssue() {
        val subscription = realSubscription()
        val blocking = mutableListOf<String>()

        val globalKeys = subscription.globalGroups.map { it.key }.toSet()
        subscription.globalGroups.forEach { group ->
            val draft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, group.key)
            assertNotNull(draft, "全局规则组应能读取到草稿")
            RuleDraftValidator.validateGroup(
                draft = draft,
                siblingGroupKeys = globalKeys - group.key,
                originalKey = group.key,
            ).issues.filter { it.isBlocking }.forEach { issue ->
                blocking += "全局组 ${group.name} ${issue.messageResId}"
            }
        }

        subscription.apps.forEach { app ->
            val appKeys = app.groups.map { it.key }.toSet()
            app.groups.forEach { group ->
                val draft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key)
                assertNotNull(draft, "应用规则组应能读取到草稿")
                RuleDraftValidator.validateGroup(
                    draft = draft,
                    siblingGroupKeys = appKeys - group.key,
                    originalKey = group.key,
                ).issues.filter { it.isBlocking }.forEach { issue ->
                    blocking += "${app.id} ${group.name} ${issue.messageResId}"
                }
            }
        }

        assertEquals(emptyList(), blocking.take(10), "真实订阅打开编辑器时不应出现阻断保存的问题")
    }

    @Test
    fun nonNumericTextInNumericFieldBlocksSave() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组", matchTime = "十秒")

        val validation = RuleDraftValidator.validateGroup(draft, originalKey = 0)

        assertTrue(validation.hasBlockingIssue, "数值字段写入非数字会丢值，必须阻断保存")
        assertNotNull(
            validation.firstBlockingFor(GroupTextField.MATCH_TIME.name),
            "问题应定位到匹配时限字段",
        )
    }

    @Test
    fun duplicateRuleKeyBlocksSave() {
        val group = GroupDraft(
            scope = RuleGroupScope.App,
            key = "0",
            name = "组",
            rules = listOf(
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"a\"]")),
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"b\"]")),
            ),
        )

        val groupValidation = RuleDraftValidator.validateGroup(group, originalKey = 0)
        val ruleValidation = RuleDraftValidator.validateRule(
            draft = group.rules[1],
            group = group,
            originalKey = null,
        )

        assertTrue(
            groupValidation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_repeated },
            "组级校验应发现跨规则的重复键",
        )
        assertTrue(
            ruleValidation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_duplicate },
            "规则表单自身也应拦截与其他规则重名",
        )
    }

    @Test
    fun duplicateGroupKeyBlocksSave() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "7", name = "组")

        val validation = RuleDraftValidator.validateGroup(
            draft = draft,
            siblingGroupKeys = setOf(7),
            originalKey = null,
        )

        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_group_key_duplicate },
            "同作用域重复的规则组键必须被拦截",
        )
    }

    @Test
    fun sameGroupKeyIsNotDuplicateWhenEditingItself() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "7", name = "组")

        val validation = RuleDraftValidator.validateGroup(
            draft = draft,
            siblingGroupKeys = setOf(7),
            originalKey = 7,
        )

        assertFalse(validation.hasBlockingIssue, "编辑自身时不应把自己算作重复键")
    }

    @Test
    fun invalidSelectorIsWarningNotBlocking() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"未闭合\""),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertFalse(validation.hasBlockingIssue, "选择器非法不改变落盘内容，不应阻断保存")
        val issue = assertNotNull(validation.firstFor("matches", 0), "非法选择器应带下标定位")
        assertEquals(RuleRes.string.rule_editor_issue_selector_invalid, issue.messageResId)
        assertNotNull(issue.range, "非法选择器应带字符区间用于高亮")
    }

    @Test
    fun missingPreKeyIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("99"),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertFalse(validation.hasBlockingIssue)
        val issue = validation.issues.firstOrNull {
            it.messageResId == RuleRes.string.rule_editor_issue_prekey_missing
        }
        assertNotNull(issue, "应提示前置 key 不存在")
        assertEquals(listOf<Any>(99), issue.formatArgs, "提示应带上缺失的前置键")
    }

    @Test
    fun nonNumericPreKeyBlocksSave() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("abc"),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertTrue(validation.hasBlockingIssue, "前置 key 非整数会被静默丢弃，必须阻断保存")
        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_integer },
            "应提示必须是整数",
        )
    }

    @Test
    fun renamingRuleKeyWarnsAboutStaleReferences() {
        val group = GroupDraft(
            scope = RuleGroupScope.App,
            key = "0",
            name = "组",
            rules = listOf(
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"a\"]")),
                RuleDraft(
                    scope = RuleGroupScope.App,
                    key = "2",
                    preKeys = listOf("1"),
                    matches = listOf("[text=\"b\"]"),
                ),
            ),
        )

        val validation = RuleDraftValidator.validateRule(
            draft = group.rules[0].copy(key = "9"),
            group = group,
            originalKey = 1,
        )

        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_renamed },
            "规则键改名后应提示仍有规则引用旧键",
        )
    }

    @Test
    fun swipeActionWithoutArgumentIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "swipe",
                matches = listOf("[text=\"a\"]"),
            ),
            group = group,
        )

        assertFalse(validation.hasBlockingIssue)
        assertNotNull(validation.firstFor("swipeArg"), "滑动动作缺少参数应被提示")
    }

    @Test
    fun invalidPositionExpressionIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "clickCenter",
                matches = listOf("[text=\"a\"]"),
                position = PositionDraft(left = "宽度 * 0.5", top = "height * 0.1"),
            ),
            group = group,
        )

        assertFalse(validation.hasBlockingIssue, "坐标表达式非法不改变落盘内容")
        assertNotNull(validation.firstFor("position"), "非法坐标表达式应被提示")
    }

    @Test
    fun validPositionExpressionPasses() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "clickCenter",
                matches = listOf("[text=\"a\"]"),
                position = PositionDraft(left = "width * 0.9269", top = "height * 0.113"),
            ),
            group = group,
        )

        assertNull(validation.firstFor("position"), "合法坐标表达式不应产生问题")
    }

    @Test
    fun duplicateCategoryKeyBlocksSave() {
        val draft = SubscriptionDraft(
            name = "订阅",
            version = "1",
            categories = listOf(
                CategoryDraft(key = "0", name = "开屏广告"),
                CategoryDraft(key = "0", name = "局部广告"),
            ),
        )

        val validation = RuleDraftValidator.validateSubscription(draft)

        assertTrue(validation.hasBlockingIssue, "类别 key 重复会被去重丢弃")
    }

    @Test
    fun blankNamesAreWarnings() {
        val validation = RuleDraftValidator.validateSubscription(
            SubscriptionDraft(name = "  ", version = "1"),
        )

        assertFalse(validation.hasBlockingIssue, "名称留空可回退原值，不应阻断保存")
        assertNotNull(validation.firstFor("name"))
    }

    /**
     * 读取真实订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun realSubscription(): RawSubscription {
        val stream = checkNotNull(RuleDraftValidatorTest::class.java.getResourceAsStream("/mrlc-v152.json5")) {
            "缺少测试资源 mrlc-v152.json5"
        }
        return SubscriptionJson5.decode(stream.bufferedReader().use { it.readText() })
    }
}
